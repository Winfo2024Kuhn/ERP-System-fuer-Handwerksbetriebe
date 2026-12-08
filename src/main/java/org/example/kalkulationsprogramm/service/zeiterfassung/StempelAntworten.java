package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Zeitbuchung;

/**
 * Antworten der Stempel-Endpunkte {@code /start}, {@code /stop} und {@code /pause} an die Handy-App. Die Felder
 * und Status-Texte („gestartet“, „gestoppt“, „nachgetragen“, „already_exists“, „already_stopped“) liest die
 * Offline-Warteschlange der App – nicht umbenennen.
 */
final class StempelAntworten {

    private StempelAntworten() {
    }

    static Map<String, Object> pauseGestartet(Zeitbuchung b) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", b.getId());
        result.put("startZeit", b.getStartZeit().toString());
        result.put("typ", "PAUSE");
        result.put("status", "gestartet");
        return result;
    }

    /** Antwort auf einen Feierabend; {@code status} ist „gestoppt“ oder „nachgetragen“. */
    static Map<String, Object> beendet(Zeitbuchung b, BigDecimal stunden, String status) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", b.getId());
        // Projekt kann bei PAUSE-Buchungen null sein
        result.put("projektName", b.getProjekt() != null ? b.getProjekt().getBauvorhaben() : null);
        result.put("arbeitsgangName", b.getArbeitsgang() != null ? b.getArbeitsgang().getBeschreibung() : null);
        result.put("startZeit", b.getStartZeit().toString());
        result.put("endeZeit", b.getEndeZeit().toString());
        result.put("stunden", stunden);
        result.put("typ", b.getTyp() != null ? b.getTyp().name() : "ARBEIT");
        result.put("status", status);
        return result;
    }

    /** Start mit schon bekanntem Idempotenz-Schlüssel: die bestehende Buchung. */
    static Map<String, Object> startWiederholt(Zeitbuchung b, Long produktkategorieId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", b.getId());
        result.put("projektId", b.getProjekt() != null ? b.getProjekt().getId() : null);
        result.put("projektName", b.getProjekt() != null ? b.getProjekt().getBauvorhaben() : null);
        result.put("arbeitsgangId", b.getArbeitsgang() != null ? b.getArbeitsgang().getId() : null);
        result.put("arbeitsgangName", b.getArbeitsgang() != null ? b.getArbeitsgang().getBeschreibung() : null);
        result.put("produktkategorieId", produktkategorieId);
        result.put("startZeit", b.getStartZeit() != null ? b.getStartZeit().toString() : null);
        result.put("status", "already_exists");
        result.put("idempotent", true);
        return result;
    }

    /** Pause mit schon bekanntem Idempotenz-Schlüssel. */
    static Map<String, Object> pauseWiederholt(Zeitbuchung b) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", b.getId());
        result.put("startZeit", b.getStartZeit().toString());
        result.put("typ", b.getTyp() != null ? b.getTyp().name() : "PAUSE");
        result.put("status", "already_exists");
        result.put("idempotent", true);
        return result;
    }

    /** Feierabend mit schon bekanntem Stop-Schlüssel. */
    static Map<String, Object> stopWiederholt(Zeitbuchung b) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", b.getId());
        result.put("projektName", b.getProjekt() != null ? b.getProjekt().getBauvorhaben() : null);
        result.put("arbeitsgangName", b.getArbeitsgang() != null ? b.getArbeitsgang().getBeschreibung() : null);
        result.put("startZeit", b.getStartZeit() != null ? b.getStartZeit().toString() : null);
        result.put("endeZeit", b.getEndeZeit() != null ? b.getEndeZeit().toString() : null);
        result.put("stunden", b.getAnzahlInStunden());
        result.put("typ", b.getTyp() != null ? b.getTyp().name() : "ARBEIT");
        result.put("status", "already_stopped");
        result.put("idempotent", true);
        return result;
    }
}
