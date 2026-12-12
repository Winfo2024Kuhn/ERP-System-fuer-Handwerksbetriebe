package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.service.rechnung.GestellteRechnungen;

/**
 * Eine gestellte Rechnung, wie die Erfolgsanalyse sie braucht.
 *
 * @param datum   Rechnungsdatum
 * @param netto   Nettobetrag wie gespeichert (Gutschrift und Storno einer Rechnung negativ, fehlend = 0)
 * @param projekt Projekt der Rechnung (direkt oder über die Anfrage), sonst {@code null}
 * @param kunde   Kunde des Dokuments, sonst der des Projekts, sonst {@code null}
 */
public record UmsatzRechnung(LocalDate datum, double netto, Projekt projekt, Kunde kunde) {

    /** Liest Datum, Nettobetrag, Projekt und Kunde aus einer gestellten Rechnung. */
    public static UmsatzRechnung aus(AusgangsGeschaeftsDokument dokument) {
        Projekt projekt = GestellteRechnungen.projektVon(dokument);
        Kunde kunde = dokument.getKunde() != null ? dokument.getKunde()
                : projekt != null ? projekt.getKundenId() : null;
        double netto = dokument.getBetragNetto() == null ? 0d : dokument.getBetragNetto().doubleValue();
        return new UmsatzRechnung(dokument.getDatum(), netto, projekt, kunde);
    }

    /** Liegt das Rechnungsdatum in diesem Monat (1–12)? */
    public boolean imMonat(int monat) {
        return datum != null && datum.getMonthValue() == monat;
    }
}
