package com.makebot.crm.gmail;

import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Properties;

public final class TestMessage {
    private TestMessage() {}

    public static byte[] build(String from, String to, String subject, String text, String html) {
        try {
            var message = new MimeMessage(Session.getInstance(new Properties()));
            message.setFrom(address(from));
            message.setRecipient(jakarta.mail.Message.RecipientType.TO, address(to));
            message.setSubject(subject, StandardCharsets.UTF_8.name());
            message.setSentDate(new Date());
            var plain = new MimeBodyPart();
            plain.setText(text, "UTF-8");
            var rich = new MimeBodyPart();
            rich.setText(html, "UTF-8", "html");
            var parts = new MimeMultipart("alternative");
            parts.addBodyPart(plain);
            parts.addBodyPart(rich);
            message.setContent(parts);
            var bytes = new ByteArrayOutputStream();
            message.writeTo(bytes);
            return bytes.toByteArray();
        } catch (MessagingException | IOException ex) {
            throw new IllegalArgumentException("Could not build the test email");
        }
    }

    static boolean validAddress(String value) {
        try {
            address(value);
            return true;
        } catch (AddressException ex) {
            return false;
        }
    }

    private static InternetAddress address(String value) throws AddressException {
        if (value == null || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) throw new AddressException();
        var address = new InternetAddress(value, true);
        address.validate();
        if (address.isGroup() || !value.equals(address.getAddress())) throw new AddressException();
        return address;
    }
}
