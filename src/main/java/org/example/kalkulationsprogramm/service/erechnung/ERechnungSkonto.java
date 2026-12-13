package org.example.kalkulationsprogramm.service.erechnung;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.w3c.dom.Element;

/**
 * Skonto einer E-Rechnung: so viel Prozent Abzug bei Zahlung innerhalb von so vielen Tagen.
 * Einzige Stelle, die Skonto in einer E-Rechnungs-XML erkennt – die Lesefassung ({@link #stufen})
 * und die Geschäftsdaten ({@link #kuerzeste} über {@link ERechnungZahlungsbedingungen}) nutzen
 * beide diese Erkennung.
 *
 * <p>Quellen: die XRechnung-Zeile {@code #SKONTO#TAGE=7#PROZENT=2.00#} in den Zahlungsbedingungen
 * (UBL {@code PaymentTerms/Note}, CII {@code SpecifiedTradePaymentTerms/Description}) und in CII
 * zusätzlich die strukturierte Angabe {@code ApplicableTradePaymentDiscountTerms}; für die
 * Geschäftsdaten außerdem Freitext wie „14 Tage 2 % Skonto“ ({@link ZahlungsbedingungText}). Ein Skonto mit
 * 0 Tagen oder 0 Prozent ist keines. Nennt die Rechnung mehrere Stufen, zählt die mit der
 * kürzesten Frist – die Geschäftsdaten kennen nur eine Stufe.
 */
public record ERechnungSkonto(int tage, BigDecimal prozent) {

    /** „2 % Skonto bei Zahlung innerhalb von 7 Tagen“. */
    String alsSatz() {
        return ERechnungTexte.prozent(prozent) + " Skonto bei Zahlung innerhalb von " + tage + " Tagen";
    }

    /** {@code true}, wenn Tage und Prozent beide größer als null sind. */
    static boolean gilt(Integer tage, BigDecimal prozent) {
        return tage != null && tage > 0 && prozent != null && prozent.signum() > 0;
    }

    /**
     * Skonto mit der kürzesten Frist für die Geschäftsdaten ({@link ERechnungZahlungsbedingungen}):
     * die Stufen aus {@link #stufen(Element)} und zusätzlich die aus dem Freitext der
     * Zahlungsbedingungen ({@link ZahlungsbedingungText}), z. B. „8 Tage 2 % Skonto, 30 Tage netto“.
     */
    static Optional<ERechnungSkonto> kuerzeste(Element wurzel, List<ZahlungsbedingungText> freitexte) {
        List<ERechnungSkonto> alle = new ArrayList<>(stufen(wurzel));
        for (ZahlungsbedingungText text : freitexte) {
            text.skonto().stream().filter(stufe -> !alle.contains(stufe))
                    .forEach(alle::add);
        }
        return alle.stream().min(Comparator.comparingInt(ERechnungSkonto::tage));
    }

    /**
     * Alle Skonto-Stufen der Rechnung, die kürzeste Frist zuerst – nur die XRechnung-Zeile und die
     * strukturierte Angabe, kein Freitext (den druckt die Lesefassung ohnehin, wie er dasteht).
     */
    static List<ERechnungSkonto> stufen(Element wurzel) {
        List<ERechnungSkonto> stufen = new ArrayList<>();
        XmlKnoten knoten = XmlKnoten.von(wurzel);
        String kennung = ERechnungLeser.wurzelKennung(wurzel);
        if (ERechnungLeser.CII.equals(kennung)) {
            for (XmlKnoten bedingung : knoten.alle(
                    "SupplyChainTradeTransaction/ApplicableHeaderTradeSettlement/SpecifiedTradePaymentTerms")) {
                ausText(stufen, bedingung.text("Description"));
                for (XmlKnoten nachlass : bedingung.alle("ApplicableTradePaymentDiscountTerms")) {
                    strukturiert(stufen, nachlass);
                }
            }
        } else if (ERechnungLeser.UBL_RECHNUNG.equals(kennung) || ERechnungLeser.UBL_GUTSCHRIFT.equals(kennung)) {
            knoten.alle("PaymentTerms").forEach(bedingung -> ausText(stufen, bedingung.text("Note")));
        }
        stufen.sort(Comparator.comparingInt(ERechnungSkonto::tage));
        return stufen;
    }

    private static void ausText(List<ERechnungSkonto> ziel, String text) {
        if (text == null) {
            return;
        }
        for (String zeile : text.split("\\R")) {
            ERechnungTexte.skonto(zeile).filter(skonto -> !ziel.contains(skonto)).ifPresent(ziel::add);
        }
    }

    /** CII: {@code BasisPeriodMeasure} in Tagen und {@code CalculationPercent}. */
    private static void strukturiert(List<ERechnungSkonto> ziel, XmlKnoten nachlass) {
        XmlKnoten frist = nachlass.kind("BasisPeriodMeasure");
        String einheit = frist.attribut("unitCode");
        BigDecimal tage = frist.zahl();
        BigDecimal prozent = nachlass.zahl("CalculationPercent");
        boolean inTagen = einheit == null || "DAY".equalsIgnoreCase(einheit);
        if (tage == null || !inTagen || tage.stripTrailingZeros().scale() > 0
                || tage.compareTo(BigDecimal.valueOf(3650)) > 0) {
            return;
        }
        if (gilt(tage.intValue(), prozent)) {
            ERechnungSkonto skonto = new ERechnungSkonto(tage.intValue(), prozent.stripTrailingZeros());
            if (!ziel.contains(skonto)) {
                ziel.add(skonto);
            }
        }
    }
}
