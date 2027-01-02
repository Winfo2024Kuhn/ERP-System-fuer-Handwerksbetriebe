package org.example.kalkulationsprogramm.service.skonto;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Dokumenttyp;

/** Was ein Dokument über Skonto sagen kann. Einzige Liste der Dokumentarten mit Skonto. */
public enum SkontoAnlass {

    /** Fordert Geld: Frist und Beträge stehen fest. */
    RECHNUNG,
    /** Angebot, Nachtragsangebot, Auftragsbestätigung: sagt Prozent und Tage zu, die Frist zählt ab der Rechnung. */
    ANGEBOT,
    /** Gutschrift, Storno, Mahnung: nie ein Skonto. */
    KEINER;

    public static SkontoAnlass fuer(AusgangsGeschaeftsDokumentTyp typ) {
        return switch (typ) {
            case RECHNUNG, TEILRECHNUNG, ABSCHLAGSRECHNUNG, SCHLUSSRECHNUNG -> RECHNUNG;
            case ANGEBOT, NACHTRAGSANGEBOT, AUFTRAGSBESTAETIGUNG -> ANGEBOT;
            case GUTSCHRIFT, STORNO, ZAHLUNGSERINNERUNG, ERSTE_MAHNUNG, ZWEITE_MAHNUNG -> KEINER;
        };
    }

    /** @param dokumentart Bezeichnung („Auftragsbestätigung“) oder Name ({@code AUFTRAGSBESTAETIGUNG}) */
    public static SkontoAnlass fuer(String dokumentart) {
        if (dokumentart == null) {
            return KEINER;
        }
        String gesucht = dokumentart.strip();
        for (Dokumenttyp typ : Dokumenttyp.values()) {
            if (typ.getLabel().equalsIgnoreCase(gesucht) || typ.name().equalsIgnoreCase(gesucht)) {
                return switch (typ) {
                    case RECHNUNG, TEILRECHNUNG, ABSCHLAGSRECHNUNG, SCHLUSSRECHNUNG -> RECHNUNG;
                    case ANGEBOT, NACHTRAGSANGEBOT, AUFTRAGSBESTAETIGUNG -> ANGEBOT;
                    default -> KEINER;
                };
            }
        }
        return KEINER;
    }
}
