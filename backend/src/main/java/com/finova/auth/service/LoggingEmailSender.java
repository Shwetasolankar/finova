package com.finova.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Placeholder sender: it does NOT send real email. It logs only the recipient and subject, because the
 * body contains secret links. For local development set MAIL_DEV_LOG_LINKS=true to print the body too.
 */
@Component
public class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    private final boolean devLogLinks;

    public LoggingEmailSender(@Value("${finova.mail.dev-log-links:false}") boolean devLogLinks) {
        this.devLogLinks = devLogLinks;
    }

    @Override
    public void send(String to, String subject, String body) {
        log.info("Email (not really sent - no SMTP configured) to={} subject={}", to, subject);
        if (devLogLinks) {
            log.warn("DEV ONLY - email body (contains a secret link):\n{}", body);
        }
    }
}
