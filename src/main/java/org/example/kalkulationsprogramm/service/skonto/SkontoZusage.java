package org.example.kalkulationsprogramm.service.skonto;

import java.util.Locale;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Dokumenttyp;
import org.example.kalkulationsprogramm.domain.Skonto;

/**
 * Skonto, das dem Kunden in einem früheren Dokument des Vorgangs zugesagt ist; gefunden von {@link SkontoZusagen}.
 *
 * @param dokumentArt Bezeichnung, z. B. „Angebot“
 * @param skonto      immer vorhanden; ohne Skonto gibt es keine Zusage
 */
public record SkontoZusage(String dokumentNummer, String dokumentArt, Skonto skonto) {

    static SkontoZusage aus(AusgangsGeschaeftsDokument dokument, Skonto skonto) {
        return new SkontoZusage(dokument.getDokumentNummer(), bezeichnung(dokument.getTyp()), skonto);
    }

    /** „Im Angebot AN-2027-001 sind dem Kunden 2 % Skonto bei Zahlung in 10 Tagen zugesagt.“ */
    String meldung() {
        return (istAngebot() ? "Im " : "In der ") + dokumentArt + " " + dokumentNummer + " sind dem Kunden "
                + skonto.prozentText() + " Skonto bei Zahlung in " + skonto.tageText() + " zugesagt.";
    }

    /**
     * Protokolltext mit beiden Werten und dem Dokument der Zusage: jetzt schlechter als zugesagt oder nicht mehr
     * schlechter. Leer, wenn die Zusage vorher und nachher eingehalten ist.
     */
    Optional<String> protokoll(Skonto vorher, Skonto jetzt) {
        String was;
        if (jetzt.istSchlechterAls(skonto)) {
            was = "Weniger Skonto als zugesagt, von Hand bestätigt";
        } else if (vorher.istSchlechterAls(skonto)) {
            was = jetzt.equals(skonto) ? "Skonto wieder wie zugesagt" : "Skonto nicht mehr schlechter als zugesagt";
        } else {
            return Optional.empty();
        }
        return Optional.of(was + ": vorher " + vorher.text() + ", jetzt " + jetzt.text() + ". Zugesagt "
                + (istAngebot() ? "im " : "in der ") + dokumentArt + " " + dokumentNummer + ": " + skonto.text()
                + ".");
    }

    private boolean istAngebot() {
        return dokumentArt.toLowerCase(Locale.ROOT).endsWith("angebot");
    }

    private static String bezeichnung(AusgangsGeschaeftsDokumentTyp typ) {
        return typ == AusgangsGeschaeftsDokumentTyp.STORNO ? Dokumenttyp.STORNORECHNUNG.getLabel()
                : Dokumenttyp.valueOf(typ.name()).getLabel();
    }
}
