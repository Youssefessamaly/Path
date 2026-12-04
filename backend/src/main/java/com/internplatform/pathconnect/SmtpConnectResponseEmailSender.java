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

/** Same interface+impl shape as auth.passwordreset.SmtpPasswordResetEmailSender. Unlike an
 *  invite or an OTP, a failed notification email isn't worth failing the representative's
 *  whole "respond" action over — the response itself is already saved — so
 *  CompanyConnectRequestService deliberately swallows any exception this throws rather than
 *  letting it roll back a successful response. */
@Component
public class SmtpConnectResponseEmailSender implements ConnectResponseEmailSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpConnectResponseEmailSender.class);
    private static final String DELIVERY_UNAVAILABLE =
            "PATH Connect response notification email is temporarily unavailable.";

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public SmtpConnectResponseEmailSender(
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
    public void sendResponseAvailable(String recipientEmail, String representativeDisplayName, String companyName) {
        if (fromAddress.isBlank()) {
            log.error("PATH Connect response notification SMTP sender is unconfigured. Set SMTP_FROM or SMTP_USERNAME.");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, DELIVERY_UNAVAILABLE);
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress, "PATH Connect");
            helper.setTo(recipientEmail);
            helper.setSubject("You have a PATH Connect response");
            helper.setText(
                    ConnectResponseEmailTemplate.plainText(representativeDisplayName, companyName),
                    ConnectResponseEmailTemplate.html(representativeDisplayName, companyName)
            );
            message.setHeader("Auto-Submitted", "auto-generated");
            mailSender.send(message);
        } catch (MessagingException | UnsupportedEncodingException | MailException exception) {
            log.error("PATH Connect response notification email delivery failed: causeType={}.",
                    exception.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, DELIVERY_UNAVAILABLE);
        }
    }
}
