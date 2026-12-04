package com.internplatform.pathconnect;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.UnsupportedEncodingException;

/**
 * Same interface+impl shape as auth.passwordreset.SmtpPasswordResetEmailSender — see that
 * class for why only exception TYPES are logged, never recipient/content/credentials.
 */
@Component
public class SmtpRepresentativeInviteEmailSender implements RepresentativeInviteEmailSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpRepresentativeInviteEmailSender.class);
    private static final String DELIVERY_UNAVAILABLE =
            "PATH Connect invitation email is temporarily unavailable. Please try again later.";

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public SmtpRepresentativeInviteEmailSender(
            JavaMailSender mailSender,
            @Value("${app.password-reset.from-address:}") String configuredFrom,
            @Value("${spring.mail.username:}") String smtpUsername
    ) {
        this.mailSender = mailSender;
        this.fromAddress = configuredFrom == null || configuredFrom.isBlank()
                ? smtpUsername == null ? "" : smtpUsername.trim()
                : configuredFrom.trim();
    }

    @Override
    public void sendInvite(String recipientEmail, String companyName) {
        if (fromAddress.isBlank()) {
            log.error("PATH Connect invite SMTP sender is unconfigured. Set SMTP_FROM or SMTP_USERNAME.");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, DELIVERY_UNAVAILABLE);
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress, "PATH Connect");
            helper.setTo(recipientEmail);
            helper.setSubject("You've been invited to PATH Connect");
            helper.setText(
                    RepresentativeInviteEmailTemplate.plainText(companyName),
                    RepresentativeInviteEmailTemplate.html(companyName)
            );
            message.setHeader("Auto-Submitted", "auto-generated");
            mailSender.send(message);
        } catch (MessagingException | UnsupportedEncodingException | MailException exception) {
            log.error("PATH Connect invite email delivery failed: causeType={}.",
                    exception.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, DELIVERY_UNAVAILABLE);
        }
    }
}
