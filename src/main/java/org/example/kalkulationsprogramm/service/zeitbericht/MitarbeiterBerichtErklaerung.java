package org.example.kalkulationsprogramm.service.zeitbericht;

import java.math.BigDecimal;

/**
 * Erklärzeile unter den Kacheln in Handwerker-Sprache: was „Plus/Minus im Zeitraum“ bedeutet und wie daraus der
 * Stand des Stundenkontos wird. Die Zahlen sind dieselben wie in der Stundenkonto-Rechnung
 * ({@link MitarbeiterBerichtDaten#stundenkonto()}); bei Geschäftsführern nur der erste Satz.
 */
final class MitarbeiterBerichtErklaerung {

    private MitarbeiterBerichtErklaerung() {
    }

    static String text(MitarbeiterBerichtDaten bericht) {
        var konto = bericht.stundenkonto();
        String erster = zeitraum(konto.plusMinus());
        if (bericht.ohneStundenkonto()) {
            return erster;
        }
        String korrekturen = konto.korrekturen().signum() == 0 ? ""
                : " und Korrekturen (" + BerichtStunden.mitVorzeichen(konto.korrekturen()) + ")";
        return erster + " Mit dem Stand vom " + konto.standVorherAm().format(MitarbeiterBerichtTageslistePdf.DATUM)
                + " (" + BerichtStunden.mitVorzeichen(konto.standVorher()) + ")" + korrekturen
                + " ergibt das ein Stundenkonto von " + BerichtStunden.mitVorzeichen(konto.stand()) + " Std.";
    }

    private static String zeitraum(BigDecimal plusMinus) {
        int vorzeichen = BerichtStunden.hundertstel(plusMinus).signum();
        if (vorzeichen == 0) {
            return "Im Zeitraum genau das Soll erreicht.";
        }
        // „über/unter dem Soll“ statt „mehr gearbeitet“: Plus/Minus enthält auch Gutschriften (Urlaub, Feiertag …).
        return "Im Zeitraum " + BerichtStunden.text(plusMinus.abs()) + " Std. "
                + (vorzeichen > 0 ? "über" : "unter") + " dem Soll.";
    }
}
