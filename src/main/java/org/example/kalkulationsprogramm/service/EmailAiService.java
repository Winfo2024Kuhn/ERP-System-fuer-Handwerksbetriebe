package org.example.kalkulationsprogramm.service;

import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.dto.Email.EmailBeautifyResponse;
import org.example.kalkulationsprogramm.dto.Email.EmailKiBezug;
import org.example.kalkulationsprogramm.dto.Email.EmailSchreibstil;
import org.example.kalkulationsprogramm.service.emailki.EmailKiAbgeschaltet;
import org.example.kalkulationsprogramm.service.emailki.EmailKiNachbereitung;
import org.example.kalkulationsprogramm.service.emailki.EmailKiPrompt;
import org.example.kalkulationsprogramm.service.emailki.EmailKiPruefung;
import org.example.kalkulationsprogramm.service.emailki.EmailKiVorbereitung;
import org.example.kalkulationsprogramm.service.emailki.KiMailAntwort;
import org.example.kalkulationsprogramm.service.emailki.VorbereiteterEntwurf;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.BezugsdatenLader;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.Pseudonyme;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiNichtVerfuegbar;
import org.example.kalkulationsprogramm.service.ki.KiTeil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Formuliert den eigenen Text einer E-Mail per KI neu („Text verbessern“ im E-Mail-Formular). Der Ton darf sich ändern, der
 * Inhalt nie.
 *
 * <p>Ablauf: {@link EmailKiVorbereitung} ersetzt Tabellen, Bilder und gesperrte Stammtext-Blöcke durch Platzhalter und
 * bereinigt das HTML; {@link Pseudonyme} tauscht bekannte Namen und Daten gegen Beispielwerte; {@link EmailKiPrompt} baut die
 * Prompts (mit den Schreibregeln nach humanizer-de); {@link EmailKiPruefung} prüft, ob jeder Punkt noch da ist, und setzt
 * die echten Werte wieder ein. Während des KI-Aufrufs ist keine Transaktion offen. Mail-Inhalte werden nie geloggt, nur die
 * Fehlerart.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailAiService {

    /** Längster Text für die KI (bereinigtes HTML ohne Tabellen und Bilder, die nur als Platzhalter zählen). */
    public static final int MAX_TEXT_ZEICHEN = 50_000;

    /** Harte Obergrenze für das rohe HTML samt Tabellen und Bildern. */
    public static final int MAX_HTML_ZEICHEN = 500_000;

    /** Beide Versuche zusammen; der erste endet früher, damit Zeit für die Nachfrage bleibt. */
    private static final Duration ZEITLIMIT_GESAMT = Duration.ofSeconds(90);
    private static final Duration ZEITLIMIT_ERSTER_VERSUCH = Duration.ofSeconds(60);
    private static final Duration MINDESTENS = Duration.ofSeconds(10);
    private static final int MAX_FEHLENDE = 5;
    private static final int MAX_FEHLENDE_ZEICHEN = 200;

    private final ObjectMapper objectMapper;
    private final KiDienst kiDienst;
    private final EmailKiVorbereitung vorbereitung;
    private final BezugsdatenLader bezugsdaten;

    @Value("${ai.email.temperature:0.2}")
    private double temperature;

    @Value("${ai.email.enabled:true}")
    private boolean enabled;

    /**
     * Überarbeitet den eigenen Text einer E-Mail im gewählten Stil. Fehlt danach etwas, fragt der Dienst genau einmal nach;
     * fehlt es dann noch, kommt kein Text zurück, sondern die Liste der fehlenden Punkte.
     *
     * @param entwurf      eigener Text als HTML (oder Klartext), ohne Signatur und Zitat; gesperrte Blöcke stehen darin als
     *                     {@code <div data-fest="N"></div>}
     * @param replyContext zitierte Vorgänger-Mail oder Projekt-Hinweis als Klartext; bei
     *                     {@link EmailSchreibstil#VERLAUF} Pflicht
     * @param stil         {@code null} = {@link EmailSchreibstil#RECHTSCHREIBUNG}
     * @param bezug        nur zum Austauschen bekannter Namen und Daten; darf fehlen
     * @throws ResponseStatusException 400 bei zu langem Text ({@link #MAX_TEXT_ZEICHEN} für die KI,
     *                                 {@link #MAX_HTML_ZEICHEN} roh), {@code VERLAUF} ohne Verlauf oder ungültigem Bezug;
     *                                 503, solange „E-Mail-Texte verbessern“ nicht eingeschaltet oder kein KI-Anbieter eingerichtet ist
     * @throws IOException             wenn die KI nicht oder leer antwortet
     */
    public EmailBeautifyResponse beautify(String entwurf, String replyContext, EmailSchreibstil stil, EmailKiBezug bezug) throws IOException {
        EmailSchreibstil gewaehlt = stil == null ? EmailSchreibstil.RECHTSCHREIBUNG : stil;
        EmailKiBezug geprueft = EmailKiBezug.geprueft(bezug);
        if (entwurf != null && entwurf.length() > MAX_HTML_ZEICHEN) {
            throw zuLang();
        }
        String kontext = EmailKiPrompt.vorkuerzen(replyContext);
        if (gewaehlt == EmailSchreibstil.VERLAUF && kontext.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Kein Mail-Verlauf vorhanden. Bitte einen anderen Stil wählen.");
        }
        if (entwurf == null || entwurf.isBlank()) {
            return EmailBeautifyResponse.fertig("");
        }

        VorbereiteterEntwurf vorbereitet = vorbereitung.vorbereiten(entwurf.replace("\r\n", "\n").replace("\r", "\n").trim());
        if (vorbereitet.htmlFuerKi().length() > MAX_TEXT_ZEICHEN) {
            throw zuLang();
        }
        if (!vorbereitet.hatText()) {
            return EmailBeautifyResponse.fertig(vorbereitet.festeElemente().isEmpty() ? "" : EmailKiNachbereitung.nurFesteElemente(vorbereitet));
        }
        if (!enabled) {
            throw EmailKiAbgeschaltet.fehler();
        }
        try {
            return mitKi(vorbereitet, kontext, gewaehlt, geprueft);
        } catch (KiNichtVerfuegbar e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        } catch (Exception e) {
            // Nur die Fehlerart: Parse-Fehler zitieren die Antwort (E-Mail-Inhalte).
            log.error("Fehler beim KI-Aufruf: {}", e.getClass().getSimpleName());
            throw new IOException("KI-Verarbeitung fehlgeschlagen", e);
        }
    }

    private EmailBeautifyResponse mitKi(VorbereiteterEntwurf vorbereitet, String kontext, EmailSchreibstil stil, EmailKiBezug bezug)
            throws IOException {
        Pseudonyme pseudonyme = Pseudonyme.fuer(bezugsdaten.lade(bezug), List.of(vorbereitet.klartext(), kontext),
                List.copyOf(vorbereitet.erlaubteLinks()));
        VorbereiteterEntwurf maskiert = vorbereitet.maskiert(pseudonyme);
        String kontextFuerKi = EmailKiPrompt.kuerzeKontext(pseudonyme.maskiere(kontext));
        EmailKiPruefung pruefung = EmailKiPruefung.fuerEntwurf(maskiert, pseudonyme, kontextFuerKi);
        String system = EmailKiPrompt.systemPrompt(stil);
        String prompt = pseudonyme.schlusspruefung(EmailKiPrompt.userPrompt(maskiert.htmlFuerKi(), pruefung.punkte(), kontextFuerKi, stil));

        Instant ende = Instant.now().plus(ZEITLIMIT_GESAMT);
        EmailKiPruefung.Ergebnis erstes = pruefung.pruefe(rufKi(system, prompt, ZEITLIMIT_ERSTER_VERSUCH));
        if (erstes.html().isEmpty() || erstes.brauchbar()) {
            return EmailBeautifyResponse.fertig(erstes.html());
        }
        Duration rest = Duration.between(Instant.now(), ende);
        EmailKiPruefung.Ergebnis zweites = pruefung.pruefe(rufKi(system, prompt + pseudonyme.schlusspruefung(EmailKiPrompt.nachfrage(erstes.fehlende(), erstes.hinweise())),
                rest.compareTo(MINDESTENS) < 0 ? MINDESTENS : rest));
        if (zweites.brauchbar()) {
            return EmailBeautifyResponse.fertig(zweites.html());
        }
        List<String> fehlende = zweites.html().isEmpty() ? erstes.fehlende() : zweites.fehlende();
        return new EmailBeautifyResponse("", fehlende.stream().limit(MAX_FEHLENDE).map(punkt -> gekuerzt(pseudonyme.echt(punkt))).toList());
    }

    private static String gekuerzt(String punkt) {
        return punkt.length() <= MAX_FEHLENDE_ZEICHEN ? punkt : punkt.substring(0, MAX_FEHLENDE_ZEICHEN - 1).stripTrailing() + "…";
    }

    private static ResponseStatusException zuLang() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Der Text ist zu lang für die KI-Formulierung. Bitte kürzen.");
    }

    /** Schickt die Anfrage an den KI-Anbieter, der für {@link KiFunktion#EMAIL_TEXT} eingestellt ist. */
    private KiMailAntwort rufKi(String systemPrompt, String userMessage, Duration zeitlimit) throws IOException {
        KiAnfrage anfrage = KiAnfrage.mitAnweisung(systemPrompt)
                .nutzer(KiTeil.text(userMessage))
                .temperatur(temperature)
                .json()
                .zeitlimit(zeitlimit)
                .bauen();
        String antwort = kiDienst.sende(KiFunktion.EMAIL_TEXT, anfrage).text();
        if (antwort == null || antwort.isBlank()) {
            throw new IOException("Keine Antwort von KI erhalten");
        }
        return KiMailAntwort.lies(antwort, objectMapper);
    }
}
