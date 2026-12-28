package org.example.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.withSettings;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockMakers;
import org.mockito.MockedStatic;

import jakarta.mail.Message;
import jakarta.mail.Part;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

/** Aufbau der Mail beim Versand mit Inline-Bildern (Abwesenheitsantwort); der SMTP-Versand ist ersetzt. */
class EmailServiceInlineVersandTest {

    @TempDir
    Path ordner;

    @Test
    @DisplayName("Kopfzeilen, Inline-Bild, Message-ID und Gesendet-Kopie; kein CC, kein Anhang")
    void bautMailMitInlineBild() throws Exception {
        Path logo = Files.write(ordner.resolve("logo.png"), new byte[] { 1, 2, 3 });
        List<MimeMessage> kopien = new ArrayList<>();
        EmailService service = new EmailService("smtp.example.com", 465, "info@example.com", "dummy")
                .mitAbsenderName("Musterbetrieb").mitSentKopie(kopien::add);

        List<Message> gesendet = new ArrayList<>();
        String messageId;
        try (MockedStatic<Transport> transport = mockStatic(Transport.class, withSettings().mockMaker(MockMakers.INLINE))) {
            transport.when(() -> Transport.send(any(Message.class))).thenAnswer(inv -> {
                Message mail = inv.getArgument(0);
                mail.saveChanges();
                gesendet.add(mail);
                return null;
            });
            messageId = service.sendEmailAndReturnMessageIdWithInline("max@example.com", "info@example.com",
                    "Automatische Antwort: Abwesenheit", "<p>Bis bald</p><img src=\"cid:logo\">",
                    Map.of("logo", logo.toFile(), "fehlt", ordner.resolve("fehlt.png").toFile()));
        }

        assertThat(gesendet).hasSize(1);
        MimeMessage mail = (MimeMessage) gesendet.get(0);
        assertThat(messageId).isNotBlank().isEqualTo(mail.getMessageID());
        assertThat(kopien).containsExactly(mail);
        assertThat(mail.getSubject()).isEqualTo("Automatische Antwort: Abwesenheit");
        assertThat(mail.getRecipients(Message.RecipientType.TO)).containsExactly(new InternetAddress("max@example.com"));
        assertThat(mail.getRecipients(Message.RecipientType.CC)).isNull();
        InternetAddress absender = (InternetAddress) mail.getFrom()[0];
        assertThat(absender.getAddress()).isEqualTo("info@example.com");
        assertThat(absender.getPersonal()).isEqualTo("Musterbetrieb");
        assertThat(mail.getHeader(EmailService.ERP_ORIGIN_HEADER)).containsExactly(EmailService.ERP_ORIGIN_WERT);

        MimeMultipart mixed = (MimeMultipart) mail.getContent();
        assertThat(mixed.getContentType()).startsWith("multipart/mixed");
        assertThat(mixed.getCount()).isEqualTo(1);
        MimeMultipart alternative = (MimeMultipart) mixed.getBodyPart(0).getContent();
        assertThat(alternative.getContentType()).startsWith("multipart/alternative");
        assertThat(alternative.getBodyPart(0).getContent()).isEqualTo("Bis bald");
        MimeMultipart related = (MimeMultipart) alternative.getBodyPart(1).getContent();
        assertThat(related.getContentType()).startsWith("multipart/related");
        assertThat(related.getCount()).isEqualTo(2);
        assertThat((String) related.getBodyPart(0).getContent()).contains("Bis bald", "cid:logo");
        Part bild = related.getBodyPart(1);
        assertThat(bild.getHeader("Content-ID")).containsExactly("<logo>");
        assertThat(bild.getDisposition()).isEqualTo(Part.INLINE);
        assertThat(bild.getFileName()).isEqualTo("logo.png");
        assertThat(bild.getContentType()).startsWith("image/png");
        assertThat(bild.getInputStream().readAllBytes()).containsExactly(1, 2, 3);
    }
}
