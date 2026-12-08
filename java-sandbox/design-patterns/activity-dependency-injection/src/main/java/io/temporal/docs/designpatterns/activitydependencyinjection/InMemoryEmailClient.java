package io.temporal.docs.designpatterns.activitydependencyinjection;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Records messages instead of sending them. */
public class InMemoryEmailClient implements EmailClient {
    public record Email(String to, String subject, String body) {}

    private final List<Email> sent = new CopyOnWriteArrayList<>();

    @Override
    public void send(String to, String subject, String body) {
        sent.add(new Email(to, subject, body));
    }

    public List<Email> sent() {
        return List.copyOf(sent);
    }
}
