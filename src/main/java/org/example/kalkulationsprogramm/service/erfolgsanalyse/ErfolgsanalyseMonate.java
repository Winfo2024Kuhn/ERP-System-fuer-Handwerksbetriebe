package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Projekt.MonatsumsatzDto;
import org.example.kalkulationsprogramm.dto.Projekt.UmsatzStatistikDto;
import org.example.kalkulationsprogramm.repository.KundenabzugRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.steuer.SteuerartErmittlung;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Monatswerte der Erfolgsanalyse für ein Jahr und das Vorjahr – nur echtes Geld:
 * <ul>
 *   <li>Umsatz netto: alle gestellten Rechnungen nach Rechnungsdatum, egal ob bezahlt – dieselben wie in
 *       der Rechnungsübersicht ({@link ErfolgsanalyseRechnungen}, kommen vom Aufrufer). Gutschriften und
 *       Stornos mindern den Umsatz ihres Monats.</li>
 *   <li>Eingangsrechnungen netto: bezahlte Rechnungen und Gutschriften von Lieferanten nach
 *       Rechnungsdatum (für die Vorsteuer maßgeblich), jede genau einmal – auch wenn sie einem
 *       Projekt zugeordnet ist. Mit Skonto zählt der gezahlte Betrag, auf netto zurückgerechnet.
 *       Kleinunternehmer bekommen keine Vorsteuer zurück: Bei ihnen zählt der volle Betrag mit
 *       Umsatzsteuer. Maßgeblich ist die heutige Firmeneinstellung, auch für frühere Jahre.</li>
 *   <li>Kassenbons und Barausgaben ({@link ErfolgsanalyseBelegausgaben}): geprüfte Belege nach Belegdatum,
 *       die nicht als Lieferantenrechnung im Programm stehen, netto, beim Kleinunternehmer brutto. Steht
 *       eine Ausgabe als Lieferantenrechnung da, zählt sie nur dort, und erst wenn sie bezahlt ist.</li>
 *   <li>Kundenabzüge netto: Skonto und Nachlässe nach dem Tag des Geldeingangs ({@link KundenabzugRepository}). Sie
 *       stehen neben dem Umsatz und sind darin nicht verrechnet.</li>
 *   <li>Lohnkosten: tatsächlich gezahlte Löhne aus den Lohnabrechnungen ({@link LohnkostenJahr}),
 *       nur für Admins und Geschäftsführung.</li>
 *   <li>Fehlende Lohnabrechnungen je Mitarbeiter und Monat ({@link FehlendeLohnabrechnungen}),
 *       ebenfalls nur mit Lohnrecht.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class ErfolgsanalyseMonate {

    private static final double REGEL_MWST = 0.19;

    private final LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    private final ErfolgsanalyseLohnkosten erfolgsanalyseLohnkosten;
    private final FehlendeLohnabrechnungenLader fehlendeLohnabrechnungen;
    private final ErfolgsanalyseBelegausgaben erfolgsanalyseBelegausgaben;
    private final SteuerartErmittlung steuerartErmittlung;
    private final KundenabzugRepository kundenabzuege;

    /**
     * Füllt die Monatswerte und – nur mit Lohnrecht – die fehlenden Lohnabrechnungen in die Statistik.
     * Ohne Lohnrecht bleiben {@code fehlendeLohnabrechnungen} und {@code keineLohnabrechnungenImJahr}
     * {@code null}, und es wird nichts aus den Lohnabrechnungen gelesen.
     *
     * @param monat   {@code null} = alle zwölf Monate, sonst Januar bis zu diesem Monat
     * @param mitLohn Aufrufer darf Lohnzahlen sehen ({@code LohnZugriff})
     */
    public void fuelle(UmsatzStatistikDto ziel, int jahr, Integer monat, List<UmsatzRechnung> rechnungen,
            List<UmsatzRechnung> rechnungenVorjahr, boolean mitLohn) {
        FehlendeLohnabrechnungen.Ergebnis luecken = mitLohn ? fehlendeLohnabrechnungen.fuer(jahr, monat) : null;
        ziel.setMonatsUmsaetze(monate(jahr, monat, rechnungen, rechnungenVorjahr, luecken));
        if (luecken != null) {
            ziel.setFehlendeLohnabrechnungen(luecken.fehlend());
            ziel.setKeineLohnabrechnungenImJahr(luecken.keineLohnabrechnungenImJahr());
        }
    }

    /**
     * @param monat              {@code null} = alle zwölf Monate, sonst Januar bis zu diesem Monat
     * @param rechnungen         gestellte Rechnungen des Jahres
     * @param rechnungenVorjahr  gestellte Rechnungen des Vorjahres
     * @param luecken            fehlende Lohnabrechnungen; {@code null} = ohne Lohnrecht, keine Lohnwerte
     */
    private List<MonatsumsatzDto> monate(int jahr, Integer monat, List<UmsatzRechnung> rechnungen,
            List<UmsatzRechnung> rechnungenVorjahr, FehlendeLohnabrechnungen.Ergebnis luecken) {
        boolean mitLohn = luecken != null;
        double[] umsatz = umsatzJeMonat(rechnungen);
        double[] umsatzVorjahr = umsatzJeMonat(rechnungenVorjahr);
        // Ohne Vorsteuerabzug kosten Eingangsrechnungen und Belege den vollen Betrag
        boolean brutto = !steuerartErmittlung.aktuell().weistSteuerAus();
        double[] eingang = eingangsrechnungenJeMonat(jahr, brutto);
        double[] eingangVorjahr = eingangsrechnungenJeMonat(jahr - 1, brutto);
        double[] belege = erfolgsanalyseBelegausgaben.jeMonat(jahr, brutto);
        double[] belegeVorjahr = erfolgsanalyseBelegausgaben.jeMonat(jahr - 1, brutto);
        double[] abzuege = kundenabzuegeJeMonat(jahr);
        double[] abzuegeVorjahr = kundenabzuegeJeMonat(jahr - 1);
        LohnkostenJahr lohn = mitLohn ? erfolgsanalyseLohnkosten.fuerJahr(jahr) : null;
        LohnkostenJahr lohnVorjahr = mitLohn ? erfolgsanalyseLohnkosten.fuerJahr(jahr - 1) : null;

        int bis = monat != null ? monat : 12;
        List<MonatsumsatzDto> ergebnis = new ArrayList<>(bis);
        for (int m = 1; m <= bis; m++) {
            MonatsumsatzDto dto = new MonatsumsatzDto();
            dto.setMonat(m);
            dto.setDiesesJahr(aufCent(umsatz[m]));
            dto.setLetztesJahr(aufCent(umsatzVorjahr[m]));
            dto.setLieferantenkosten(eingang[m]);
            dto.setLieferantenkostenVorjahr(eingangVorjahr[m]);
            dto.setBelegausgaben(belege[m]);
            dto.setBelegausgabenVorjahr(belegeVorjahr[m]);
            dto.setKundenabzuege(abzuege[m]);
            dto.setKundenabzuegeVorjahr(abzuegeVorjahr[m]);
            if (lohn != null) {
                dto.setLohnkosten(lohn.betrag(m));
                dto.setLohnkostenVorjahr(lohnVorjahr.betrag(m));
            }
            ergebnis.add(dto);
        }
        return ergebnis;
    }

    private static double aufCent(double betrag) {
        return Math.round(betrag * 100d) / 100d;
    }

    /** Nettoumsatz je Monat; Index 1–12 = Monat, Index 0 bleibt leer. */
    private static double[] umsatzJeMonat(List<UmsatzRechnung> rechnungen) {
        double[] jeMonat = new double[13];
        for (UmsatzRechnung rechnung : rechnungen) {
            if (rechnung.datum() != null) {
                jeMonat[rechnung.datum().getMonthValue()] += rechnung.netto();
            }
        }
        return jeMonat;
    }

    /** Schon je Rechnung netto gespeichert; beim Kleinunternehmer ist das der volle Abzug. */
    private double[] kundenabzuegeJeMonat(int jahr) {
        double[] jeMonat = new double[13];
        kundenabzuege.summeJeMonat(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31))
                .forEach(zeile -> jeMonat[zeile.monat()] = zeile.netto().doubleValue());
        return jeMonat;
    }

    private double[] eingangsrechnungenJeMonat(int jahr, boolean brutto) {
        double[] jeMonat = new double[13];
        List<LieferantGeschaeftsdokument> docs = lieferantGeschaeftsdokumentRepository
                .findRechnungenByDatumBetween(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31));
        for (LieferantGeschaeftsdokument gd : docs) {
            if (Boolean.TRUE.equals(gd.getBezahlt()) && gd.getDokumentDatum() != null) {
                jeMonat[gd.getDokumentDatum().getMonthValue()] += brutto ? brutto(gd) : netto(gd);
            }
        }
        return jeMonat;
    }

    /**
     * Ist ein gezahlter Betrag eingetragen (Issue #545: immer, nicht nur bei Skonto), zählt er,
     * auf netto zurückgerechnet: gezahlt × netto / brutto, wenn beide da sind, sonst
     * gezahlt / (1 + MwSt-Satz der Rechnung, sonst 19 %). Ohne gezahlten Betrag und bei Gutschriften
     * (negativer Nettobetrag, kein gezahlter Betrag) der Nettobetrag.
     */
    private static double netto(LieferantGeschaeftsdokument gd) {
        if (gd.getTatsaechlichGezahlt() == null || gd.istGutschrift()) {
            return gd.getBetragNetto() != null ? gd.getBetragNetto().doubleValue() : 0d;
        }
        double gezahlt = gd.getTatsaechlichGezahlt().doubleValue();
        if (gd.getBetragNetto() != null && gd.getBetragBrutto() != null && gd.getBetragBrutto().signum() != 0) {
            return gezahlt * gd.getBetragNetto().doubleValue() / gd.getBetragBrutto().doubleValue();
        }
        return gezahlt / (1 + mwstAnteil(gd));
    }

    /**
     * Voller Betrag mit Umsatzsteuer: gezahlter Betrag, sonst (auch bei Gutschriften) der
     * Bruttobetrag, sonst netto + Umsatzsteuer der Rechnung.
     */
    private static double brutto(LieferantGeschaeftsdokument gd) {
        if (gd.getTatsaechlichGezahlt() != null && !gd.istGutschrift()) {
            return gd.getTatsaechlichGezahlt().doubleValue();
        }
        if (gd.getBetragBrutto() != null) {
            return gd.getBetragBrutto().doubleValue();
        }
        return gd.getBetragNetto() != null ? gd.getBetragNetto().doubleValue() * (1 + mwstAnteil(gd)) : 0d;
    }

    /** MwSt als Anteil (0,19); ältere Daten mit 19 statt 0,19 werden mitverstanden. */
    private static double mwstAnteil(LieferantGeschaeftsdokument gd) {
        return gd.getMwstSatz() == null ? REGEL_MWST : MwstSatz.alsAnteil(gd.getMwstSatz()).doubleValue();
    }
}
