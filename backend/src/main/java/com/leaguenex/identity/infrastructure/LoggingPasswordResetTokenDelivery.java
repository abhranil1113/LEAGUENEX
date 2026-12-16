package com.leaguenex.identity.infrastructure;

import com.leaguenex.identity.application.PasswordResetTokenDelivery;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnMissingBean(name = "smtpPasswordResetTokenDelivery")
public class LoggingPasswordResetTokenDelivery implements PasswordResetTokenDelivery {

    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetTokenDelivery.class);

    @Override
    public void deliver(UUID userId, String email, String rawToken) {
        // Out-of-band delivery hook (replace with SMTP/notification provider in production).
        // Never log or return rawToken in HTTP responses.
        log.info("Password reset token queued for delivery to userId={}", userId);
    }
}
