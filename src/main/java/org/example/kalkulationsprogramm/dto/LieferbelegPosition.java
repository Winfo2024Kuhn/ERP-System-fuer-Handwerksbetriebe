package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.PositionsArt;

/** Warenposition auf einem Lieferschein oder einer Rechnung mit den Angaben ihres Belegs, ohne Preise. */
public record LieferbelegPosition(LieferantDokumentTyp typ, String dokumentNummer, int positionNr,
        GespeichertePosition ware) {

    /** Für die Datenbankabfrage. */
    public LieferbelegPosition(LieferantDokumentTyp typ, String dokumentNummer, int positionNr, Long id, Long dokumentId,
            PositionsArt art, String artikelnummer, String bezeichnung, BigDecimal menge, String einheit,
            String werkstoff, String charge, String abmessung) {
        this(typ, dokumentNummer, positionNr, new GespeichertePosition(id, dokumentId, art, artikelnummer,
                bezeichnung, menge, einheit, werkstoff, charge, abmessung));
    }

    public Long id() {
        return ware.id();
    }

    public Long dokumentId() {
        return ware.geschaeftsdokumentId();
    }

    public boolean istRechnung() {
        return typ == LieferantDokumentTyp.RECHNUNG;
    }
}
