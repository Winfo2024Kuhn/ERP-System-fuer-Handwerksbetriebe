package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.mail.BodyPart;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.internet.MimeUtility;
import lombok.extern.slf4j.Slf4j;

/**
 * Speichert die Anhänge einer abgerufenen Nachricht (auch Inline-Bilder mit Content-ID) als
 * Datei im Anhang-Ordner und als {@link EmailAttachment} an der Mail. Der gespeicherte Dateiname
 * ist eine zufällige Kennung plus bereinigter Originalname (kein Pfad aus der Mail). Läuft in der
 * Import-Transaktion des Aufrufers.
 */
@Slf4j
@Component
public class EmailAnhangSpeicher {

    private final EmailAttachmentRepository attachmentRepository;
    private final String mailAttachmentDir;

    public EmailAnhangSpeicher(EmailAttachmentRepository attachmentRepository,
            @Value("${file.mail-attachment-dir}") String mailAttachmentDir) {
        this.attachmentRepository = attachmentRepository;
        this.mailAttachmentDir = mailAttachmentDir;
    }

    /** Speichert alle Anhänge der Nachricht an der (schon gespeicherten) Mail. */
    void speichereAnhaenge(Message msg, Email email) throws MessagingException, IOException {
        Object content = msg.getContent();
        if (content instanceof MimeMultipart multipart) {
            processAttachmentsFromMultipart(multipart, email);
        }
    }

    private void processAttachmentsFromMultipart(MimeMultipart multipart, Email email)
            throws MessagingException, IOException {
        for (int i = 0; i < multipart.getCount(); i++) {
            BodyPart part = multipart.getBodyPart(i);
            String disposition = part.getDisposition();

            if (Part.ATTACHMENT.equalsIgnoreCase(disposition) ||
                    Part.INLINE.equalsIgnoreCase(disposition)) {

                String filename = decodeFilename(part.getFileName());
                if (filename != null) {
                    saveAttachment(part, email, Part.INLINE.equalsIgnoreCase(disposition));
                }
            }

            // Rekursiv für nested Multiparts
            if (part.getContent() instanceof MimeMultipart nested) {
                processAttachmentsFromMultipart(nested, email);
            }
        }
    }

    /** Speichert ein Attachment auf der Festplatte und in der DB. */
    private void saveAttachment(BodyPart part, Email email, boolean inline)
            throws MessagingException, IOException {

        String originalFilename = decodeFilename(part.getFileName());
        String storedFilename = UUID.randomUUID().toString() + "_" + sanitizeFilename(originalFilename);

        // Verzeichnis: Flat Structure (User Request)
        Path baseDir = Path.of(mailAttachmentDir).toAbsolutePath().normalize();

        if (!Files.exists(baseDir)) {
            Files.createDirectories(baseDir);
        }

        // Datei speichern
        Path filePath = baseDir.resolve(storedFilename).normalize();
        if (!filePath.startsWith(baseDir)) {
            throw new IOException("Anhang liegt außerhalb des Anhang-Ordners.");
        }
        try (InputStream is = part.getInputStream()) {
            Files.copy(is, filePath);
        }

        // Entity erstellen
        EmailAttachment attachment = new EmailAttachment();
        attachment.setOriginalFilename(originalFilename);
        attachment.setStoredFilename(storedFilename);
        attachment.setMimeType(part.getContentType());
        attachment.setInlineAttachment(inline);
        attachment.setSizeBytes(Files.size(filePath));

        // Content-ID für Inline-Bilder
        if (part instanceof MimeBodyPart mbp) {
            String[] cidHeaders = mbp.getHeader("Content-ID");
            if (cidHeaders != null && cidHeaders.length > 0) {
                attachment.setContentId(cidHeaders[0].replaceAll("[<>]", ""));
            }
        }

        email.addAttachment(attachment);
        attachmentRepository.save(attachment);
    }

    /**
     * Dekodiert MIME encoded-word Dateinamen (RFC 2047), z.B.
     * {@code =?iso-8859-1?Q?Stahltr=E4ger.pdf?=} → {@code Stahlträger.pdf}.
     * Gibt den Originalstring zurück wenn die Dekodierung fehlschlägt.
     */
    static String decodeFilename(String filename) {
        if (filename == null) return null;
        try {
            return MimeUtility.decodeText(filename);
        } catch (Exception e) {
            log.debug("MIME filename decoding failed for '{}': {}", filename, e.getMessage());
            return filename;
        }
    }

    private static String sanitizeFilename(String filename) {
        if (filename == null)
            return "unknown";
        return filename.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
