package org.example.kalkulationsprogramm.controller;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Anrede;
import org.example.kalkulationsprogramm.dto.FirmeninformationDto;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.example.kalkulationsprogramm.service.EmailTextTemplateService;
import org.example.kalkulationsprogramm.service.skonto.SkontoMailtexte;
import org.example.kalkulationsprogramm.service.FirmeninformationService;
import org.example.kalkulationsprogramm.util.Briefanrede;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.Data;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/email/template")
public class EmailTemplateController {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DISPLAY_DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final String REVIEW_LINK_LABEL = "Jetzt Bewertung abgeben";

    private final EmailTextTemplateService emailTextTemplateService;
    private final DokumentFreigabeService dokumentFreigabeService;
    private final FirmeninformationService firmeninformationService;
    private final SkontoMailtexte skontoMailtexte;

    @PostMapping
    public ResponseEntity<EmailTemplateResponse> generateTemplate(@RequestBody EmailTemplateRequest request) {
        if (request.getDokumentTyp() == null || request.getDokumentTyp().isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        String dokumentTyp = request.getDokumentTyp().toUpperCase();

        try {
            EmailService.EmailContent content = renderFromDbTemplate(dokumentTyp, request);
            if (content == null) {
                content = renderFallback(dokumentTyp, request);
            }

            String body = content.htmlBody();

            // Angebote UND Nachtragsangebote bekommen einen digitalen Freigabe-Link.
            // Auftragsbestätigungen werden vom Büro versendet — der Kunde hat dem Angebot
            // bereits zugestimmt, eine zweite digitale Bestätigung waere irreführend.
            // Der Anwender kann die Online-Annahme beim Versand abwählen (mitFreigabe=false).
            // Ein noch offener älterer Link desselben Angebots wird dann erst beim tatsächlichen
            // Senden zurückgezogen (FreigabeAbloesungService, nach Rückfrage im Editor) – nicht
            // hier, damit ein abgebrochener Versand nichts verändert.
            if ((dokumentTyp.equals("ANGEBOT") || dokumentTyp.equals("NACHTRAGSANGEBOT"))
                    && request.getDokumentId() != null
                    && !Boolean.FALSE.equals(request.getMitFreigabe())) {
                boolean isAnfrage = Boolean.TRUE.equals(request.getIsAnfrage());
                String recipient = request.getRecipient() != null ? request.getRecipient() : "";
                String pdfDateiname = request.getPdfDateiname();
                int gueltigkeitTage = request.getGueltigkeitTage() != null
                        ? request.getGueltigkeitTage()
                        : DokumentFreigabeService.DEFAULT_GUELTIGKEITS_TAGE;
                body += dokumentFreigabeService
                        .erstelleFreigabeBlockFuerDokument(request.getDokumentId(), isAnfrage, recipient, pdfDateiname, gueltigkeitTage)
                        .orElse("");
            }

            EmailTemplateResponse response = new EmailTemplateResponse();
            response.setSubject(content.subject());
            response.setBody(body);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    private EmailService.EmailContent renderFromDbTemplate(String dokumentTyp, EmailTemplateRequest req) {
        Map<String, String> ctx = new HashMap<>();
        // ANREDE = Anredetext; die Anrede-Art macht aus "{{ANREDE}} {{KUNDENNAME}}" die Briefanrede.
        Briefanrede.inKontext(ctx, Anrede.fromString(req.getAnrede()));
        ctx.put("KUNDENNAME", nullToEmpty(req.getKundenName(), ""));
        ctx.put("ANSPRECHPARTNER", nullToEmpty(req.getAnsprechpartner(), ""));
        ctx.put("BAUVORHABEN", nullToEmpty(req.getBauvorhaben(), ""));
        ctx.put("PROJEKTNUMMER", nullToEmpty(req.getProjektnummer(), ""));
        ctx.put("DOKUMENTNUMMER", nullToEmpty(req.getDokumentnummer(), ""));
        ctx.put("BENUTZER", nullToEmpty(req.getBenutzer(), ""));
        ctx.put("BETRAG", nullToEmpty(req.getBetrag(), ""));
        ctx.put("RECHNUNGSDATUM", formatDate(req.getRechnungsdatum()));
        ctx.put("FAELLIGKEITSDATUM", formatDate(req.getFaelligkeitsdatum()));
        ctx.putAll(skontoMailtexte.fuer(dokumentTyp, req.getDokumentId(), req.getDokumentnummer(),
                parseDate(req.getRechnungsdatum(), null)));
        ctx.put("REVIEW_LINK", buildReviewLink());

        return emailTextTemplateService.render(dokumentTyp, ctx);
    }

    private EmailService.EmailContent renderFallback(String dokumentTyp, EmailTemplateRequest request) {
        // Die festen Texte setzen Anrede + Name zusammen: Briefanrede fertig übergeben, Name leer.
        String anrede = Briefanrede.briefanrede(Anrede.fromString(request.getAnrede()),
                Briefanrede.angesprochener(request.getAnsprechpartner(), request.getKundenName()));
        String bauvorhaben = request.getBauvorhaben() != null ? request.getBauvorhaben() : "";
        String projektnummer = request.getProjektnummer() != null ? request.getProjektnummer() : "";
        String benutzer = request.getBenutzer() != null ? request.getBenutzer() : "";

        switch (dokumentTyp) {
            case "RECHNUNG", "TEILRECHNUNG", "SCHLUSSRECHNUNG", "ABSCHLAGSRECHNUNG" -> {
                String dokumentnummer = request.getDokumentnummer() != null ? request.getDokumentnummer() : "";
                LocalDate rechnungsdatum = parseDate(request.getRechnungsdatum(), LocalDate.now());
                LocalDate faelligkeitsdatum = parseDate(request.getFaelligkeitsdatum(), LocalDate.now().plusDays(14));
                String betrag = request.getBetrag() != null ? request.getBetrag() : "0,00 €";
                return EmailService.buildInvoiceEmailWithTypeHints(
                        dokumentTyp.toLowerCase(), anrede, "", bauvorhaben, projektnummer,
                        dokumentnummer, rechnungsdatum, faelligkeitsdatum, betrag, benutzer,
                        firmeninformationService.firmenangabenFuerEmail(), dokumentTyp);
            }
            case "MAHNUNG", "ZAHLUNGSERINNERUNG", "ERSTE_MAHNUNG", "ZWEITE_MAHNUNG" -> {
                String dokumentnummer = request.getDokumentnummer() != null ? request.getDokumentnummer() : "";
                LocalDate rechnungsdatum = parseDate(request.getRechnungsdatum(), LocalDate.now());
                LocalDate faelligkeitsdatum = parseDate(request.getFaelligkeitsdatum(), LocalDate.now().plusDays(14));
                String betrag = request.getBetrag() != null ? request.getBetrag() : "0,00 €";
                return EmailService.buildInvoiceEmailWithTypeHints(
                        "mahnung", anrede, "", bauvorhaben, projektnummer, dokumentnummer,
                        rechnungsdatum, faelligkeitsdatum, betrag, benutzer,
                        firmeninformationService.firmenangabenFuerEmail(), dokumentTyp);
            }
            case "ANGEBOT", "NACHTRAGSANGEBOT" -> {
                // Nachtragsangebot nutzt denselben Angebots-Fallback (Betreff + Text),
                // damit der erste Versand auch ohne hinterlegte E-Mail-Vorlage einen
                // sinnvollen Inhalt hat und nicht nur den Freigabe-Block.
                String anfragesnummer = request.getDokumentnummer() != null ? request.getDokumentnummer() : "";
                return EmailService.buildOfferEmail(anrede, "", bauvorhaben, anfragesnummer, benutzer);
            }
            case "AUFTRAGSBESTAETIGUNG" -> {
                String auftragsnummer = request.getDokumentnummer() != null ? request.getDokumentnummer() : projektnummer;
                String betrag = request.getBetrag() != null ? request.getBetrag() : null;
                return EmailService.buildOrderConfirmationEmail(
                        null, anrede, "", bauvorhaben, projektnummer, auftragsnummer, betrag, benutzer);
            }
            case "ZEICHNUNG" -> {
                return EmailService.buildDrawingEmail(anrede, benutzer, bauvorhaben);
            }
            default -> {
                return new EmailService.EmailContent("", "");
            }
        }
    }

    private String buildReviewLink() {
        FirmeninformationDto firma = firmeninformationService.getFirmeninformation();
        String url = firma == null ? null : firma.getGoogleBewertungsLink();
        if (url == null || url.isBlank()) {
            return "";
        }
        // Nur http(s); Zeichen, die das Attribut sprengen könnten, sind danach kodiert.
        String safeUrl = org.example.kalkulationsprogramm.util.EmailButtonHtml.alsSichereAdresse(url);
        if (safeUrl.isEmpty()) {
            return "";
        }
        return "<a href=\"" + safeUrl.replace("&", "&amp;") + "\" target=\"_blank\" rel=\"noopener noreferrer\">"
                + REVIEW_LINK_LABEL + "</a>";
    }

    private static String formatDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return "";
        }
        try {
            return LocalDate.parse(dateStr, DATE_FORMAT).format(DISPLAY_DATE_FORMAT);
        } catch (Exception e) {
            return dateStr;
        }
    }

    private static String nullToEmpty(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback == null ? "" : fallback;
        }
        return value;
    }

    private LocalDate parseDate(String dateStr, LocalDate defaultValue) {
        if (dateStr == null || dateStr.isBlank()) {
            return defaultValue;
        }
        try {
            return LocalDate.parse(dateStr, DATE_FORMAT);
        } catch (Exception e) {
            return defaultValue;
        }
    }

    @Data
    public static class EmailTemplateRequest {
        private String dokumentTyp;
        /**
         * Anrede-Art des Kunden als Rohwert ({@code HERR}, {@code FRAU}, {@code FAMILIE}, {@code FIRMA},
         * {@code DAMEN_HERREN}); leer oder unbekannt = „Sehr geehrte Damen und Herren“. Kein fertiger Text.
         */
        private String anrede;
        private String kundenName;
        private String ansprechpartner;
        private String bauvorhaben;
        private String projektnummer;
        private String dokumentnummer;
        private String rechnungsdatum;
        private String faelligkeitsdatum;
        private String betrag;
        private String benutzer;
        /** Optionale Dokument-ID für Freigabe-Block (nur bei Angebot/AB) */
        private Long dokumentId;
        /** true = Anfrage-Kontext, false = Projekt-Kontext */
        private Boolean isAnfrage;
        /** Empfänger-E-Mail für die Freigabe-Zuordnung */
        private String recipient;
        /** Dateiname der gespeicherten PDF (UUID.pdf) für die Freigabe-Seite */
        private String pdfDateiname;
        /** Vom Anwender gewählte Gültigkeitsdauer des Freigabe-Links in Tagen (nur bei Angebot). */
        private Integer gueltigkeitTage;
        /**
         * {@code false} = der Anwender will das Angebot ohne Online-Annahme verschicken: kein
         * Freigabe-Link. {@code null}/{@code true} = wie bisher mit Link.
         */
        private Boolean mitFreigabe;
    }

    @Data
    public static class EmailTemplateResponse {
        private String subject;
        private String body;
    }
}
