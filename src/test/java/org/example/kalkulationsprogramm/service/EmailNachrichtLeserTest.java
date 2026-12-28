package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.Email;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

class EmailNachrichtLeserTest {

    @Test
    @DisplayName("Aufbau unserer eigenen Mails: mixed > alternative > [Text, related > (HTML, Bild)] – beides wird gelesen")
    void liestTextUndHtmlAusVerschachtelterMail() throws Exception {
        MimeMultipart related = new MimeMultipart("related");
        related.addBodyPart(teil("<p>Hallo Max</p>", "html"));
        MimeMultipart alternative = new MimeMultipart("alternative");
        alternative.addBodyPart(teil("Hallo Max", "plain"));
        alternative.addBodyPart(teil(related));
        MimeMultipart mixed = new MimeMultipart("mixed");
        mixed.addBodyPart(teil(alternative));
        MimeMessage nachricht = new MimeMessage((jakarta.mail.Session) null);
        nachricht.setContent(mixed);
        nachricht.saveChanges();

        Email email = new Email();
        EmailNachrichtLeser.extractBody(nachricht, email);

        assertThat(email.getBody()).isEqualTo("Hallo Max");
        assertThat(email.getHtmlBody()).isEqualTo("<p>Hallo Max</p>");
    }

    private static MimeBodyPart teil(String inhalt, String art) throws Exception {
        MimeBodyPart teil = new MimeBodyPart();
        teil.setText(inhalt, "utf-8", art);
        return teil;
    }

    private static MimeBodyPart teil(MimeMultipart inhalt) throws Exception {
        MimeBodyPart teil = new MimeBodyPart();
        teil.setContent(inhalt);
        return teil;
    }
}
