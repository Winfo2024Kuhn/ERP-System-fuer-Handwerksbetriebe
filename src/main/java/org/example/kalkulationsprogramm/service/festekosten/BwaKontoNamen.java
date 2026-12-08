package org.example.kalkulationsprogramm.service.festekosten;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;

/**
 * Lesbare Namen für BWA-Konten und der Hinweis, welche Konten meist schon als Eingangsrechnung im
 * Programm sind (rein, ohne Spring). Die Liste gilt für SKR03 – bei einer BWA im SKR04 bedeuten die
 * Nummern etwas anderes, dort bleibt es bei der Bezeichnung aus der BWA.
 */
public final class BwaKontoNamen {

    private static final Map<String, String> SKR03 = Map.ofEntries(
            Map.entry("4210", "Miete"),
            Map.entry("4230", "Heizung"),
            Map.entry("4240", "Strom, Gas & Wasser"),
            Map.entry("4250", "Reinigung"),
            Map.entry("4270", "Grundsteuer & Abgaben fürs Grundstück"),
            Map.entry("4280", "Sonstige Raumkosten"),
            Map.entry("4360", "Versicherungen"),
            Map.entry("4380", "Beiträge (Kammer, Innung, Verbände)"),
            Map.entry("4390", "Sonstige Abgaben"),
            Map.entry("4510", "Kfz-Steuer"),
            Map.entry("4520", "Kfz-Versicherung"),
            Map.entry("4530", "Sprit & laufende Fahrzeugkosten"),
            Map.entry("4540", "Fahrzeug-Reparaturen"),
            Map.entry("4600", "Werbung"),
            Map.entry("4806", "Wartung Software & Computer"),
            Map.entry("4810", "Leasing (Maschinen)"),
            Map.entry("4920", "Telefon"),
            Map.entry("4925", "Internet"),
            Map.entry("4930", "Büromaterial"),
            Map.entry("4950", "Rechtsanwalt & Beratung"),
            Map.entry("4955", "Buchführung/Steuerberater"),
            Map.entry("4970", "Bankgebühren"),
            Map.entry("4985", "Werkzeug & Kleingeräte"),
            Map.entry("2110", "Zinsen für Kredite"),
            Map.entry("2120", "Zinsen für Kredite"));

    /** Strom, Reinigung, Sprit, Reparaturen, Werbung, Software, Telefon, Internet, Büro, Werkzeug. */
    private static final Set<String> MEIST_MIT_RECHNUNG = Set.of(
            "4240", "4250", "4530", "4540", "4600", "4806", "4920", "4925", "4930", "4985", "4805");

    private BwaKontoNamen() {
    }

    /** Lesbarer Name: feste Liste (SKR03), sonst die BWA-Bezeichnung in normaler Schreibung. */
    public static String name(String konto, String bwaBezeichnung, BwaKontenrahmen rahmen) {
        String bekannt = istSkr03(rahmen) && konto != null ? SKR03.get(konto.strip()) : null;
        if (bekannt != null) {
            return bekannt;
        }
        if (bwaBezeichnung == null || bwaBezeichnung.isBlank()) {
            return "Konto " + (konto == null ? "" : konto.strip());
        }
        return normaleSchreibung(bwaBezeichnung.strip());
    }

    /** Kommen die Kosten dieses Kontos meist schon als Eingangsrechnung ins Programm? */
    public static boolean meistMitRechnung(String konto, BwaKontenrahmen rahmen) {
        return konto != null && istSkr03(rahmen) && MEIST_MIT_RECHNUNG.contains(konto.strip());
    }

    /** Konten 89xx: Gutschriften und Privatanteile (mindern Kosten, sind selbst keine). */
    public static boolean istGutschriftOderPrivatanteil(String konto) {
        return konto != null && konto.strip().length() >= 4 && konto.strip().startsWith("89");
    }

    private static boolean istSkr03(BwaKontenrahmen rahmen) {
        return rahmen != BwaKontenrahmen.SKR04;
    }

    /**
     * „KFZ-VERSICHERUNGEN“ → „Kfz-Versicherungen“. Nur reine Großschreibung wird umgestellt;
     * steht schon gemischte Schreibung da, bleibt der Text, wie er ist.
     */
    static String normaleSchreibung(String text) {
        if (!text.equals(text.toUpperCase(Locale.GERMAN)) || text.equals(text.toLowerCase(Locale.GERMAN))) {
            return text;
        }
        StringBuilder sb = new StringBuilder(text.length());
        boolean wortAnfang = true;
        for (char c : text.toLowerCase(Locale.GERMAN).toCharArray()) {
            sb.append(wortAnfang ? Character.toUpperCase(c) : c);
            wortAnfang = Character.isWhitespace(c) || c == '-' || c == '/' || c == '(';
        }
        return sb.toString();
    }
}
