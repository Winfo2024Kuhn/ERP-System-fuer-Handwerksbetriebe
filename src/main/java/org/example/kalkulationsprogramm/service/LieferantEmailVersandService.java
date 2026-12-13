package org.example.kalkulationsprogramm.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantEmailDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektEmailDto;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.mail.SmtpVersandFabrik;
import org.example.kalkulationsprogramm.util.EmailHtmlSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Schickt eine Mail an einen Lieferanten (Reiter „E-Mails“): Signatur des Absenders
 * anhängen, Mail samt Anhängen im E-Mail-Archiv des Lieferanten ablegen, über SMTP senden.
 */
@Service
public class LieferantEmailVersandService {

    private static final Logger log = LoggerFactory.getLogger(LieferantEmailVersandService.class);

    private final EmailRepository emailRepository;
    private final SmtpVersandFabrik versandFabrik;
    private final EmailSignatureService emailSignatureService;
    private final FrontendUserProfileService frontendUserProfileService;
    private final String mailAttachmentDir;

    public LieferantEmailVersandService(EmailRepository emailRepository,
            SmtpVersandFabrik versandFabrik,
            EmailSignatureService emailSignatureService,
            FrontendUserProfileService frontendUserProfileService,
            @Value("${file.mail-attachment-dir}") String mailAttachmentDir) {
        this.emailRepository = emailRepository;
        this.versandFabrik = versandFabrik;
        this.emailSignatureService = emailSignatureService;
        this.frontendUserProfileService = frontendUserProfileService;
        this.mailAttachmentDir = mailAttachmentDir;
    }

    /**
     * Sendet die Mail und legt sie beim Lieferanten ab.
     *
     * @return die gesendete Mail; leer, wenn Ablage oder Versand scheiterten
     */
    public Optional<LieferantEmailDto> sende(Lieferanten lieferant, ProjektEmailDto dto, MultipartFile[] anhaenge) {
        EmailService emailService = versandFabrik.ausSystemEinstellungen();

        String htmlBody = dto.getBody() != null ? dto.getBody() : "";
        String userName = benutzerName(dto.getBenutzer(), dto.getFrontendUserId());

        Map<String, File> inline = new HashMap<>();
        try {
            var signatur = versandSignatur(dto.getFrontendUserId(), dto.getBenutzer());
            if (signatur.isPresent()) {
                htmlBody = emailSignatureService.ensureSignaturePresentOnce(htmlBody, signatur.get(), userName);
                inline = emailSignatureService.buildInlineCidFileMap(signatur.get());
            }
        } catch (Exception e) {
            // Ohne Signatur senden statt gar nicht.
        }

        try {
            Email email = emailRepository.save(neueMail(lieferant, dto, htmlBody));
            List<EmailService.Attachment> versandAnhaenge = new ArrayList<>();
            if (anhaenge != null) {
                versandAnhaenge = legeAnhaengeAb(email, anhaenge);
                email = emailRepository.save(email);
            }

            String msgId = emailService.sendEmailWithMultipleAttachments(
                    String.join(",", dto.getRecipients()), null, dto.getSender(), dto.getSubject(),
                    htmlBody, inline, versandAnhaenge);
            email.setMessageId(msgId);
            emailRepository.save(email);
            return Optional.of(antwort(email));
        } catch (Exception e) {
            // Nur die Fehlerart: Meldungen können Adressen oder Dateinamen enthalten (DSGVO).
            log.warn("Mail an Lieferant {} nicht gesendet: {}", lieferant.getId(), e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static Email neueMail(Lieferanten lieferant, ProjektEmailDto dto, String htmlBody) {
        Email email = new Email();
        email.assignToLieferant(lieferant);
        email.setFromAddress(dto.getSender());
        email.setRecipient(String.join(",", dto.getRecipients()));
        email.setSubject(dto.getSubject());
        email.setHtmlBody(htmlBody);
        email.setRawBody(htmlBody);
        email.setBody(EmailHtmlSanitizer.htmlToPlainText(htmlBody));
        email.setSentAt(LocalDateTime.now());
        email.setDirection(EmailDirection.OUT);
        email.setRead(true);
        return email;
    }

    /**
     * Legt die Anhänge unter {@code <mail-attachment-dir>/attachments/<mailId>/} ab (bereinigter
     * Name mit UUID-Präfix, Traversal-Schutz) und gibt sie als In-Memory-Bytes für den Versand zurück.
     */
    private List<EmailService.Attachment> legeAnhaengeAb(Email email, MultipartFile[] anhaenge) throws IOException {
        Path zielOrdner = Path.of(mailAttachmentDir).toAbsolutePath().normalize()
                .resolve("attachments").resolve(String.valueOf(email.getId())).normalize();
        Files.createDirectories(zielOrdner);

        List<EmailService.Attachment> versand = new ArrayList<>();
        for (MultipartFile datei : anhaenge) {
            if (datei.isEmpty()) {
                continue;
            }
            String rohName = datei.getOriginalFilename() != null ? datei.getOriginalFilename() : "attachment";
            String sichererName = Path.of(rohName).getFileName().toString().replaceAll("[\\\\/:*?\"<>|]", "_");
            String gespeicherterName = UUID.randomUUID() + "_" + sichererName;
            Path ziel = zielOrdner.resolve(gespeicherterName).normalize();
            if (!ziel.startsWith(zielOrdner)) {
                throw new IllegalArgumentException("Ungültiger Dateiname für Anhang");
            }
            datei.transferTo(ziel);

            var anhang = new EmailAttachment();
            anhang.setEmail(email);
            anhang.setOriginalFilename(rohName);
            anhang.setStoredFilename(gespeicherterName);
            anhang.setSizeBytes(datei.getSize());
            anhang.setMimeType(datei.getContentType());
            email.addAttachment(anhang);

            versand.add(new EmailService.Attachment(datei.getBytes(), sichererName, datei.getContentType()));
        }
        return versand;
    }

    private static LieferantEmailDto antwort(Email email) {
        LieferantEmailDto dto = new LieferantEmailDto();
        dto.setId(email.getId());
        dto.setSubject(email.getSubject());
        dto.setFrom(email.getFromAddress());
        dto.setTo(email.getRecipient());
        dto.setSentAt(email.getSentAt());
        dto.setDirection(EmailDirection.OUT);
        return dto;
    }

    /** Benutzer immer mit der eigenen Signatur, nur Admins mit der eines Kollegen. */
    private Optional<EmailSignature> versandSignatur(Long frontendUserId, String anzeigename) {
        try {
            return emailSignatureService.getVersandSignatur(frontendUserId, anzeigename);
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    private String benutzerName(String angegebenerName, Long frontendUserId) {
        if (angegebenerName != null && !angegebenerName.isBlank()) {
            return angegebenerName;
        }
        return frontendUserProfileService.findById(frontendUserId)
                .map(FrontendUserProfile::getDisplayName)
                .filter(name -> name != null && !name.isBlank())
                .orElse(null);
    }
}
