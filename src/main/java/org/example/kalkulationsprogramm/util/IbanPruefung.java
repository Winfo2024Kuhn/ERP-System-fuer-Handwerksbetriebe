package org.example.kalkulationsprogramm.util;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Die einzige IBAN-Prüfung im Backend (Bankverbindungen der Lieferanten, Abgleich beim Einlesen,
 * Auftraggeber der Sammelüberweisung). Rein, ohne Spring.
 *
 * <p>Regeln: Leerraum raus, groß geschrieben; Format {@code ^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$};
 * Länge je Land laut IBAN-Register (unbekanntes Land = ungültig); Prüfziffer Mod 97 = 1
 * ({@link Mod97}). IBANs nie ins Log schreiben.
 */
public final class IbanPruefung {

    /** Längste IBAN überhaupt. */
    public static final int MAX_LAENGE = 34;

    private static final Pattern FORMAT = Pattern.compile("^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}+$");
    private static final Pattern LEERRAUM = Pattern.compile("[\\s\\u00A0]++");

    /** IBAN-Länge je Land (SWIFT IBAN Registry). */
    private static final Map<String, Integer> LAENGE_JE_LAND = Map.ofEntries(
            Map.entry("AD", 24), Map.entry("AE", 23), Map.entry("AL", 28), Map.entry("AT", 20),
            Map.entry("AZ", 28), Map.entry("BA", 20), Map.entry("BE", 16), Map.entry("BG", 22),
            Map.entry("BH", 22), Map.entry("BR", 29), Map.entry("BY", 28), Map.entry("CH", 21),
            Map.entry("CR", 22), Map.entry("CY", 28), Map.entry("CZ", 24), Map.entry("DE", 22),
            Map.entry("DK", 18), Map.entry("DO", 28), Map.entry("EE", 20), Map.entry("EG", 29),
            Map.entry("ES", 24), Map.entry("FI", 18), Map.entry("FO", 18), Map.entry("FR", 27),
            Map.entry("GB", 22), Map.entry("GE", 22), Map.entry("GI", 23), Map.entry("GL", 18),
            Map.entry("GR", 27), Map.entry("GT", 28), Map.entry("HR", 21), Map.entry("HU", 28),
            Map.entry("IE", 22), Map.entry("IL", 23), Map.entry("IQ", 23), Map.entry("IS", 26),
            Map.entry("IT", 27), Map.entry("JO", 30), Map.entry("KW", 30), Map.entry("KZ", 20),
            Map.entry("LB", 28), Map.entry("LC", 32), Map.entry("LI", 21), Map.entry("LT", 20),
            Map.entry("LU", 20), Map.entry("LV", 21), Map.entry("LY", 25), Map.entry("MC", 27),
            Map.entry("MD", 24), Map.entry("ME", 22), Map.entry("MK", 19), Map.entry("MR", 27),
            Map.entry("MT", 31), Map.entry("MU", 30), Map.entry("NL", 18), Map.entry("NO", 15),
            Map.entry("PK", 24), Map.entry("PL", 28), Map.entry("PS", 29), Map.entry("PT", 25),
            Map.entry("QA", 29), Map.entry("RO", 24), Map.entry("RS", 22), Map.entry("SA", 24),
            Map.entry("SC", 31), Map.entry("SD", 18), Map.entry("SE", 24), Map.entry("SI", 19),
            Map.entry("SK", 24), Map.entry("SM", 27), Map.entry("ST", 25), Map.entry("SV", 28),
            Map.entry("TL", 23), Map.entry("TN", 24), Map.entry("TR", 26), Map.entry("UA", 29),
            Map.entry("VA", 22), Map.entry("VG", 24), Map.entry("XK", 20));

    private IbanPruefung() {
    }

    /** Ohne Leerraum und groß; leer → {@code null}. Prüft nichts. */
    public static String normalisiere(String roh) {
        if (roh == null) {
            return null;
        }
        String eng = LEERRAUM.matcher(roh).replaceAll("").toUpperCase(Locale.ROOT);
        return eng.isEmpty() ? null : eng;
    }

    /** Format, Länge des Landes und Prüfziffer stimmen (Eingabe darf Leerzeichen enthalten). */
    public static boolean istGueltig(String roh) {
        return gueltigOderNull(roh) != null;
    }

    /** Die normalisierte IBAN, wenn sie gültig ist, sonst {@code null}. */
    public static String gueltigOderNull(String roh) {
        if (roh == null || roh.length() > 3 * MAX_LAENGE) {
            return null;
        }
        String iban = normalisiere(roh);
        if (iban == null || iban.length() > MAX_LAENGE || !FORMAT.matcher(iban).matches()) {
            return null;
        }
        Integer laenge = LAENGE_JE_LAND.get(iban.substring(0, 2));
        if (laenge == null || laenge != iban.length()) {
            return null;
        }
        String umgestellt = iban.substring(4) + iban.substring(0, 4);
        return Mod97.rest(umgestellt) == 1 ? iban : null;
    }
}
