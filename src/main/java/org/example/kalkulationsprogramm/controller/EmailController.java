package org.example.kalkulationsprogramm.controller;

import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Email.EmailBeautifyRequest;
import org.example.kalkulationsprogramm.dto.Email.EmailBeautifyResponse;
import org.example.kalkulationsprogramm.dto.Email.EmailKiBezug;
import org.example.kalkulationsprogramm.dto.Email.EmailPreviewRequest;
import org.example.kalkulationsprogramm.dto.Email.EmailSchreibstil;
import org.example.kalkulationsprogramm.dto.Email.EmailSendRequest;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.example.kalkulationsprogramm.service.EmailAbsenderService;
import org.example.kalkulationsprogramm.service.EmailAiService;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.mail.SentMailArchiver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api/email")
@RequiredArgsConstructor
@Slf4j
public class EmailController {
    private final ProjektDokumentRepository dokumentRepository;
    private final AnfrageDokumentRepository anfrageDokumentRepository;
    private final AnfrageRepository anfrageRepository;
    private final org.example.kalkulationsprogramm.repository.EmailRepository emailRepository;
    private final EmailAiService emailAiService;
    private final EmailSignatureService emailSignatureService;
    private final FrontendUserProfileService frontendUserProfileService;
    private final DateiSpeicherService dateiSpeicherService;
    private final SystemSettingsService systemSettingsService;
    private final SentMailArchiver sentMailArchiver;
    private final DokumentFreigabeService dokumentFreigabeService;
    private final EmailAbsenderService emailAbsenderService;
    private final org.example.kalkulationsprogramm.service.FirmeninformationService firmeninformationService;

    @Value("${file.mail-attachment-dir}")
    private String mailAttachmentDir;

    /**
     * Liefert die im FirmaEditor konfigurierten, aktiven Absender-Adressen.
     * Wird {@code frontendUserId} mitgegeben, steht die dem Benutzer zuge-
     * wiesene Adresse als ERSTER Eintrag in der Liste - das Frontend kann
     * dann direkt {@code addresses[0]} als Default uebernehmen.
     */
    @GetMapping("/from-addresses")
    public ResponseEntity<java.util.List<String>> getFromAddresses(
            @org.springframework.web.bind.annotation.RequestParam(value = "frontendUserId", required = false) Long frontendUserId) {
        return ResponseEntity.ok(emailAbsenderService.getPrioritizedFromAddresses(frontendUserId));
    }

    /**
     * Auskunft fuer den Verfassen-Dialog: Laeuft der Versand von
     * Ausgangsgeschaeftsdokumenten ueber ein eigenes Postfach, und unter welcher
     * Adresse?
     *
     * <p>Ist das der Fall, darf der Benutzer den Absender fuer Rechnungen,
     * Angebote und Auftragsbestaetigungen nicht mehr frei waehlen — eine Adresse
     * aus der allgemeinen Absender-Liste wuerde nicht zum versendenden Postfach
     * passen und beim Empfaenger an SPF und DKIM scheitern. Das Frontend sperrt
     * das Feld deshalb und zeigt die tatsaechliche Adresse an.</p>
     *
     * <p>Bewusst ohne Zugangsdaten: Dieser Endpoint ist — anders als
     * {@code /api/settings/**} — nicht auf Administratoren beschraenkt, weil
     * jeder Sachbearbeiter Dokumente verschickt. Er liefert daher nur den
     * Schalter und die nach aussen ohnehin sichtbare Absender-Adresse.</p>
     */
    @GetMapping("/dokument-absender")
    public ResponseEntity<DokumentAbsenderResponse> getDokumentAbsender() {
        boolean aktiv = systemSettingsService.nutztDokumentMailKonto();
        return ResponseEntity.ok(new DokumentAbsenderResponse(
                aktiv,
                aktiv ? systemSettingsService.getDokumentMailKonto().fromAddress() : null));
    }

    /**
     * @param aktiv   laeuft der Dokumentversand ueber ein eigenes Postfach?
     * @param address dessen Absender-Adresse; {@code null}, wenn nicht aktiv
     */
    public record DokumentAbsenderResponse(boolean aktiv, String address) {}

    /**
     * Formuliert den eigenen Text einer Mail per KI neu (HTML rein, bereinigtes HTML raus;
     * Tabellen, Bilder und gesperrte Blöcke bleiben unverändert). Hat die KI etwas weggelassen, ist der Text leer und
     * {@code fehlendePunkte} nennt es. Leerer Text ergibt leer, 400 bei unbekanntem Stil, fehlendem Verlauf, zu langem
     * Text oder ungültigem Bezug, 503 solange „E-Mail-Texte verbessern“ in den KI-Funktionen nicht eingeschaltet ist, 502 bei KI-Fehler. Ablauf: {@link EmailAiService}.
     */
    @PostMapping("/beautify")
    public ResponseEntity<EmailBeautifyResponse> beautifyEmail(@RequestBody EmailBeautifyRequest request) {
        if (request == null || request.getBody() == null || request.getBody().trim().isEmpty()) {
            EmailKiBezug.geprueft(request == null ? null : request.getBezug());
            return ResponseEntity.ok(EmailBeautifyResponse.fertig(""));
        }
        EmailSchreibstil stil = EmailSchreibstil.ausAnfrage(request.getStil())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unbekannter Schreibstil."));
        try {
            return ResponseEntity.ok(emailAiService.beautify(request.getBody(), request.getContext(), stil, request.getBezug()));
        } catch (ResponseStatusException ex) {
            // Verständliche Meldung (z. B. „Kein Mail-Verlauf vorhanden“) an den Nutzer durchreichen
            throw ex;
        } catch (Exception ex) {
            // Nur die Fehlerart: die Ursachen zitieren Teile des E-Mail-Entwurfs.
            log.warn("KI-Formulierung fehlgeschlagen: {}", ex.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        }
    }

    @PostMapping("/preview")
    public ResponseEntity<EmailService.EmailContent> previewInvoiceEmail(@RequestBody EmailPreviewRequest request) {
        ProjektDokument doc = dokumentRepository.findById(request.getDokumentId()).orElse(null);
        String userName = resolveUserName(request.getBenutzer(), request.getFrontendUserId());

        // 1. Fallback: Anfrage oder Zeichnung (wenn doc null)
        if (doc == null) {
            var anfrageDocOpt = anfrageDokumentRepository.findById(request.getDokumentId());
            if (anfrageDocOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            var anfrageDoc = anfrageDocOpt.get();
            String name = anfrageDoc.getOriginalDateiname();
            if (name != null) {
                String lowerCase = name.toLowerCase();
                if (lowerCase.contains("zeichnung") || lowerCase.contains("entwurf")) {
                    String bv = "";
                    if (anfrageDoc instanceof AnfrageGeschaeftsdokument agd && agd.getAnfrage() != null) {
                        bv = agd.getAnfrage().getBauvorhaben();
                    }
                    if (bv == null)
                        bv = "";

                    EmailService.EmailContent content = EmailService.buildDrawingEmail(
                            request.getAnrede(),
                            userName,
                            bv);
                    try {
                        var sigOpt = getSignatureForFrontendUser(request.getFrontendUserId(), request.getBenutzer());
                        if (sigOpt.isPresent()) {
                            String html = content.htmlBody()
                                    + emailSignatureService.renderSignatureHtmlForPreview(sigOpt.get(), userName);
                            content = new EmailService.EmailContent(content.subject(), html);
                        }
                    } catch (Exception ignored) {
                    }
                    return ResponseEntity.ok(content);
                }
            }
            return ResponseEntity.notFound().build();
        }

        // 2. Technische Zeichnung (Projekt-Dokument)
        if (doc.getOriginalDateiname() != null) {
            String lowerCase = doc.getOriginalDateiname().toLowerCase();
            if (lowerCase.contains("zeichnung") || lowerCase.contains("entwurf")) {
                String bv = doc.getProjekt() != null ? doc.getProjekt().getBauvorhaben() : "";
                if (bv == null)
                    bv = "";

                EmailService.EmailContent content = EmailService.buildDrawingEmail(
                        request.getAnrede(),
                        userName,
                        bv);
                try {
                    var sigOpt = getSignatureForFrontendUser(request.getFrontendUserId(), request.getBenutzer());
                    if (sigOpt.isPresent()) {
                        String html = content.htmlBody()
                                + emailSignatureService.renderSignatureHtmlForPreview(sigOpt.get(), userName);
                        content = new EmailService.EmailContent(content.subject(), html);
                    }
                } catch (Exception ignored) {
                }
                return ResponseEntity.ok(content);
            }
        }

        // 3. Projekt-Geschäftsdokument (Rechnung / Anfrage / AB)
        if (!(doc instanceof ProjektGeschaeftsdokument gesDoc)) {
            return ResponseEntity.notFound().build();
        }

        Path storedPath = resolveStoredPath(gesDoc.getGespeicherterDateiname());
        if (storedPath == null) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
        String path = storedPath.toString();
        var projekt = gesDoc.getProjekt();
        String bauvorhaben = projekt != null ? projekt.getBauvorhaben() : "";
        String projektnummer = projekt != null ? projekt.getAuftragsnummer() : "";
        String kundenName = "";
        if (projekt != null && projekt.getKundenId() != null) {
            var kunde = projekt.getKundenId();
            kundenName = (kunde.getAnsprechspartner() != null && !kunde.getAnsprechspartner().isBlank())
                    ? kunde.getAnsprechspartner()
                    : (kunde.getName() != null ? kunde.getName() : "");
        }
        String betrag = gesDoc.getBruttoBetrag() != null
                ? NumberFormat.getCurrencyInstance(Locale.GERMANY).format(gesDoc.getBruttoBetrag())
                : "";

        // Zeichnung anhand der Geschäftsart (Legacy Check)
        if (gesDoc.getGeschaeftsdokumentart() != null
                && gesDoc.getGeschaeftsdokumentart().toLowerCase().contains("zeichnung")) {
            EmailService.EmailContent content = EmailService.buildDrawingEmail(
                    request.getAnrede(),
                    userName,
                    bauvorhaben);
            try {
                var sigOpt = getSignatureForFrontendUser(request.getFrontendUserId(), request.getBenutzer());
                if (sigOpt.isPresent()) {
                    String html = content.htmlBody()
                            + emailSignatureService.renderSignatureHtmlForPreview(sigOpt.get(), userName);
                    content = new EmailService.EmailContent(content.subject(), html);
                }
            } catch (Exception ignored) {
            }
            return ResponseEntity.ok(content);
        }

        EmailService.EmailContent content;
        if (gesDoc.getGeschaeftsdokumentart() != null &&
                gesDoc.getGeschaeftsdokumentart().toLowerCase().contains("angebot")) {
            content = EmailService.buildOfferEmail(
                    request.getAnrede(),
                    "",
                    bauvorhaben,
                    gesDoc.getDokumentid(),
                    userName,
                    request.getPosition());
        } else if (gesDoc.getGeschaeftsdokumentart() != null &&
                gesDoc.getGeschaeftsdokumentart().toLowerCase().contains("auftragsbest")) {
            content = EmailService.buildOrderConfirmationEmail(
                    path,
                    request.getAnrede(),
                    kundenName,
                    bauvorhaben,
                    projektnummer,
                    gesDoc.getDokumentid(),
                    betrag,
                    userName);
        } else {
            LocalDate rechnungsdatum = gesDoc.getRechnungsdatum() != null ? gesDoc.getRechnungsdatum()
                    : LocalDate.now();
            LocalDate faelligkeitsdatum = gesDoc.getFaelligkeitsdatum() != null ? gesDoc.getFaelligkeitsdatum()
                    : rechnungsdatum;
            String dokumentartHint = gesDoc.getGeschaeftsdokumentart();
            String mahnstufeHint = gesDoc.getMahnstufe() != null ? gesDoc.getMahnstufe().name() : null;
            content = EmailService.buildInvoiceEmailWithTypeHints(
                    path,
                    request.getAnrede(),
                    kundenName,
                    bauvorhaben,
                    projektnummer,
                    gesDoc.getDokumentid(),
                    rechnungsdatum,
                    faelligkeitsdatum,
                    betrag,
                    userName,
                    firmeninformationService.firmenangabenFuerEmail(),
                    dokumentartHint,
                    mahnstufeHint);
        }

        // Append configured signature for preview
        try {
            var sigOpt = getSignatureForFrontendUser(request.getFrontendUserId(), request.getBenutzer());
            if (sigOpt.isPresent()) {
                String html = content.htmlBody()
                        + emailSignatureService.renderSignatureHtmlForPreview(sigOpt.get(), userName);
                content = new EmailService.EmailContent(content.subject(), html);
            }
        } catch (Exception ignored) {
        }
        return ResponseEntity.ok(content);
    }

    @PostMapping("/preview/anfrage")
    public ResponseEntity<EmailService.EmailContent> previewOfferEmail(@RequestBody EmailPreviewRequest request) {
        AnfrageDokument doc = anfrageDokumentRepository.findById(request.getDokumentId()).orElse(null);

        if (!(doc instanceof AnfrageGeschaeftsdokument gesDoc)) {
            return ResponseEntity.notFound().build();
        }
        Anfrage anfrage = gesDoc.getAnfrage();

        String userName = resolveUserName(request.getBenutzer(), request.getFrontendUserId());
        // Zeichnung/Entwurf beim Anfragesdokument -> Zeichnungs-E-Mail
        if (doc.getOriginalDateiname() != null) {
            String lowerCase = doc.getOriginalDateiname().toLowerCase();
            if (lowerCase.contains("zeichnung") || lowerCase.contains("entwurf")) {
                EmailService.EmailContent content = EmailService.buildDrawingEmail(
                        request.getAnrede(),
                        userName,
                        anfrage.getBauvorhaben() != null ? anfrage.getBauvorhaben() : "");

                return ResponseEntity.ok(content);
            }
        }

        if (gesDoc.getGeschaeftsdokumentart() != null
                && gesDoc.getGeschaeftsdokumentart().toLowerCase().contains("zeichnung")) {
            EmailService.EmailContent content = EmailService.buildDrawingEmail(
                    request.getAnrede(),
                    userName,
                    request.getBauvorhaben());
            return ResponseEntity.ok(content);
        }
        String bauvorhaben = request.getBauvorhaben() != null ? request.getBauvorhaben()
                : (anfrage.getBauvorhaben() != null ? anfrage.getBauvorhaben() : "");
        EmailService.EmailContent content = EmailService.buildOfferEmail(
                request.getAnrede(),
                anfrage.getKunde() != null ? anfrage.getKunde().getName() : "",
                bauvorhaben,
                gesDoc.getDokumentid(),
                userName,
                request.getPosition() != null ? request.getPosition() : "");
        try {
            var sigOpt = getSignatureForFrontendUser(request.getFrontendUserId(), request.getBenutzer());
            if (sigOpt.isPresent()) {
                String html = content.htmlBody()
                        + emailSignatureService.renderSignatureHtmlForPreview(sigOpt.get(), userName);
                content = new EmailService.EmailContent(content.subject(), html);
            }
        } catch (Exception ignored) {
        }
        return ResponseEntity.ok(content);
    }

    @PostMapping("/send")
    public ResponseEntity<Void> sendInvoiceEmail(@RequestBody EmailSendRequest request) {
        ProjektDokument doc = dokumentRepository.findById(request.getDokumentId()).orElse(null);
        if (doc == null) {
            return ResponseEntity.notFound().build();
        }

        Path storedPath = resolveStoredPath(doc.getGespeicherterDateiname());
        if (storedPath == null) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
        String path = storedPath.toString();
        String userName = resolveUserName(request.getBenutzer(), request.getFrontendUserId());

        // Ausgangsgeschaeftsdokument: laeuft ueber das dafuer eingerichtete Konto,
        // sonst unveraendert ueber das Standard-Konto.
        SystemSettingsService.MailKonto konto = systemSettingsService.getDokumentMailKonto();
        String absender = systemSettingsService.nutztDokumentMailKonto()
                ? konto.fromAddress()
                : request.getFromAddress();
        EmailService service = new EmailService(
                konto.host(), konto.port(), konto.username(), konto.password())
                .mitAbsenderName(konto.fromName())
                // Kopie in das Postfach, das die Mail auch verschickt hat.
                .mitSentKopie(systemSettingsService.nutztDokumentMailKonto()
                        ? sentMailArchiver.fuerDokumentKonto()
                        : sentMailArchiver);
        String messageId;
        try {
            String finalHtml = Optional.ofNullable(request.getHtmlBody()).orElse("");
            // Wenn dies eine Angebots-/AB-Mail eines Projekts ist: digitalen Freigabe-Link
            // VOR der Signatur einbetten. Erzeugt einen Datenbank-Eintrag mit UUID + Hash.
            if (doc instanceof ProjektGeschaeftsdokument gesDokument) {
                finalHtml = appendFreigabeLinkProjekt(finalHtml, gesDokument, request.getRecipient());
            }
            java.util.Map<String, java.io.File> inline = new java.util.HashMap<>();
            var sigOpt = getSignatureForFrontendUser(request.getFrontendUserId(), request.getBenutzer());
            if (sigOpt.isPresent()) {
                finalHtml = emailSignatureService.ensureSignaturePresentOnce(finalHtml, sigOpt.get(), userName);
                inline = emailSignatureService.buildInlineCidFileMap(sigOpt.get());
            }
            messageId = service.sendEmailAndReturnMessageIdWithInline(
                    request.getRecipient(),
                    request.getCc(),
                    absender,
                    request.getSubject(),
                    finalHtml,
                    inline,
                    path,
                    doc.getOriginalDateiname());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
        // ProcessedEmail-Logik entfernt - wird nun über das neue unified Email-System
        // gehandhabt
        doc.setEmailVersandDatum(LocalDate.now());
        dokumentRepository.save(doc);

        // Persist using Unified Email Entity
        try {
            if (doc instanceof ProjektGeschaeftsdokument gesDoc) {
                var projekt = gesDoc.getProjekt();
                if (projekt != null) {
                    var email = new Email();
                    email.assignToProjekt(projekt);
                    // Das Archiv haelt fest, was tatsaechlich rausging – nicht,
                    // was im Editor ausgewaehlt war.
                    email.setFromAddress(absender);
                    email.extractSenderDomain();
                    email.setRecipient(request.getRecipient());
                    email.setCc(request.getCc());
                    email.setSubject(request.getSubject());
                    email.setHtmlBody(request.getHtmlBody());
                    email.setRawBody(request.getHtmlBody());
                    email.setBody(org.example.kalkulationsprogramm.util.EmailHtmlSanitizer
                            .htmlToPlainText(request.getHtmlBody()));
                    email.setSentAt(java.time.LocalDateTime.now());
                    email.setDirection(EmailDirection.OUT);
                    email.setRead(true);
                    email.setMessageId(messageId);
                    email = emailRepository.save(email);

                    // Copy attachment into email directory
                    java.nio.file.Path src = storedPath.toAbsolutePath().normalize();
                    java.nio.file.Path dstDir = Path.of(mailAttachmentDir).toAbsolutePath().normalize()
                            .resolve("attachments").resolve(String.valueOf(email.getId()));
                    try {
                        java.nio.file.Files.createDirectories(dstDir);
                    } catch (Exception ignored) {
                    }
                    String storedName = java.util.UUID.randomUUID() + "_" + doc.getOriginalDateiname();
                    java.nio.file.Path dst = dstDir.resolve(storedName);
                    try {
                        java.nio.file.Files.copy(src, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    } catch (Exception ignored) {
                    }

                    var att = new EmailAttachment();
                    att.setEmail(email);
                    att.setOriginalFilename(doc.getOriginalDateiname());
                    att.setStoredFilename(storedName);
                    try {
                        att.setSizeBytes(java.nio.file.Files.size(dst));
                    } catch (Exception e) {
                        att.setSizeBytes(0L);
                    }
                    att.setMimeType(java.nio.file.Files.probeContentType(dst));

                    email.addAttachment(att);
                    emailRepository.save(email);
                }
            }
        } catch (Exception ignored) {
            log.error("Fehler beim Speichern der gesendeten Projekt-Email", ignored);
        }

        return ResponseEntity.ok().build();
    }

    @PostMapping("/send/anfrage")
    public ResponseEntity<Void> sendOfferEmail(@RequestBody EmailSendRequest request) {
        AnfrageDokument doc = anfrageDokumentRepository.findById(request.getDokumentId()).orElse(null);
        if (!(doc instanceof AnfrageGeschaeftsdokument gesDoc)) {
            return ResponseEntity.notFound().build();
        }
        Anfrage anfrage = gesDoc.getAnfrage();
        Path storedPath = resolveStoredPath(gesDoc.getGespeicherterDateiname());
        if (storedPath == null) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
        String path = storedPath.toString();
        String userName = resolveUserName(request.getBenutzer(), request.getFrontendUserId());
        // Ausgangsgeschaeftsdokument: siehe sendInvoiceEmail(...).
        SystemSettingsService.MailKonto konto = systemSettingsService.getDokumentMailKonto();
        String absender = systemSettingsService.nutztDokumentMailKonto()
                ? konto.fromAddress()
                : request.getFromAddress();
        EmailService service = new EmailService(
                konto.host(), konto.port(), konto.username(), konto.password())
                .mitAbsenderName(konto.fromName())
                // Kopie in das Postfach, das die Mail auch verschickt hat.
                .mitSentKopie(systemSettingsService.nutztDokumentMailKonto()
                        ? sentMailArchiver.fuerDokumentKonto()
                        : sentMailArchiver);
        String messageId;
        try {
            String finalHtml = Optional.ofNullable(request.getHtmlBody()).orElse("");
            // Digitalen Freigabe-Link VOR der Signatur einbetten (nur Angebot/AB).
            finalHtml = appendFreigabeLinkAnfrage(finalHtml, gesDoc, request.getRecipient());
            java.util.Map<String, java.io.File> inline = new java.util.HashMap<>();
            var sigOpt = getSignatureForFrontendUser(request.getFrontendUserId(), request.getBenutzer());
            if (sigOpt.isPresent()) {
                finalHtml = emailSignatureService.ensureSignaturePresentOnce(finalHtml, sigOpt.get(), userName);
                inline = emailSignatureService.buildInlineCidFileMap(sigOpt.get());
            }
            messageId = service.sendEmailAndReturnMessageIdWithInline(
                    request.getRecipient(),
                    request.getCc(),
                    absender,
                    request.getSubject(),
                    finalHtml,
                    inline,
                    path,
                    gesDoc.getOriginalDateiname());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
        // ProcessedEmail-Logik entfernt - wird nun über das neue unified Email-System
        // gehandhabt
        if (request.getRecipient() != null && !request.getRecipient().isBlank()) {
            boolean inKunde = anfrage.getKunde() != null && anfrage.getKunde().getKundenEmails() != null
                    && anfrage.getKunde().getKundenEmails().contains(request.getRecipient());
            boolean inAnfrage = anfrage.getKundenEmails() != null
                    && anfrage.getKundenEmails().contains(request.getRecipient());

            if (!inKunde && !inAnfrage) {
                if (anfrage.getKundenEmails() == null) {
                    anfrage.setKundenEmails(new java.util.ArrayList<>());
                }
                anfrage.getKundenEmails().add(request.getRecipient());
            }
        }
        if (request.getBauvorhaben() != null) {
            anfrage.setBauvorhaben(request.getBauvorhaben());
        }
        anfrage.setEmailVersandDatum(LocalDate.now());
        anfrageRepository.save(anfrage);
        gesDoc.setEmailVersandDatum(LocalDate.now());
        anfrageDokumentRepository.save(gesDoc);
        // Persist using Unified Email Entity
        try {
            if (anfrage != null) {
                var email = new Email();
                email.assignToAnfrage(anfrage);
                // Das Archiv haelt fest, was tatsaechlich rausging.
                email.setFromAddress(absender);
                email.extractSenderDomain();
                email.setRecipient(request.getRecipient());
                email.setCc(request.getCc());
                email.setSubject(request.getSubject());
                email.setHtmlBody(request.getHtmlBody());
                email.setRawBody(request.getHtmlBody());
                email.setBody(org.example.kalkulationsprogramm.util.EmailHtmlSanitizer
                        .htmlToPlainText(request.getHtmlBody()));
                email.setSentAt(java.time.LocalDateTime.now());
                email.setDirection(EmailDirection.OUT);
                email.setRead(true);
                email.setMessageId(messageId);
                email = emailRepository.save(email);

                java.nio.file.Path src = storedPath.toAbsolutePath().normalize();

                // New structure: emails/<id>/attachments
                java.nio.file.Path dstDir = Path.of(mailAttachmentDir).toAbsolutePath().normalize()
                        .resolve("attachments").resolve(String.valueOf(email.getId()));

                try {
                    java.nio.file.Files.createDirectories(dstDir);
                } catch (Exception ignored) {
                }
                String storedName = java.util.UUID.randomUUID() + "_" + gesDoc.getOriginalDateiname();
                java.nio.file.Path dst = dstDir.resolve(storedName);
                try {
                    java.nio.file.Files.copy(src, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception ignored) {
                }

                var att = new EmailAttachment();
                att.setEmail(email);
                att.setOriginalFilename(gesDoc.getOriginalDateiname());
                att.setStoredFilename(storedName);
                try {
                    att.setSizeBytes(java.nio.file.Files.size(dst));
                } catch (Exception e) {
                    att.setSizeBytes(0L);
                }
                att.setMimeType(java.nio.file.Files.probeContentType(dst));

                email.addAttachment(att);
                emailRepository.save(email);
            }
        } catch (Exception ignored) {
            log.error("Fehler beim Speichern der gesendeten Anfrage-Email", ignored);
        }
        return ResponseEntity.ok().build();
    }

    /**
     * Wenn das Anfrage-Geschäftsdokument ein Angebot oder eine Auftragsbestätigung ist,
     * wird eine neue {@link DokumentFreigabe} erzeugt und ein hartkodierter Link-Block in
     * den HTML-Body eingefügt. Der Block landet vor der Signatur, weil
     * {@link EmailSignatureService#ensureSignaturePresentOnce} hinten anhängt.
     */
    private String appendFreigabeLinkAnfrage(String html, AnfrageGeschaeftsdokument gesDoc, String recipient) {
        if (!istAngebotOderAB(gesDoc.getGeschaeftsdokumentart())) {
            return html;
        }
        try {
            String kundeName = gesDoc.getAnfrage() != null && gesDoc.getAnfrage().getKunde() != null
                    ? gesDoc.getAnfrage().getKunde().getName() : null;
            DokumentFreigabe freigabe = dokumentFreigabeService.erstelleFuerAnfrage(gesDoc, kundeName, recipient);
            return html + buildFreigabeBlock(freigabe, dokumentFreigabeService.buildPublicUrl(freigabe),
                    gesDoc.getGeschaeftsdokumentart());
        } catch (Exception e) {
            log.warn("Freigabe-Link für Anfrage-Dokument {} konnte nicht erzeugt werden: {}",
                    gesDoc.getId(), e.getMessage());
            return html;
        }
    }

    /**
     * Pendant zu {@link #appendFreigabeLinkAnfrage} für Projekt-Geschäftsdokumente.
     */
    private String appendFreigabeLinkProjekt(String html, ProjektGeschaeftsdokument gesDoc, String recipient) {
        if (!istAngebotOderAB(gesDoc.getGeschaeftsdokumentart())) {
            return html;
        }
        try {
            String kundeName = gesDoc.getProjekt() != null && gesDoc.getProjekt().getKundenId() != null
                    ? gesDoc.getProjekt().getKundenId().getName() : null;
            DokumentFreigabe freigabe = dokumentFreigabeService.erstelleFuerProjekt(gesDoc, kundeName, recipient);
            return html + buildFreigabeBlock(freigabe, dokumentFreigabeService.buildPublicUrl(freigabe),
                    gesDoc.getGeschaeftsdokumentart());
        } catch (Exception e) {
            log.warn("Freigabe-Link für Projekt-Dokument {} konnte nicht erzeugt werden: {}",
                    gesDoc.getId(), e.getMessage());
            return html;
        }
    }

    private static boolean istAngebotOderAB(String art) {
        if (art == null) return false;
        String lower = art.toLowerCase(Locale.GERMAN);
        return lower.contains("angebot")
                || lower.contains("auftragsbest"); // matched "Auftragsbestätigung", "Auftragsbestaetigung"
    }

    /**
     * Baut den Freigabe-Block über {@link DokumentFreigabeService#buildFreigabeBlockHtml}.
     * Früher lag hier eine eigene Kopie des HTML — die lief auseinander (andere Akzentfarbe,
     * hart eingetragene "14 Tage" statt echtem Ablaufdatum). Beide Wege nutzen jetzt
     * dieselbe Quelle, damit der Block nur an einer Stelle gepflegt werden muss.
     * Die Freigabe wird komplett durchgereicht, damit Tageszahl und Ablaufdatum aus
     * derselben Entität stammen und nicht erneut auseinanderlaufen können.
     */
    private static String buildFreigabeBlock(DokumentFreigabe freigabe, String url, String dokumentArt) {
        return DokumentFreigabeService.buildFreigabeBlockHtml(url, dokumentArt, freigabe);
    }

    private Optional<EmailSignature> getSignatureForFrontendUser(Long frontendUserId, String displayName) {
        try {
            // Benutzer immer mit der eigenen Signatur, nur Admins mit der eines Kollegen.
            return emailSignatureService.getVersandSignatur(frontendUserId, displayName);
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    private String resolveUserName(String providedName, Long frontendUserId) {
        if (providedName != null && !providedName.isBlank()) {
            return providedName;
        }
        return frontendUserProfileService.findById(frontendUserId)
                .or(() -> frontendUserProfileService.findByDisplayName(providedName))
                .map(FrontendUserProfile::getDisplayName)
                .filter(name -> name != null && !name.isBlank())
                .orElse(null);
    }

    private java.nio.file.Path resolveStoredPath(String storedFileName) {
        if (storedFileName == null || storedFileName.isBlank()) {
            return null;
        }
        try {
            Resource resource = dateiSpeicherService.ladeDokumentAlsResource(storedFileName);
            if (resource != null && resource.exists()) {
                return resource.getFile().toPath();
            }
        } catch (Exception ex) {
            log.warn("Konnte gespeicherten Pfad für {} nicht ermitteln", storedFileName, ex);
        }
        return null;
    }
}
