package org.example.kalkulationsprogramm.service;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageAntwortFrist;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageFristEinstellung;
import lombok.extern.slf4j.Slf4j;
import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.springframework.stereotype.Service;

/**
 * Versendet die automatische Bestätigungsmail an Leads, die über den
 * öffentlichen Webseiten-Funnel eine Anfrage abschicken. Trigger:
 * {@link AnfrageFunnelService#verarbeiteFunnelAnfrage}.
 *
 * <p>Architektur-Vorbild: {@link AutoAuftragsbestaetigungVersandService} —
 * gleicher Aufbau. Signatur, Versand und Ablage im Verlauf der Anfrage
 * übernimmt {@link AnfrageMailVersand}.</p>
 *
 * <p><b>Fehlerverhalten:</b> Alle Exceptions werden geschluckt und geloggt. Die
 * Bestätigungsmail ist Komfort, kein harter Bestandteil der Funnel-Verarbeitung
 * — ein SMTP-Ausfall darf nicht dazu führen, dass der Lead-Datensatz im ERP
 * verloren geht. Der Aufruf erfolgt asynchron nach dem Commit der
 * Funnel-Transaktion (afterCommit + TaskExecutor), damit weder SMTP-Latenz
 * noch DB-Lock-Kontention die Antwort an die Webseite blockieren.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AnfrageBestaetigungVersandService {

    /**
     * Dokumenttyp-Key der DB-Vorlage. Bewusst eigener Wert (kein Dokumenttyp-
     * Enum-Member), weil eine Lead-Bestätigung kein Geschäftsdokument ist —
     * sie wird im UI nur über die Kategorie WEBSITE gruppiert.
     */
    public static final String VORLAGE_DOKUMENT_TYP = "WEBSITE_ANFRAGE_BESTAETIGUNG";

    private static final DateTimeFormatter DATUM_DE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final EmailTextTemplateService emailTextTemplateService;
    private final AnfrageAntwortFrist antwortFrist;
    private final AnfrageMailVersand mailVersand;

    /**
     * Versendet eine Bestätigungsmail an den ersten in der Anfrage hinterlegten
     * Kunden-E-Mail-Empfänger. Liefert {@code true} bei erfolgreichem Versand,
     * {@code false} bei jedem Problem (kein Empfänger, keine aktive Vorlage,
     * SMTP-Fehler …). Wirft nie.
     *
     * @param anfrage  persistierte Funnel-Anfrage
     * @param vorname  Vorname aus dem Funnel-Payload (für ANREDE/KUNDENNAME)
     * @param nachname Nachname aus dem Funnel-Payload
     * @param nachricht freier Beschreibungstext des Leads (maskiert EmailTextTemplateService beim Einsetzen)
     */
    public boolean versendeBestaetigung(Anfrage anfrage, String vorname, String nachname, String nachricht) {
        if (anfrage == null) {
            return false;
        }
        String empfaenger = ersterEmpfaenger(anfrage);
        if (empfaenger == null) {
            log.info("Anfrage-Bestaetigung uebersprungen: keine Empfaenger-Mail in Anfrage id={}", anfrage.getId());
            return false;
        }

        try {
            Map<String, String> ctx = baueKontext(anfrage, vorname, nachname, nachricht);
            EmailService.EmailContent content = emailTextTemplateService.render(VORLAGE_DOKUMENT_TYP, ctx);
            if (content == null || content.subject() == null || content.subject().isBlank()) {
                log.warn("Anfrage-Bestaetigung uebersprungen: keine aktive Vorlage '{}'", VORLAGE_DOKUMENT_TYP);
                return false;
            }

            return mailVersand.versende(anfrage, new AnfrageMailVersand.Mail(empfaenger, content.subject(),
                    content.htmlBody()).alsAutomatischeBestaetigung());
        } catch (Exception e) {
            // Bewusst Exception-fangen: die Funnel-Persistenz darf nicht
            // scheitern, nur weil die Vorlage kurz aerger macht.
            log.error("Anfrage-Bestaetigung fuer Anfrage {} fehlgeschlagen: {}",
                    anfrage.getId(), e.getMessage(), e);
            return false;
        }
    }

    private static String ersterEmpfaenger(Anfrage anfrage) {
        if (anfrage.getKundenEmails() == null) return null;
        return anfrage.getKundenEmails().stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .findFirst()
                .orElse(null);
    }

    private Map<String, String> baueKontext(Anfrage anfrage, String vorname, String nachname, String nachricht) {
        Map<String, String> ctx = new HashMap<>();
        String voll = (safe(vorname) + " " + safe(nachname)).trim();
        // Bei Leads kennen wir keine formale Anrede (Herr/Frau) — wir bleiben
        // mit "Hallo {Vorname Nachname}" bewusst informell, das passt zur
        // Handwerker-Tonalitaet und vermeidet falsch geratene Anreden.
        // Klartext – EmailTextTemplateService maskiert die Werte beim Einsetzen in den HTML-Body.
        ctx.put("ANREDE", voll.isEmpty() ? "Hallo" : "Hallo " + voll);
        ctx.put("KUNDENNAME", voll);
        ctx.put("VORNAME", safe(vorname));
        ctx.put("NACHNAME", safe(nachname));
        ctx.put("BAUVORHABEN", safe(anfrage.getBauvorhaben()));
        ctx.put("NACHRICHT", safe(nachricht));
        ctx.put("ANFRAGE_DATUM", anfrage.getAnlegedatum() != null
                ? anfrage.getAnlegedatum().format(DATUM_DE)
                : "");
        ctx.put("ANFRAGENUMMER", anfrage.getAnfragenummer() != null ? anfrage.getAnfragenummer()
                : anfrage.getId() != null ? anfrage.getId().toString() : "");
        setzeAntwortfrist(ctx, anfrage);
        return ctx;
    }

    /** {@code {{ANTWORTFRIST}}} („3–4 Werktage“) und {@code {{ANTWORTFRIST_DATUM}}} (letzter Tag der Frist). */
    private void setzeAntwortfrist(Map<String, String> ctx, Anfrage anfrage) {
        AnfrageFristEinstellung frist = antwortFrist.einstellung();
        ctx.put("ANTWORTFRIST", frist.text());
        try {
            ctx.put("ANTWORTFRIST_DATUM",
                    antwortFrist.datumFuer(AnfrageAntwortFrist.eingang(anfrage), frist.bisWerktage()).format(DATUM_DE));
        } catch (RuntimeException e) {
            // Ohne Datum geht die Bestätigung trotzdem raus – lieber eine Lücke im Text als keine Mail.
            log.warn("Antwortfrist-Datum für Anfrage {} nicht berechenbar ({})", anfrage.getId(),
                    e.getClass().getSimpleName());
            ctx.put("ANTWORTFRIST_DATUM", "");
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
