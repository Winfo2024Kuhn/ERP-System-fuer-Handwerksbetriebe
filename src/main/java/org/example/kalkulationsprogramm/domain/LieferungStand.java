package org.example.kalkulationsprogramm.domain;

/**
 * Wie steht es um eine Lieferung? Welcher Wert gilt, entscheidet allein die Abfrage
 * {@code LieferungStandRepository#RANG}; ihre Zahlen sind die Stellen hier. Neue Werte deshalb nur zusammen ändern.
 */
public enum LieferungStand {
    REKLAMATION_OFFEN,
    /** Nur, wenn der Betrieb die erweiterte Kontrolle nutzt; sonst hat die Lieferung keinen Stand. */
    NICHT_KONTROLLIERT,
    /** Es gab einen Mangel, die Reklamation ist abgeschlossen, storniert oder gelöscht. */
    GEKLAERT,
    TEILLIEFERUNG,
    IN_ORDNUNG;

    /** @return {@code null}, wenn niemand kontrolliert hat und der Betrieb das auch nicht will */
    public static LieferungStand von(int rang, boolean erweitert) {
        LieferungStand stand = values()[rang];
        return stand == NICHT_KONTROLLIERT && !erweitert ? null : stand;
    }
}
