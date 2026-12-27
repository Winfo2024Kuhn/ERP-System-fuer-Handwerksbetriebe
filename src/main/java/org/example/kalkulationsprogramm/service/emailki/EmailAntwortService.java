package org.example.kalkulationsprogramm.service.emailki;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenRequest;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenResponse;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenResponse.Vorschlag;
import org.example.kalkulationsprogramm.dto.Email.EmailKiBezug;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.BezugsdatenLader;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.Pseudonyme;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiNichtVerfuegbar;
import org.example.kalkulationsprogramm.service.ki.KiTeil;
import org.example.kalkulationsprogramm.util.EmailAiPostProcessor;
import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * „Antwort schreiben“: schlägt zwei bis drei fertige Antworten auf eine E-Mail vor, auf Wunsch mit Stichworten. Speichert
 * und verschickt nichts und läuft ohne offene Transaktion.
 *
 * <p>Die KI bekommt die fremde Mail mit Beispielwerten statt der erkannten Namen und Daten ({@link Pseudonyme}). Jeder
 * Vorschlag wird geprüft ({@link EmailKiPruefung}): Fehlt ein Stichwort oder ist etwas erfunden, fällt er weg. Bleiben
 * weniger als zwei, fragt der Dienst genau einmal nach. Mail-Inhalte werden nie geloggt.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailAntwortService {

    static final int MAX_VORSCHLAEGE = 3;
    private static final int GENUG_VORSCHLAEGE = 2;
    private static final int MAX_STICHWORTE = 5_000;
    private static final int MAX_BETREFF = 500;
    private static final int MAX_TITEL = 40;
    private static final Duration ZEITLIMIT_GESAMT = Duration.ofSeconds(90);
    private static final Duration ZEITLIMIT_ERSTER_VERSUCH = Duration.ofSeconds(60);
    private static final Duration MINDESTENS = Duration.ofSeconds(10);
    private static final double TEMPERATUR = 0.5;

    private final ObjectMapper objectMapper;
    private final KiDienst kiDienst;
    private final EmailKiVorbereitung vorbereitung;
    private final BezugsdatenLader bezugsdaten;

    @Value("${ai.email.enabled:true}")
    private boolean enabled;

    /** Alles für die Prüfung der Vorschläge einer Anfrage. */
    private record Auftrag(String prompt, EmailKiPruefung pruefung, Pseudonyme pseudonyme, String quelle) {
    }

    private record Versuch(List<Vorschlag> brauchbare, List<String> fehlende, List<String> hinweise) {
    }

    /**
     * @throws ResponseStatusException 400 ohne Mail, bei zu langen Stichworten oder ungültigem Bezug; 503, wenn die Funktion
     *                                 ausgeschaltet ist
     * @throws IOException             wenn die KI nicht oder leer antwortet
     */
    public EmailKiAntwortenResponse schlageVor(EmailKiAntwortenRequest anfrage) throws IOException {
        String verlauf = EmailKiPrompt.vorkuerzen(anfrage.verlauf());
        String stichworte = anfrage.stichworte() == null ? "" : anfrage.stichworte().strip();
        if (verlauf.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Es gibt keine E-Mail, auf die geantwortet wird.");
        }
        if (stichworte.length() > MAX_STICHWORTE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Die Stichworte sind zu lang. Bitte kürzen.");
        }
        EmailKiBezug bezug = EmailKiBezug.geprueft(anfrage.bezug());
        if (!enabled) {
            throw EmailKiAbgeschaltet.fehler();
        }
        String betreff = anfrage.betreff() == null ? "" : anfrage.betreff().strip();
        try {
            return new EmailKiAntwortenResponse(mitKi(auftrag(verlauf, stichworte, betreff.length() <= MAX_BETREFF ? betreff
                    : betreff.substring(0, MAX_BETREFF), bezug)));
        } catch (KiNichtVerfuegbar e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        } catch (RuntimeException e) {
            // Nur die Fehlerart: Die Ursache kann Teile der Mail zitieren.
            log.error("Fehler beim KI-Aufruf: {}", e.getClass().getSimpleName());
            throw new IOException("KI-Verarbeitung fehlgeschlagen", e);
        }
    }

    private Auftrag auftrag(String verlauf, String stichworte, String betreff, EmailKiBezug bezug) {
        VorbereiteterEntwurf vorbereitet = vorbereitung.vorbereiten(stichworte);
        Pseudonyme pseudonyme = Pseudonyme.fuer(bezugsdaten.lade(bezug), List.of(vorbereitet.klartext(), verlauf, betreff),
                List.copyOf(vorbereitet.erlaubteLinks()));
        VorbereiteterEntwurf maskiert = vorbereitet.maskiert(pseudonyme);
        String verlaufFuerKi = EmailKiPrompt.kuerzeKontext(pseudonyme.maskiere(verlauf));
        String betreffFuerKi = pseudonyme.maskiere(betreff);
        String quelle = verlaufFuerKi + "\n" + betreffFuerKi;
        EmailKiPruefung pruefung = EmailKiPruefung.fuerStichworte(maskiert, pseudonyme, quelle);
        return new Auftrag(pseudonyme.schlusspruefung(
                EmailAntwortPrompt.userPrompt(verlaufFuerKi, betreffFuerKi, maskiert.htmlFuerKi(), pruefung.punkte())),
                pruefung, pseudonyme, quelle + "\n" + maskiert.klartext());
    }

    private List<Vorschlag> mitKi(Auftrag auftrag) throws IOException {
        Instant ende = Instant.now().plus(ZEITLIMIT_GESAMT);
        Versuch erster = pruefe(auftrag, rufKi(auftrag.prompt(), ZEITLIMIT_ERSTER_VERSUCH), List.of());
        if (erster.brauchbare().size() >= GENUG_VORSCHLAEGE) {
            return erster.brauchbare();
        }
        List<String> hinweise = new ArrayList<>(erster.hinweise());
        hinweise.add("Schreib drei verschiedene Antworten.");
        Duration rest = Duration.between(Instant.now(), ende);
        try {
            String antwort = rufKi(auftrag.prompt() + auftrag.pseudonyme().schlusspruefung(EmailKiPrompt.nachfrage(erster.fehlende(), hinweise)),
                    rest.compareTo(MINDESTENS) < 0 ? MINDESTENS : rest);
            return pruefe(auftrag, antwort, erster.brauchbare()).brauchbare();
        } catch (IOException | RuntimeException e) {
            if (erster.brauchbare().isEmpty()) {
                throw e;
            }
            log.warn("Nachfrage bei der KI fehlgeschlagen: {}", e.getClass().getSimpleName());
            return erster.brauchbare();
        }
    }

    private Versuch pruefe(Auftrag auftrag, String antwort, List<Vorschlag> schonDa) {
        List<Vorschlag> brauchbare = new ArrayList<>(schonDa);
        Set<String> fehlende = new LinkedHashSet<>();
        Set<String> hinweise = new LinkedHashSet<>();
        for (JsonNode eintrag : eintraege(antwort)) {
            KiMailAntwort roh = KiMailAntwort.aus(eintrag);
            EmailKiPruefung.Ergebnis ergebnis = auftrag.pruefung()
                    .pruefe(new KiMailAntwort(Luecken.vereinheitlicht(roh.email(), auftrag.quelle()), roh.zitate()));
            fehlende.addAll(ergebnis.fehlende());
            hinweise.addAll(ergebnis.hinweise());
            boolean neu = brauchbare.stream().noneMatch(v -> v.body().equals(ergebnis.html()));
            if (ergebnis.brauchbar() && neu && brauchbare.size() < MAX_VORSCHLAEGE) {
                brauchbare.add(new Vorschlag(titel(eintrag, auftrag.pseudonyme(), brauchbare.size() + 1), ergebnis.html()));
            }
        }
        return new Versuch(brauchbare, List.copyOf(fehlende), List.copyOf(hinweise));
    }

    private static String titel(JsonNode eintrag, Pseudonyme pseudonyme, int nr) {
        String titel = Jsoup.parseBodyFragment(eintrag.path("titel").asString("")).text().strip();
        if (titel.isEmpty() || pseudonyme.hatFremdeBeispielwerte(titel)) {
            return "Vorschlag " + nr;
        }
        String echt = pseudonyme.echt(titel);
        return echt.codePointCount(0, echt.length()) <= MAX_TITEL ? echt : echt.substring(0, echt.offsetByCodePoints(0, MAX_TITEL));
    }

    private JsonNode eintraege(String antwort) {
        try {
            return objectMapper.readTree(EmailAiPostProcessor.stripCodeFences(antwort.strip())).path("vorschlaege");
        } catch (JacksonException e) {
            log.warn("KI-Antwort ist kein lesbares JSON: {}", e.getClass().getSimpleName());
            return objectMapper.createArrayNode();
        }
    }

    private String rufKi(String prompt, Duration zeitlimit) throws IOException {
        String antwort = kiDienst.sende(KiFunktion.EMAIL_ANTWORT, KiAnfrage.mitAnweisung(EmailAntwortPrompt.systemPrompt())
                .nutzer(KiTeil.text(prompt)).temperatur(TEMPERATUR).json().zeitlimit(zeitlimit).bauen()).text();
        if (antwort == null || antwort.isBlank()) {
            throw new IOException("Keine Antwort von KI erhalten");
        }
        return antwort;
    }
}
