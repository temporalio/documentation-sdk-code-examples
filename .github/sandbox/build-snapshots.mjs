// Builds the Vercel Sandbox that docs.temporal.io's design-pattern runner
// forks for each visitor run, then proves it works before anyone can use it.
//
// 1. Build: create a sandbox, fetch this repo at the given commit, install
//    the Temporal CLI and jq, and run each manifest's setup command (network
//    allowed). Stopping the sandbox saves its filesystem as a snapshot.
// 2. Verify: fork that sandbox the way the runner will (no network, not
//    persistent) and run every manifest for the language with SKIP_SETUP=1.
// 3. Promote (main only): tag the build sandbox `pattern-base: <language>` so
//    the runner finds it, and delete older bases beyond KEEP_BASES.
//    Without --promote, delete the build sandbox instead.
//
// The runner looks up the newest sandbox tagged `pattern-base: <language>`.
// Nothing here writes to Global Config, so VERCEL_TOKEN only needs access to
// the docs project.
//
// Usage: node build-snapshots.mjs --language typescript --commit <sha> [--promote]
// Env:   VERCEL_TOKEN, VERCEL_TEAM_ID, VERCEL_PROJECT_ID

import { readFileSync } from "node:fs";
import { execFileSync } from "node:child_process";
import { parseArgs } from "node:util";
import { Sandbox } from "@vercel/sandbox";

const REPO_URL = "https://github.com/temporalio/documentation-sdk-code-examples.git";
const REPO_DIR = "/vercel/sandbox/repo";
const TEMPORAL_CLI_VERSION = "1.11.0";
const KEEP_BASES = 2; // the current base plus one to roll back to
const SUPPORTED = new Set(["typescript"]); // the default image lacks Go and Java toolchains
const MINUTE = 60_000;

const { values: args } = parseArgs({
  options: {
    language: { type: "string" },
    commit: { type: "string" },
    promote: { type: "boolean", default: false },
  },
});
const language = args.language;
const commit = args.commit;
if (!SUPPORTED.has(language)) die(`--language must be one of: ${[...SUPPORTED].join(", ")}`);
if (!/^[0-9a-f]{40}$/.test(commit ?? "")) die("--commit must be a full 40-character commit SHA");

const missing = ["VERCEL_TOKEN", "VERCEL_TEAM_ID", "VERCEL_PROJECT_ID"].filter((name) => !process.env[name]);
if (missing.length) die(`Missing environment variables: ${missing.join(", ")}`);
const credentials = {
  token: process.env.VERCEL_TOKEN,
  teamId: process.env.VERCEL_TEAM_ID,
  projectId: process.env.VERCEL_PROJECT_ID,
};

// Manifests come from the local checkout of the same commit the sandbox fetches.
const repoRoot = execFileSync("git", ["rev-parse", "--show-toplevel"], { encoding: "utf8" }).trim();
const manifestPaths = execFileSync("git", ["ls-files", "*runner.json"], { cwd: repoRoot, encoding: "utf8" })
  .split("\n")
  .filter(Boolean)
  .filter((path) => JSON.parse(readFileSync(`${repoRoot}/${path}`, "utf8")).language === language);
if (manifestPaths.length === 0) die(`No runner.json manifests for ${language}`);
const manifests = manifestPaths.map((path) => ({ path, ...JSON.parse(readFileSync(`${repoRoot}/${path}`, "utf8")) }));

const shortSha = commit.slice(0, 12);
const runId = process.env.GITHUB_RUN_ID ?? `local-${Date.now()}`;
const buildName = `pattern-${language}-${shortSha}-${runId}`;
const verifyName = `${buildName}-verify`;

let build;
let promoted = false;
try {
  console.log(`::group::Build ${buildName}`);
  build = await Sandbox.create({
    ...credentials,
    name: buildName,
    persistent: true, // stopping saves the filesystem as this sandbox's snapshot
    snapshotExpiration: 0, // bases are pruned below, not by expiry
    timeout: 20 * MINUTE,
    resources: { vcpus: 2 },
    tags: { "pattern-candidate": language, commit: shortSha },
  });
  await sh(build, [
    `mkdir -p ${REPO_DIR} && cd ${REPO_DIR}`,
    "git init -q",
    `git remote add origin ${REPO_URL}`,
    `git fetch -q --depth 1 origin ${commit}`,
    "git checkout -q FETCH_HEAD",
  ].join(" && "));
  await sh(build, installTemporalCli(), { sudo: true });
  await sh(build, "command -v jq >/dev/null || (apt-get update -q && apt-get install -y -q jq)", { sudo: true });
  const setups = new Map(manifests.map((m) => [`${m.workdir}\0${m.setup}`, m]));
  for (const { workdir, setup } of setups.values()) {
    if (setup) await sh(build, `cd ${REPO_DIR}/${workdir} && ${setup}`);
  }
  const stopped = await build.stop();
  console.log(`Snapshot: ${stopped.snapshot?.id ?? "(none reported)"}`);
  console.log("::endgroup::");

  console.log(`::group::Verify ${verifyName}`);
  const verify = await Sandbox.fork({
    ...credentials,
    sourceSandbox: buildName,
    name: verifyName,
    // Same overrides the runner uses, so this run proves what visitors get.
    persistent: false,
    networkPolicy: "deny-all",
    tags: { "pattern-verify": language, commit: shortSha },
    timeout: 10 * MINUTE,
  });
  try {
    // TEMPORARY diagnostics for the offline dev-server failure; remove before merge.
    await sh(verify, [
      "set -x",
      "cat /etc/hosts; cat /etc/resolv.conf || true; getent hosts localhost || echo 'getent: no localhost'",
      "temporal server start-dev --headless --log-level warn >/tmp/diag-server.log 2>&1 &",
      "sleep 8",
      "time temporal operator cluster health --address 127.0.0.1:7233 || true",
      "time temporal operator cluster health --address localhost:7233 || true",
      "tail -40 /tmp/diag-server.log",
      "kill %1 || true; sleep 2",
    ].join("\n")).catch((err) => console.warn(`diagnostics: ${err.message}`));
    for (const m of manifests) {
      await sh(verify, `cd ${REPO_DIR} && SKIP_SETUP=1 bash .github/scripts/run-design-pattern.sh ${m.path}`);
    }
  } finally {
    await verify.delete().catch((err) => console.warn(`Couldn't delete ${verifyName}: ${err.message}`));
  }
  console.log("::endgroup::");

  if (args.promote) {
    await build.update({ tags: { "pattern-base": language, commit: shortSha } });
    promoted = true;
    console.log(`Promoted ${buildName} as the ${language} base`);
    await pruneOldBases();
  } else {
    console.log("Verified. Not promoting (pass --promote on main).");
  }
} finally {
  if (build && !promoted) {
    await build
      .delete({ deleteOrphanSnapshots: true })
      .catch((err) => console.warn(`Couldn't delete ${buildName}: ${err.message}`));
  }
}

async function pruneOldBases() {
  const bases = await (
    await Sandbox.list({ ...credentials, tags: { "pattern-base": language }, sortBy: "createdAt", sortOrder: "desc" })
  ).toArray();
  for (const { name } of bases.slice(KEEP_BASES)) {
    const old = await Sandbox.get({ ...credentials, name });
    await old.delete({ deleteOrphanSnapshots: true });
    console.log(`Deleted old base ${name}`);
  }
}

// Installs a pinned Temporal CLI release after checking it against the
// release's published checksums.
function installTemporalCli() {
  const base = `https://github.com/temporalio/cli/releases/download/v${TEMPORAL_CLI_VERSION}`;
  return [
    "set -euo pipefail",
    'case "$(uname -m)" in x86_64) arch=amd64 ;; aarch64|arm64) arch=arm64 ;; *) echo "unsupported arch $(uname -m)"; exit 1 ;; esac',
    `file="temporal_cli_${TEMPORAL_CLI_VERSION}_linux_\${arch}.tar.gz"`,
    "tmp=$(mktemp -d) && cd \"$tmp\"",
    `curl -fsSLO "${base}/$file" && curl -fsSLO "${base}/checksums.txt"`,
    'grep " $file$" checksums.txt | sha256sum -c -',
    'tar -xzf "$file" temporal && install -m 0755 temporal /usr/local/bin/temporal',
    "temporal --version",
  ].join("\n");
}

async function sh(sandbox, script, { sudo = false } = {}) {
  const result = await sandbox.runCommand({
    cmd: "bash",
    args: ["-c", script],
    sudo,
    stdout: process.stdout,
    stderr: process.stderr,
  });
  if (result.exitCode !== 0) throw new Error(`Command failed with exit code ${result.exitCode} in ${sandbox.name}`);
}

function die(message) {
  console.error(message);
  process.exit(1);
}
