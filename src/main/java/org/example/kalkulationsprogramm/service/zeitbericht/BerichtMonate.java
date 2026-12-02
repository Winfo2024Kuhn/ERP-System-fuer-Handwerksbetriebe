package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Summen;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Abschnitt „Monat für Monat“ des Mitarbeiter-Berichts: je (angebrochenem) Kalendermonat Stunden,
 * Korrekturen, Stundenkonto am Monatsende sowie genommener Urlaub und Resturlaub am Monatsende.
 *
 * <p><b>Stundenkonto</b> läuft exakt fort: Stand Vormonat + Plus/Minus + Stundenkorrekturen des Monats. Die
 * erste Zeile beginnt beim Stand am Vortag des Zeitraums, die letzte endet beim Stand am Ende des Berichts.
 *
 * <p><b>Resturlaub am Monatsende</b> (nur für Monate im Jahr des Urlaubskontos) = Anspruch + Übertrag
 * − Verfallen (erst nach dem Verfallsdatum) + Urlaubskorrekturen des Urlaubsjahres mit Datum bis Monatsende − Urlaubstage
 * vom 1. Januar bis Monatsende. Die letzte Zeile weicht vom Rest der Urlaubstabelle genau um den Urlaub nach
 * dem Berichtsende ab – endet der Bericht gestern, ist das der „geplante“ Urlaub.
 */
public final class BerichtMonate {

    private BerichtMonate() {
    }

    /**
     * Eine Monatszeile.
     *
     * @param korrekturen    Stundenkorrekturen mit Datum im Monat
     * @param stundenkonto   Stand am letzten Tag des Monats im Bericht
     * @param urlaubGenommen Urlaubstage im Monat (im Zeitraum)
     * @param resturlaub     Resturlaub am letzten Tag des Monats im Bericht; {@code null} außerhalb des Urlaubsjahres
     */
    public record Monat(LocalDate von, LocalDate bis, Summen summen, BigDecimal korrekturen, BigDecimal stundenkonto,
            BigDecimal urlaubGenommen, BigDecimal resturlaub) {
    }

    /** Der Abschnitt lohnt sich erst, wenn der Zeitraum mehr als einen Kalendermonat berührt. */
    public static boolean anzeigen(MitarbeiterBerichtDaten bericht) {
        return !YearMonth.from(bericht.von()).equals(YearMonth.from(bericht.bis()));
    }

    static List<Monat> aus(MitarbeiterBerichtDaten bericht) {
        Urlaubskonto konto = bericht.urlaub();
        BigDecimal stand = bericht.stundenkontoVorher();
        BigDecimal urlaubBisher = bericht.urlaubVorher().tage();
        List<Monat> monate = new ArrayList<>();
        for (BerichtAbschnitte.Abschnitt abschnitt : BerichtAbschnitte.monate(bericht.tage())) {
            BigDecimal korrekturen = MitarbeiterBerichtDaten.stundenKorrekturen(imAbschnitt(bericht, abschnitt));
            stand = stand.add(abschnitt.summen().differenz()).add(korrekturen);
            BigDecimal genommen = abschnitt.summen().urlaubTage();
            BigDecimal rest = null;
            if (konto != null && abschnitt.bis().getYear() == konto.jahr()) {
                urlaubBisher = urlaubBisher.add(genommen);
                rest = resturlaub(bericht, konto, abschnitt.bis(), urlaubBisher);
            }
            monate.add(new Monat(abschnitt.von(), abschnitt.bis(), abschnitt.summen(), korrekturen, stand, genommen,
                    rest));
        }
        return monate;
    }

    private static BigDecimal resturlaub(MitarbeiterBerichtDaten bericht, Urlaubskonto konto, LocalDate monatsende,
            BigDecimal genommenBisher) {
        BigDecimal korrekturen = bericht.urlaubVorher().korrekturen().add(MitarbeiterBerichtDaten.summe(
                bericht.korrekturen().stream()
                        // nur Urlaubskorrekturen des Urlaubsjahres (nicht aus dem Vorjahr bei Berichten über Silvester)
                        .filter(k -> !k.istStunden() && k.datum().getYear() == konto.jahr()
                                && !k.datum().isAfter(monatsende))
                        .map(Korrektur::wert)));
        boolean verfallen = konto.verfallsdatum() != null && monatsende.isAfter(konto.verfallsdatum());
        return konto.jahresanspruch().add(konto.uebertrag())
                .subtract(verfallen ? konto.verfallen() : BigDecimal.ZERO)
                .add(korrekturen)
                .subtract(genommenBisher);
    }

    private static List<Korrektur> imAbschnitt(MitarbeiterBerichtDaten bericht, BerichtAbschnitte.Abschnitt a) {
        return bericht.korrekturen().stream()
                .filter(k -> !k.datum().isBefore(a.von()) && !k.datum().isAfter(a.bis()))
                .toList();
    }
}
