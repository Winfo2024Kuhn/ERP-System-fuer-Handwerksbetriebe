package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Urteil der KI-Prüfung über eine unklare Mail (Issue #387).
 *
 * @param kategorie was die KI erkannt hat
 * @param sicher    ob sie sich sicher ist; unsicher bleibt die Mail mit „Vielleicht Spam“ im Posteingang
 */
public record SpamKiUrteil(KiKategorie kategorie, boolean sicher) {

    /** Die drei Antworten, die die KI geben darf. */
    public enum KiKategorie {
        SPAM,
        NEWSLETTER,
        ECHT
    }
}
