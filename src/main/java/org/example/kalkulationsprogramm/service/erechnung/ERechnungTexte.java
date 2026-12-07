package org.example.kalkulationsprogramm.service.erechnung;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Macht aus den Codes und Rohwerten einer E-Rechnung die Texte der Lesefassung – in der Sprache
 * einer normalen Rechnung statt in Norm-Kürzeln. Rein, ohne Spring; unbekannte Codes bleiben
 * sichtbar stehen, statt zu verschwinden.
 */
final class ERechnungTexte {

    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DecimalFormatSymbols DEUTSCH = DecimalFormatSymbols.getInstance(Locale.GERMANY);

    /** Themen-Kürzel am Anfang einer Bemerkung, z. B. {@code #ZZZ#} oder {@code #AAI#}. */
    private static final Pattern THEMEN_KUERZEL = Pattern.compile("^#[A-Za-z0-9]{1,6}+#");
    /** XRechnung-Zeile {@code #SKONTO#TAGE=14#PROZENT=2.00#} bzw. {@code #VERZUG#…}. */
    private static final Pattern BEDINGUNG = Pattern.compile(
            "^#(SKONTO|VERZUG)#TAGE=(\\d{1,4}+)#PROZENT=(\\d{1,3}+(?:\\.\\d{1,4}+)?+)(?:#BASISBETRAG=(-?+\\d{1,12}+(?:\\.\\d{1,4}+)?+))?+#$");

    private static final Map<String, String> EINHEITEN = Map.ofEntries(
            Map.entry("H87", "Stk"), Map.entry("C62", "Stk"), Map.entry("PCE", "Stk"), Map.entry("NAR", "Stk"),
            Map.entry("EA", "Stk"), Map.entry("XPP", "Stk"), Map.entry("MTR", "m"), Map.entry("MTK", "m²"),
            Map.entry("MTQ", "m³"), Map.entry("HUR", "Std"), Map.entry("MIN", "min"), Map.entry("DAY", "Tag"),
            Map.entry("WEE", "Woche"), Map.entry("MON", "Monat"), Map.entry("ANN", "Jahr"),
            Map.entry("KGM", "kg"), Map.entry("GRM", "g"), Map.entry("TNE", "t"), Map.entry("LTR", "l"),
            Map.entry("MLT", "ml"), Map.entry("KMT", "km"), Map.entry("CMT", "cm"), Map.entry("MMT", "mm"),
            Map.entry("LS", "pauschal"), Map.entry("SET", "Satz"), Map.entry("PR", "Paar"),
            Map.entry("XPK", "Pack"), Map.entry("PK", "Pack"), Map.entry("XBX", "Karton"), Map.entry("XCT", "Karton"),
            Map.entry("XRO", "Rolle"), Map.entry("XBG", "Beutel"), Map.entry("XPA", "Paket"),
            Map.entry("XBE", "Bund"), Map.entry("KWH", "kWh"), Map.entry("P1", "%"));

    private static final Map<String, String> ARTEN = Map.of(
            "380", "Rechnung", "381", "Gutschrift", "384", "Korrekturrechnung", "389", "Gutschrift",
            "326", "Teilrechnung", "875", "Abschlagsrechnung", "876", "Teilschlussrechnung",
            "877", "Schlussrechnung", "386", "Anzahlungsrechnung");

    private static final Map<String, String> ZAHLUNGSARTEN = Map.of(
            "58", "SEPA-Überweisung", "30", "Überweisung", "42", "Überweisung", "59", "SEPA-Lastschrift",
            "49", "Lastschrift", "10", "Barzahlung", "48", "Kartenzahlung", "54", "Kartenzahlung",
            "55", "Kartenzahlung", "20", "Scheck");

    private ERechnungTexte() {
    }

    static String betrag(BigDecimal wert) {
        return wert == null ? "" : new DecimalFormat("#,##0.00", DEUTSCH).format(wert);
    }

    /** Einzelpreis: mindestens zwei, höchstens vier Nachkommastellen. */
    static String preis(BigDecimal wert) {
        return wert == null ? "" : new DecimalFormat("#,##0.00##", DEUTSCH).format(wert);
    }

    /** Menge ohne überflüssige Nullen: „10“, „2,5“. */
    static String menge(BigDecimal wert) {
        return wert == null ? "" : new DecimalFormat("#,##0.####", DEUTSCH).format(wert);
    }

    static String prozent(BigDecimal wert) {
        return wert == null ? "" : new DecimalFormat("0.##", DEUTSCH).format(wert) + " %";
    }

    static String datum(LocalDate tag) {
        return tag == null ? "" : TAG.format(tag);
    }

    /** {@code 20261202} (CII) oder {@code 2026-12-02}, auch mit Zeitzone dahinter (UBL). */
    static LocalDate liesDatum(String roh) {
        if (roh == null) {
            return null;
        }
        String text = roh.strip();
        try {
            if (text.length() == 8 && text.chars().allMatch(Character::isDigit)) {
                return LocalDate.parse(text, DateTimeFormatter.BASIC_ISO_DATE);
            }
            return text.length() >= 10 ? LocalDate.parse(text.substring(0, 10)) : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    static String zeitraum(LocalDate von, LocalDate bis) {
        if (von == null && bis == null) {
            return null;
        }
        if (von == null || bis == null || von.equals(bis)) {
            return datum(von != null ? von : bis);
        }
        return datum(von) + " – " + datum(bis);
    }

    /** UN/ECE-Code der Einheit als Kürzel; ein unbekannter Code bleibt stehen. */
    static String einheit(String code) {
        if (code == null || code.isBlank()) {
            return "";
        }
        return EINHEITEN.getOrDefault(code.strip().toUpperCase(Locale.ROOT), code.strip());
    }

    static String rechnungsart(String typCode, boolean gutschriftWurzel) {
        String art = typCode == null ? null : ARTEN.get(typCode.strip());
        return art != null ? art : gutschriftWurzel ? "Gutschrift" : "Rechnung";
    }

    /** Zahlungsart als Wort; {@code null}, wenn der Code nichts Brauchbares sagt. */
    static String zahlungsart(String code, String freitext) {
        if (freitext != null && !freitext.isBlank()) {
            return einzeilig(freitext);
        }
        return code == null ? null : ZAHLUNGSARTEN.get(code.strip());
    }

    /** Zeile der Steuer-Aufstellung: „19 % USt“, „steuerfrei“, „§ 13b UStG …“. */
    static String steuerart(String kategorie, BigDecimal satz) {
        String code = kategorie == null ? "S" : kategorie.strip().toUpperCase(Locale.ROOT);
        return switch (code) {
            case "AE" -> "Steuerschuld geht auf den Empfänger über (§ 13b UStG)";
            case "E" -> "steuerfrei";
            case "K" -> "innergemeinschaftliche Lieferung, steuerfrei";
            case "G" -> "Ausfuhr, steuerfrei";
            case "O" -> "nicht steuerbar";
            default -> prozent(satz == null ? BigDecimal.ZERO : satz) + " USt";
        };
    }

    /** Bemerkung ohne Themen-Kürzel; Zeilenumbrüche bleiben, Leerraum wird geglättet. */
    static String bemerkung(String roh) {
        if (roh == null) {
            return null;
        }
        String text = THEMEN_KUERZEL.matcher(roh.strip()).replaceFirst("").strip();
        List<String> zeilen = new ArrayList<>();
        for (String zeile : text.split("\\R")) {
            String glatt = einzeilig(zeile);
            if (!glatt.isEmpty()) {
                zeilen.add(glatt);
            }
        }
        return zeilen.isEmpty() ? null : String.join("\n", zeilen);
    }

    /** Alles in einer Zeile: Umbrüche und mehrfacher Leerraum werden ein Leerzeichen. */
    static String einzeilig(String roh) {
        return roh == null ? "" : roh.replaceAll("\\s++", " ").strip();
    }

    /**
     * Zahlungsbedingungen zeilenweise. XRechnung-Zeilen wie {@code #SKONTO#TAGE=14#PROZENT=2.00#}
     * werden zu einem Satz; alles andere bleibt, wie der Lieferant es geschrieben hat. Eine
     * Skonto- oder Verzugs-Zeile mit 0 Tagen oder 0 Prozent sagt nichts und entfällt.
     */
    static List<String> zahlungsbedingungen(String roh, String waehrung) {
        List<String> zeilen = new ArrayList<>();
        if (roh == null) {
            return zeilen;
        }
        for (String zeile : roh.split("\\R")) {
            String glatt = einzeilig(zeile);
            if (glatt.isEmpty()) {
                continue;
            }
            Matcher treffer = BEDINGUNG.matcher(glatt.replace(" ", ""));
            if (!treffer.matches()) {
                zeilen.add(glatt);
                continue;
            }
            int tage = Integer.parseInt(treffer.group(2));
            BigDecimal prozent = new BigDecimal(treffer.group(3));
            if (!ERechnungSkonto.gilt(tage, prozent)) {
                continue;
            }
            String basis = treffer.group(4) == null ? ""
                    : " (auf " + betrag(new BigDecimal(treffer.group(4))) + (waehrung == null ? "" : " " + waehrung)
                            + ")";
            zeilen.add(("SKONTO".equals(treffer.group(1))
                    ? new ERechnungSkonto(tage, prozent).alsSatz()
                    : prozent(prozent) + " Verzugszinsen nach " + tage + " Tagen") + basis);
        }
        return zeilen;
    }

    /**
     * Das Skonto einer einzelnen Zeile der Zahlungsbedingungen ({@code #SKONTO#TAGE=7#PROZENT=2.00#});
     * leer bei jeder anderen Zeile und bei 0 Tagen oder 0 Prozent.
     */
    static Optional<ERechnungSkonto> skonto(String zeile) {
        Matcher treffer = BEDINGUNG.matcher(einzeilig(zeile).replace(" ", ""));
        if (!treffer.matches() || !"SKONTO".equals(treffer.group(1))) {
            return Optional.empty();
        }
        int tage = Integer.parseInt(treffer.group(2));
        BigDecimal prozent = new BigDecimal(treffer.group(3));
        return ERechnungSkonto.gilt(tage, prozent)
                ? Optional.of(new ERechnungSkonto(tage, prozent.stripTrailingZeros())) : Optional.empty();
    }

    /** IBAN in Viererblöcken; alles andere (Kontonummer) unverändert. */
    static String iban(String roh) {
        if (roh == null) {
            return null;
        }
        String eng = roh.replace(" ", "").toUpperCase(Locale.ROOT);
        if (eng.length() < 15 || eng.length() > 34 || !Character.isLetter(eng.charAt(0))
                || !Character.isLetter(eng.charAt(1))) {
            return roh.strip();
        }
        StringBuilder bloecke = new StringBuilder();
        for (int i = 0; i < eng.length(); i += 4) {
            bloecke.append(bloecke.isEmpty() ? "" : " ").append(eng, i, Math.min(i + 4, eng.length()));
        }
        return bloecke.toString();
    }

    /** Steuersatz ohne überflüssige Nullen, damit „19.00“ und „19“ gleich aussehen. */
    static BigDecimal glatt(BigDecimal satz) {
        return satz == null ? null : satz.setScale(Math.max(0, satz.stripTrailingZeros().scale()), RoundingMode.UNNECESSARY);
    }
}
