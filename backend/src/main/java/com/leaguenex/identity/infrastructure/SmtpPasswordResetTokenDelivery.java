package com.leaguenex.identity.infrastructure;

import com.leaguenex.identity.application.PasswordResetTokenDelivery;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component("smtpPasswordResetTokenDelivery")
@ConditionalOnProperty(name = "leaguenex.mail.enabled", havingValue = "true")
public class SmtpPasswordResetTokenDelivery implements PasswordResetTokenDelivery {

    private static final Logger log = LoggerFactory.getLogger(SmtpPasswordResetTokenDelivery.class);

    private final JavaMailSender mailSender;
    private final String mailFrom;
    private final String frontendUrl;

    public SmtpPasswordResetTokenDelivery(
            JavaMailSender mailSender,
            @Value("${leaguenex.mail.from:noreply@leaguenex.local}") String mailFrom,
            @Value("${leaguenex.frontend.url:http://localhost:5173}") String frontendUrl
    ) {
        this.mailSender = mailSender;
        this.mailFrom = mailFrom;
        this.frontendUrl = frontendUrl;
    }

    @Override
    public void deliver(UUID userId, String email, String rawToken) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(email);
        message.setSubject("LEAGUENEX Password Reset");
        message.setText("Use the following token to reset your password (valid for 60 minutes):\n\n"
                + frontendUrl + "/reset-password?token=" + rawToken);
        mailSender.send(message);
        log.info("Password reset email dispatched for userId={}", userId);
    }
}
