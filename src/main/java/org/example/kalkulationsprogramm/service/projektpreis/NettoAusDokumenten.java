package org.example.kalkulationsprogramm.service.projektpreis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.service.dokumentbetrag.DokumentBetrag;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;

/**
 * Netto zum gespeicherten Bruttopreis eines Projekts oder einer Anfrage (rein, ohne Spring). Es zählt
 * die Netto-Summe genau der Dokumente, aus denen {@link Auftragspreis} den Bruttopreis bildet – auch
 * wenn sie verschiedene Steuersätze tragen.
 *
 * <p>Passt keine Auswahl genau zum gespeicherten Preis (z. B. mit nacherfassten Rechnungen), wird er
 * im Verhältnis Netto zu Brutto der Dokumente umgerechnet, ohne Dokument mit dem Satz der
 * Firmeneinstellung.
 */
public final class NettoAusDokumenten {

    /** Summen einer Auswahl von Dokumenten. */
    private record Summe(BigDecimal brutto, BigDecimal netto) {

        static final Summe LEER = new Summe(BigDecimal.ZERO, BigDecimal.ZERO);

        Summe plus(BigDecimal weiteresBrutto, BigDecimal weiteresNetto) {
            return new Summe(brutto.add(weiteresBrutto), netto.add(weiteresNetto));
        }

        boolean ergibt(BigDecimal preis) {
            return brutto.signum() > 0 && brutto.compareTo(preis) == 0;
        }
    }

    private NettoAusDokumenten() {
    }

    /**
     * @param brutto       gespeicherter Auftragspreis; {@code null} ergibt {@code null}
     * @param dokumente    alle Dokumente des Projekts, auch stornierte
     * @param firmensatz   Satz der Firmeneinstellung als Anteil
     */
    public static BigDecimal projekt(BigDecimal brutto, List<AusgangsGeschaeftsDokument> dokumente,
                                     BigDecimal firmensatz) {
        if (brutto == null) {
            return null;
        }
        List<AusgangsGeschaeftsDokument> aktive = aktive(dokumente);
        Summe vorgang = vorgang(aktive);
        Summe rechnungen = rechnungen(aktive);
        BigDecimal gewaehlt = Auftragspreis.waehle(vorgang.brutto, rechnungen.brutto,
                Auftragspreis.hatEndabrechnung(aktive));
        boolean vorgangGilt = vorgang.brutto.signum() > 0 && gewaehlt == vorgang.brutto;
        Summe zuerst = vorgangGilt ? vorgang : rechnungen;
        Summe sonst = vorgangGilt ? rechnungen : vorgang;
        // Von Hand beendete Projekte tragen die Rechnungssumme, auch ohne Schlussrechnung
        boolean andereAuswahl = !zuerst.ergibt(brutto) && sonst.ergibt(brutto) || zuerst.brutto.signum() <= 0;
        return umgerechnet(brutto, andereAuswahl ? sonst : zuerst, firmensatz);
    }

    /** Wie {@link #projekt}, für den Betrag einer Anfrage: Dort zählen nur Angebote und ABs. */
    public static BigDecimal anfrage(BigDecimal brutto, List<AusgangsGeschaeftsDokument> dokumente,
                                     BigDecimal firmensatz) {
        return brutto == null ? null : umgerechnet(brutto, vorgang(aktive(dokumente)), firmensatz);
    }

    private static List<AusgangsGeschaeftsDokument> aktive(List<AusgangsGeschaeftsDokument> dokumente) {
        return dokumente.stream().filter(d -> !d.isStorniert()).toList();
    }

    private static Summe vorgang(List<AusgangsGeschaeftsDokument> aktive) {
        Summe summe = Summe.LEER;
        for (AusgangsGeschaeftsDokument d : Auftragspreis.vorgangsDokumente(aktive)) {
            BigDecimal brutto = DokumentBetrag.brutto(d);
            if (brutto != null) {
                summe = summe.plus(brutto, netto(d, brutto));
            }
        }
        return summe;
    }

    private static Summe rechnungen(List<AusgangsGeschaeftsDokument> aktive) {
        Summe summe = Summe.LEER;
        for (AusgangsGeschaeftsDokument d : aktive) {
            if (Auftragspreis.istRechnung(d) && d.getBetragBrutto() != null) {
                summe = summe.plus(d.getBetragBrutto(), netto(d, d.getBetragBrutto()));
            }
        }
        return summe;
    }

    private static BigDecimal netto(AusgangsGeschaeftsDokument dokument, BigDecimal brutto) {
        return dokument.getBetragNetto() != null ? dokument.getBetragNetto()
                : SteuerRechnung.nettoAusBrutto(brutto, DokumentBetrag.mwstSatz(dokument));
    }

    private static BigDecimal umgerechnet(BigDecimal brutto, Summe summe, BigDecimal firmensatz) {
        if (summe.ergibt(brutto)) {
            return summe.netto;
        }
        return summe.brutto.signum() > 0 && summe.netto.signum() > 0
                ? brutto.multiply(summe.netto).divide(summe.brutto, 2, RoundingMode.HALF_UP)
                : SteuerRechnung.nettoAusBrutto(brutto, firmensatz);
    }
}
