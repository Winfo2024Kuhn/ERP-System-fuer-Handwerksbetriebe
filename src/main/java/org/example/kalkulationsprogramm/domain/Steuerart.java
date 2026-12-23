package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;

/**
 * Umsatzsteuer eines Ausgangsdokuments: Satz, gedruckter Hinweis und Kategorie der E-Rechnung an
 * einer Stelle. Gespeichert als Text am Dokument; der Satz allein reicht nicht, weil 0 % mehrere
 * Gründe haben kann. Eine weitere Art braucht nur einen neuen Wert hier und ihre Fachregeln.
 */
public enum Steuerart {

    /** Regelbesteuerung mit 19 % Umsatzsteuer. */
    REGEL("0.19", null, "S", "Regelbesteuerung"),

    /** § 19 UStG: Auf keinem Dokument darf Umsatzsteuer stehen (sonst Steuerschuld nach § 14c UStG). */
    KLEINUNTERNEHMER("0", "Steuerfrei als Kleinunternehmer nach § 19 UStG.", "E", "Kleinunternehmer"),

    /** § 13b UStG: Bauleistung an einen Betrieb, der selbst baut; er führt die Umsatzsteuer ab. */
    BAULEISTUNG_13B("0", "Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).", "AE",
            "Bauleistung § 13b");

    private final BigDecimal satz;
    private final String hinweis;
    private final String xmlKategorie;
    private final String kurzname;

    Steuerart(String satz, String hinweis, String xmlKategorie, String kurzname) {
        this.satz = new BigDecimal(satz);
        this.hinweis = hinweis;
        this.xmlKategorie = xmlKategorie;
        this.kurzname = kurzname;
    }

    /** Steuersatz als Anteil, z. B. {@code 0.19}. */
    public BigDecimal getSatz() {
        return satz;
    }

    /** Pflichthinweis unter der Summe und Befreiungsgrund der E-Rechnung (BT-120); {@code null} = keiner. */
    public String getHinweis() {
        return hinweis;
    }

    /** Umsatzsteuer-Kategorie der E-Rechnung (UNTDID 5305), z. B. {@code S}, {@code E} oder {@code AE}. */
    public String getXmlKategorie() {
        return xmlKategorie;
    }

    /** Steht auf dem Dokument eine Zeile „Umsatzsteuer“? Sonst fehlen auch „netto“ und „brutto“. */
    public boolean weistSteuerAus() {
        return satz.signum() != 0;
    }

    /**
     * Umsatzsteuer für Verlauf und Vergleich: der Satz, ohne ausgewiesene Steuer
     * „keine (Kleinunternehmer)“ bzw. „keine (Bauleistung § 13b)“.
     */
    public String bezeichnung(String satzText) {
        return weistSteuerAus() ? satzText : "keine (" + kurzname + ")";
    }

    /** Steuerart zur Firmeneinstellung „Kleinunternehmer (§ 19 UStG)“. */
    public static Steuerart fuerEinstellung(boolean kleinunternehmer) {
        return kleinunternehmer ? KLEINUNTERNEHMER : REGEL;
    }

    /** Liest einen Wert von außen; leer bei fehlender oder unbekannter Angabe. */
    public static Optional<Steuerart> ausText(String text) {
        return Arrays.stream(values()).filter(art -> art.name().equals(text)).findFirst();
    }
}
