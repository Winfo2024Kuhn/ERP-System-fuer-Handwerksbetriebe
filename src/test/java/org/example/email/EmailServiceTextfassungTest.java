package org.example.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.withSettings;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockMakers;
import org.mockito.MockedStatic;

import jakarta.mail.Message;
import jakarta.mail.Transport;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

/** Jeder Versandweg schickt Text und HTML: mixed > alternative > [Text, related > (HTML, Bilder)], Anhänge an mixed. */
class EmailServiceTextfassungTest {

    private static final String HTML = "<p>Grüße an Max</p><img src=\"cid:plan\">";
    private static final String TEXT = "Grüße an Max";

    @TempDir
    Path ordner;

    private final EmailService service = new EmailService("smtp.example.com", 465, "info@example.com", "dummy");

    @FunctionalInterface
    private interface Versand {
        void sende() throws Exception;
    }

    /** Fängt die Mail ab und liest sie aus ihren Rohdaten neu ein, wie es der Empfänger tut. */
    private static MimeMultipart gesendet(Versand versand) throws Exception {
        AtomicReference<Message> mail = new AtomicReference<>();
        try (MockedStatic<Transport> transport = mockStatic(Transport.class, withSettings().mockMaker(MockMakers.INLINE))) {
            transport.when(() -> Transport.send(any(Message.class))).thenAnswer(inv -> {
                mail.set(inv.getArgument(0));
                mail.get().saveChanges();
                return null;
            });
            versand.sende();
        }
        ByteArrayOutputStream roh = new ByteArrayOutputStream();
        mail.get().writeTo(roh);
        return (MimeMultipart) new MimeMessage(null, new ByteArrayInputStream(roh.toByteArray())).getContent();
    }

    /** Prüft Text- und HTML-Teil und liefert den related-Teil für die Bilder. */
    private static MimeMultipart pruefeInhalt(MimeMultipart mixed, String text) throws Exception {
        assertThat(mixed.getContentType()).startsWith("multipart/mixed");
        MimeMultipart alternative = (MimeMultipart) mixed.getBodyPart(0).getContent();
        assertThat(alternative.getContentType()).startsWith("multipart/alternative");
        assertThat(alternative.getCount()).isEqualTo(2);
        assertThat(alternative.getBodyPart(0).getContentType()).containsIgnoringCase("text/plain").containsIgnoringCase("utf-8");
        assertThat(alternative.getBodyPart(0).getContent()).isEqualTo(text);
        MimeMultipart related = (MimeMultipart) alternative.getBodyPart(1).getContent();
        assertThat(related.getContentType()).startsWith("multipart/related");
        assertThat(related.getBodyPart(0).getContentType()).containsIgnoringCase("text/html");
        return related;
    }

    @Test
    @DisplayName("Einfacher Versand: HTML unverändert, die Datei hängt außen")
    void einfacherVersand() throws Exception {
        Path pdf = Files.write(ordner.resolve("quelle.pdf"), new byte[] { 1 });

        MimeMultipart mixed = gesendet(() -> service.sendEmailAndReturnMessageId("max@example.com", null,
                "info@example.com", "Betreff", HTML, pdf.toString(), "Angebot.pdf"));

        MimeMultipart related = pruefeInhalt(mixed, TEXT);
        assertThat(related.getBodyPart(0).getContent()).isEqualTo(HTML);
        assertThat(mixed.getCount()).isEqualTo(2);
        assertThat(mixed.getBodyPart(1).getFileName()).isEqualTo("Angebot.pdf");
    }

    @Test
    @DisplayName("Versand mit Inline-Bildern (Abwesenheit)")
    void versandMitInlineBildern() throws Exception {
        Path plan = Files.write(ordner.resolve("plan.png"), new byte[] { 1 });

        MimeMultipart mixed = gesendet(() -> service.sendEmailAndReturnMessageIdWithInline("max@example.com",
                "info@example.com", "Betreff", HTML, Map.of("plan", plan.toFile())));

        assertThat(((MimeBodyPart) pruefeInhalt(mixed, TEXT).getBodyPart(1)).getContentID()).isEqualTo("<plan>");
        assertThat(mixed.getCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Versand mit mehreren Anhängen: Reihenfolge der Anhänge bleibt")
    void versandMitMehrerenAnhaengen() throws Exception {
        Path plan = Files.write(ordner.resolve("plan.png"), new byte[] { 1 });

        MimeMultipart mixed = gesendet(() -> service.sendEmailWithMultipleAttachments("max@example.com", null,
                "info@example.com", "Betreff", HTML, Map.of("plan", plan.toFile()),
                List.of(new EmailService.Attachment(new byte[] { 1 }, "a.pdf", "application/pdf"),
                        new EmailService.Attachment(new byte[] { 2 }, "b.pdf", "application/pdf"))));

        assertThat(((MimeBodyPart) pruefeInhalt(mixed, TEXT).getBodyPart(1)).getContentID()).isEqualTo("<plan>");
        assertThat(mixed.getCount()).isEqualTo(3);
        assertThat(mixed.getBodyPart(1).getFileName()).isEqualTo("a.pdf");
        assertThat(mixed.getBodyPart(2).getFileName()).isEqualTo("b.pdf");
    }

    @Test
    @DisplayName("Ohne Inhalt geht die Mail trotzdem raus, mit leerem Text")
    void ohneInhalt() throws Exception {
        MimeMultipart mixed = gesendet(() -> service.sendEmailWithMultipleAttachments("max@example.com", null,
                "info@example.com", "Betreff", null, null, null));

        assertThat(pruefeInhalt(mixed, "").getBodyPart(0).getContent()).isEqualTo("");
    }
}
