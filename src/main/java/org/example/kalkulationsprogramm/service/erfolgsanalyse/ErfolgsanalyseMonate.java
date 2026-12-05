package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Projekt.MonatsumsatzDto;
import org.example.kalkulationsprogramm.dto.Projekt.UmsatzStatistikDto;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Monatswerte der Erfolgsanalyse für ein Jahr und das Vorjahr – nur echtes Geld:
 * <ul>
 *   <li>Umsatz brutto: bezahlte Ausgangsrechnungen nach Rechnungsdatum (kommen vom Aufrufer).</li>
 *   <li>Eingangsrechnungen netto: bezahlte Rechnungen und Gutschriften von Lieferanten nach
 *       Rechnungsdatum (für die Vorsteuer maßgeblich), jede genau einmal – auch wenn sie einem
 *       Projekt zugeordnet ist. Mit Skonto zählt der gezahlte Betrag, auf netto zurückgerechnet.</li>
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

    /**
     * Füllt die Monatswerte und – nur mit Lohnrecht – die fehlenden Lohnabrechnungen in die Statistik.
     * Ohne Lohnrecht bleiben {@code fehlendeLohnabrechnungen} und {@code keineLohnabrechnungenImJahr}
     * {@code null}, und es wird nichts aus den Lohnabrechnungen gelesen.
     *
     * @param monat   {@code null} = alle zwölf Monate, sonst Januar bis zu diesem Monat
     * @param mitLohn Aufrufer darf Lohnzahlen sehen ({@code LohnZugriff})
     */
    public void fuelle(UmsatzStatistikDto ziel, int jahr, Integer monat, List<ProjektGeschaeftsdokument> rechnungen,
            List<ProjektGeschaeftsdokument> rechnungenVorjahr, boolean mitLohn) {
        FehlendeLohnabrechnungen.Ergebnis luecken = mitLohn ? fehlendeLohnabrechnungen.fuer(jahr, monat) : null;
        ziel.setMonatsUmsaetze(monate(jahr, monat, rechnungen, rechnungenVorjahr, luecken));
        if (luecken != null) {
            ziel.setFehlendeLohnabrechnungen(luecken.fehlend());
            ziel.setKeineLohnabrechnungenImJahr(luecken.keineLohnabrechnungenImJahr());
        }
    }

    /**
     * @param monat              {@code null} = alle zwölf Monate, sonst Januar bis zu diesem Monat
     * @param rechnungen         bezahlte Ausgangsrechnungen des Jahres
     * @param rechnungenVorjahr  bezahlte Ausgangsrechnungen des Vorjahres
     * @param luecken            fehlende Lohnabrechnungen; {@code null} = ohne Lohnrecht, keine Lohnwerte
     */
    private List<MonatsumsatzDto> monate(int jahr, Integer monat, List<ProjektGeschaeftsdokument> rechnungen,
            List<ProjektGeschaeftsdokument> rechnungenVorjahr, FehlendeLohnabrechnungen.Ergebnis luecken) {
        boolean mitLohn = luecken != null;
        double[] umsatz = umsatzJeMonat(rechnungen);
        double[] umsatzVorjahr = umsatzJeMonat(rechnungenVorjahr);
        double[] eingang = eingangsrechnungenJeMonat(jahr);
        double[] eingangVorjahr = eingangsrechnungenJeMonat(jahr - 1);
        LohnkostenJahr lohn = mitLohn ? erfolgsanalyseLohnkosten.fuerJahr(jahr) : null;
        LohnkostenJahr lohnVorjahr = mitLohn ? erfolgsanalyseLohnkosten.fuerJahr(jahr - 1) : null;

        int bis = monat != null ? monat : 12;
        List<MonatsumsatzDto> ergebnis = new ArrayList<>(bis);
        for (int m = 1; m <= bis; m++) {
            MonatsumsatzDto dto = new MonatsumsatzDto();
            dto.setMonat(m);
            dto.setDiesesJahr(umsatz[m]);
            dto.setLetztesJahr(umsatzVorjahr[m]);
            dto.setLieferantenkosten(eingang[m]);
            dto.setLieferantenkostenVorjahr(eingangVorjahr[m]);
            if (lohn != null) {
                dto.setLohnkosten(lohn.betrag(m));
                dto.setLohnkostenVorjahr(lohnVorjahr.betrag(m));
            }
            ergebnis.add(dto);
        }
        return ergebnis;
    }

    /** Index 1–12 = Monat, Index 0 bleibt leer. */
    private static double[] umsatzJeMonat(List<ProjektGeschaeftsdokument> rechnungen) {
        double[] jeMonat = new double[13];
        for (ProjektGeschaeftsdokument doc : rechnungen) {
            if (doc.getRechnungsdatum() != null && doc.getBruttoBetrag() != null) {
                jeMonat[doc.getRechnungsdatum().getMonthValue()] += doc.getBruttoBetrag().doubleValue();
            }
        }
        return jeMonat;
    }

    private double[] eingangsrechnungenJeMonat(int jahr) {
        double[] jeMonat = new double[13];
        List<LieferantGeschaeftsdokument> docs = lieferantGeschaeftsdokumentRepository
                .findRechnungenByDatumBetween(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31));
        for (LieferantGeschaeftsdokument gd : docs) {
            if (Boolean.TRUE.equals(gd.getBezahlt()) && gd.getDokumentDatum() != null) {
                jeMonat[gd.getDokumentDatum().getMonthValue()] += netto(gd);
            }
        }
        return jeMonat;
    }

    /** Mit Skonto: tatsächlich gezahlter Bruttobetrag auf netto zurückgerechnet, sonst der Nettobetrag. */
    private static double netto(LieferantGeschaeftsdokument gd) {
        if (Boolean.TRUE.equals(gd.getMitSkonto()) && gd.getTatsaechlichGezahlt() != null) {
            double mwst = gd.getMwstSatz() != null ? gd.getMwstSatz().doubleValue() : REGEL_MWST;
            return gd.getTatsaechlichGezahlt().doubleValue() / (1 + mwst);
        }
        return gd.getBetragNetto() != null ? gd.getBetragNetto().doubleValue() : 0d;
    }
}
