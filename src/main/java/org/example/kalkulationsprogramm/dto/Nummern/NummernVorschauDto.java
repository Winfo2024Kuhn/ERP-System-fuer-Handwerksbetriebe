package org.example.kalkulationsprogramm.dto.Nummern;

import java.util.List;

/** Vorschau auf einen Entwurf; bei {@code gueltig=false} erklärt {@code meldung} warum. */
public record NummernVorschauDto(boolean gueltig, String meldung, Long naechsteNummer, String zaehlerErklaerung,
        List<Beispiel> beispiele) {

    public record Beispiel(String bezeichnung, String nummer) {
    }

    public static NummernVorschauDto ungueltig(String meldung) {
        return new NummernVorschauDto(false, meldung, null, null, List.of());
    }
}
