package org.example.kalkulationsprogramm.domain;

/** Was im Verlauf einer Wareneingangskontrolle steht. */
public enum WareneingangVerlaufArt {
    /** Wird nie gespeichert, sondern beim Anzeigen aus der Kontrolle gebildet. */
    KONTROLLIERT,
    BERICHTIGT,
    GEKLAERT,
    /** Eine Reklamation wurde angelegt, geschlossen oder wieder geöffnet; der Text nennt ihre Nummer. */
    REKLAMATION,
    /** Ein Foto kam dazu. Die Fassung der Kontrolle bleibt dabei gleich. */
    FOTO,
    /** Zwei Exemplare desselben Lieferscheins wurden eins; die Kontrolle hängt jetzt am bleibenden. */
    UMGEZOGEN
}
