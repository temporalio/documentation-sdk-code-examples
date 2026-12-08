package io.temporal.docs.designpatterns.activitydependencyinjection;

/** Sends email. */
public interface EmailClient {
    void send(String to, String subject, String body);
}
