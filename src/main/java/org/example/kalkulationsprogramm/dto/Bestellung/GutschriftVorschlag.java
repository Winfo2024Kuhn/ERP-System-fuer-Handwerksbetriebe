package org.example.kalkulationsprogramm.dto.Bestellung;

import java.util.List;

/**
 * Zu welcher Rechnung eine offene Gutschrift gehört und wohin ihr Betrag geht.
 *
 * @param optionen passende Rechnungen, beste zuerst; leer = keine gefunden
 */
public record GutschriftVorschlag(Long gutschriftId, String gutschriftNummer, List<GutschriftOption> optionen) {

    /** Wie der Betrag auf die Ziele der Rechnung kommt. */
    public enum Art {
        /** Jeder Artikel der Gutschrift gehört zu einer Rechnungsposition mit eigenem Ziel. */
        POSITION,
        /** Der ganze Betrag geht ans einzige Ziel der Rechnung oder im Verhältnis ihrer Anteile. */
        GESAMT,
        /** Das Programm kann es nicht sicher sagen; {@code hinweis} nennt den Grund. */
        UNKLAR
    }

    /**
     * @param verbunden  die Gutschrift hängt schon an dieser Rechnung
     * @param aufteilung leer = kein Vorschlag möglich, dann steht der Grund in {@code hinweis}
     * @param stand      Prüfwert der gezeigten Aufteilung, kommt beim Bestätigen zurück
     */
    public record GutschriftOption(DokumentRef rechnung, boolean verbunden, boolean sicher, List<String> gruende,
            Art art, List<AufteilungsZiel> aufteilung, String hinweis, String stand) {
    }
}
