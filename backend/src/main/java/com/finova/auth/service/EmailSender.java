package com.finova.auth.service;

/** Sends emails. Phase 14 adds a real SMTP implementation; until then see LoggingEmailSender. */
public interface EmailSender {
    void send(String to, String subject, String body);
}
