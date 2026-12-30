package org.example.kalkulationsprogramm.dto.offeneposten;

/**
 * Warum eine Eingangsrechnung noch nicht bezahlt werden sollte (docs/WARENEINGANG_BUERO.md). Wird bei jeder Anzeige neu
 * gerechnet, nirgends gespeichert.
 *
 * @param text       fertiger Satz für die Zeile
 * @param lieferungId der Lieferschein, an dem es hängt
 */
public record ZurueckgestelltDto(Grund grund, String text, Long lieferungId) {

    public enum Grund {
        REKLAMATION_OFFEN,
        /** Berechnet ist mehr, als angekommen ist. */
        WARE_FEHLT
    }
}
