import contextlib
import json
import os
import tempfile
import threading
import uuid
from collections.abc import Iterator, Mapping
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any


def events(answer: str | list[str]) -> bytes:
    chunks = answer if isinstance(answer, list) else [answer]
    message = {
        "id": f"msg_{uuid.uuid4().hex}",
        "type": "message",
        "model": "claude",
        "role": "assistant",
        "content": [],
        "usage": {"input_tokens": 1},
    }
    stream: list[dict[str, Any]] = [
        {"type": "message_start", "message": message},
        {
            "type": "content_block_start",
            "index": 0,
            "content_block": {"type": "text", "text": ""},
        },
        *(
            {
                "type": "content_block_delta",
                "index": 0,
                "delta": {"type": "text_delta", "text": chunk},
            }
            for chunk in chunks
        ),
        {"type": "content_block_stop", "index": 0},
        {
            "type": "message_delta",
            "delta": {"stop_reason": "end_turn"},
            "usage": {"output_tokens": 1},
        },
        {"type": "message_stop"},
    ]
    return "".join(
        f"event: {e['type']}\ndata: {json.dumps(e)}\n\n" for e in stream
    ).encode()


def last_prompt(body: dict[str, Any]) -> str:
    content = next(
        m["content"] for m in reversed(body["messages"]) if m["role"] == "user"
    )
    if isinstance(content, str):
        return content

    return " ".join(block.get("text", "") for block in content)


@contextlib.contextmanager
def scripted_api(answers: Mapping[str, str | list[str]]) -> Iterator[None]:
    class Handler(BaseHTTPRequestHandler):
        def do_POST(self) -> None:
            body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            prompt = last_prompt(body)
            answer = next((a for key, a in answers.items() if key in prompt), "")
            data = events(answer)

            self.send_response(200)
            self.send_header("Content-Type", "text/event-stream")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def log_message(self, format: str, *args: Any) -> None:
            pass

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()

    env = {
        "ANTHROPIC_API_KEY": "offline",
        "ANTHROPIC_BASE_URL": f"http://127.0.0.1:{server.server_address[1]}",
        "CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC": "1",
        "CLAUDE_CONFIG_DIR": tempfile.mkdtemp(),
    }
    inherited = [
        n for n in os.environ if n == "CLAUDECODE" or n.startswith("CLAUDE_CODE_")
    ]
    saved = {name: os.environ.get(name) for name in [*inherited, *env]}
    for name in inherited:
        del os.environ[name]
    os.environ.update(env)

    try:
        yield
    finally:
        for name, value in saved.items():
            if value is None:
                os.environ.pop(name, None)
            else:
                os.environ[name] = value
        server.shutdown()
        server.server_close()
