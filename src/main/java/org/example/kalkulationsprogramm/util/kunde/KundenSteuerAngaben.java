package org.example.kalkulationsprogramm.util.kunde;

import java.util.Locale;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Die eine Stelle für Kundenart, USt-IdNr. und Leitweg-ID: lesen, normalisieren, prüfen und je
 * Kundenart am Kunden übernehmen. Rein, ohne Spring und Datenbank. Das Gegenstück im PC-Frontend
 * ist {@code react-pc-frontend/src/lib/kundenSteuerAngaben.ts}; der Verkäufer-Check der E-Rechnung
 * ({@code ZugferdErstellService}) nutzt dieselbe USt-IdNr.-Prüfung.
 *
 * <ul>
 * <li><b>USt-IdNr.</b>: Leerraum weg, groß; zwei Buchstaben Länderkürzel plus 2–12 Buchstaben/Ziffern,
 * bei DE genau neun Ziffern.</li>
 * <li><b>Leitweg-ID</b>: Grobadressierung (2–12 Ziffern), optional Feinadressierung (1–30
 * Buchstaben/Ziffern), zwei Prüfziffern, getrennt durch Bindestriche. Prüfziffer nach ISO/IEC 7064
 * Mod 97-10 über alle Zeichen ohne Bindestriche, Buchstaben wie bei der IBAN (A = 10 … Z = 35);
 * gültig, wenn der Rest 1 ist.</li>
 * <li><b>Je Art</b>: Privat → keine Steuerangaben; Firma → nur USt-IdNr.; öffentlich → beides.</li>
 * </ul>
 */
public final class KundenSteuerAngaben {

    public static final String MELDUNG_KUNDENART =
            "Bitte wähle, ob es ein Privatkunde, eine Firma oder ein öffentlicher Auftraggeber ist.";
    public static final String MELDUNG_UST_ID_NR =
            "Die USt-IdNr. stimmt nicht. Sie beginnt mit dem Länderkürzel, z. B. DE123456789.";
    public static final String MELDUNG_LEITWEG_ID =
            "Die Leitweg-ID stimmt nicht. Sie steht im Auftrag der Behörde, z. B. 04011000-1234512345-06.";

    /** Längste mögliche Leitweg-ID: 12 + 1 + 30 + 1 + 2 Zeichen. */
    public static final int LEITWEG_ID_MAX_LAENGE = 46;
    private static final int UST_ID_NR_MAX_LAENGE = 14;

    private static final Pattern UST_ID_NR = Pattern.compile("^[A-Z]{2}[A-Z0-9]{2,12}+$");
    private static final Pattern UST_ID_NR_DE = Pattern.compile("^DE\\d{9}$");
    private static final Pattern LEITWEG_ID = Pattern.compile("^\\d{2,12}+(?:-[A-Z0-9]{1,30}+)?-\\d{2}$");
    private static final Pattern LEERRAUM = Pattern.compile("\\s++");

    private KundenSteuerAngaben() {
    }

    /** Kundenart aus der Eingabe; leer → {@code null} (keine Angabe), unbekannt → Eingabefehler. */
    public static KundenArt kundenart(String eingabe) {
        if (eingabe == null || eingabe.isBlank()) {
            return null;
        }
        KundenArt art = KundenArt.ausText(eingabe);
        if (art == null) {
            throw new UngueltigeEingabeException(MELDUNG_KUNDENART);
        }
        return art;
    }

    /** Normalisierte, geprüfte USt-IdNr.; leer → {@code null}, falsches Format → Eingabefehler. */
    public static String ustIdNr(String eingabe) {
        String wert = normalisiereUstIdNr(eingabe);
        if (wert != null && !istGueltigeUstIdNr(wert)) {
            throw new UngueltigeEingabeException(MELDUNG_UST_ID_NR);
        }
        return wert;
    }

    /** Leerraum weg, groß geschrieben; leer → {@code null}. Prüft nichts. */
    public static String normalisiereUstIdNr(String eingabe) {
        if (eingabe == null || eingabe.isBlank()) {
            return null;
        }
        return LEERRAUM.matcher(eingabe).replaceAll("").toUpperCase(Locale.ROOT);
    }

    /** Prüft eine bereits normalisierte USt-IdNr. */
    public static boolean istGueltigeUstIdNr(String wert) {
        if (wert == null || wert.length() > UST_ID_NR_MAX_LAENGE || !UST_ID_NR.matcher(wert).matches()) {
            return false;
        }
        return !wert.startsWith("DE") || UST_ID_NR_DE.matcher(wert).matches();
    }

    /** Normalisierte, geprüfte Leitweg-ID; leer → {@code null}, falsch → Eingabefehler. */
    public static String leitwegId(String eingabe) {
        if (eingabe == null || eingabe.isBlank()) {
            return null;
        }
        String wert = eingabe.trim().toUpperCase(Locale.ROOT);
        if (!istGueltigeLeitwegId(wert)) {
            throw new UngueltigeEingabeException(MELDUNG_LEITWEG_ID);
        }
        return wert;
    }

    /** Prüft Format und Prüfziffer einer bereits normalisierten Leitweg-ID. */
    public static boolean istGueltigeLeitwegId(String wert) {
        if (wert == null || wert.length() > LEITWEG_ID_MAX_LAENGE || !LEITWEG_ID.matcher(wert).matches()) {
            return false;
        }
        return mod97(wert.replace("-", "")) == 1;
    }

    /**
     * Übernimmt Kundenart und Steuerangaben nach den Regeln je Art. Ohne Kundenart bleibt die
     * bisherige (neue Kunden: Privat). Geprüft wird nur, was je Art stehen bleibt.
     */
    public static void uebernimm(Kunde kunde, String kundenart, String ustIdNr, String leitwegId) {
        KundenArt art = kundenart(kundenart);
        if (art == null) {
            art = kunde.getKundenart() != null ? kunde.getKundenart() : KundenArt.PRIVAT;
        }
        // Erst alles prüfen, dann setzen: ein Eingabefehler lässt den Kunden unverändert.
        String ust = art == KundenArt.PRIVAT ? null : ustIdNr(ustIdNr);
        String leitweg = art == KundenArt.OEFFENTLICH ? leitwegId(leitwegId) : null;
        kunde.setKundenart(art);
        kunde.setUstIdNr(ust);
        kunde.setLeitwegId(leitweg);
    }

    /** Rest nach ISO/IEC 7064 Mod 97-10, Ziffer für Ziffer (keine große Zahl nötig). */
    private static int mod97(String zeichen) {
        int rest = 0;
        for (int i = 0; i < zeichen.length(); i++) {
            char c = zeichen.charAt(i);
            if (c >= '0' && c <= '9') {
                rest = (rest * 10 + (c - '0')) % 97;
            } else {
                rest = (rest * 100 + (c - 'A' + 10)) % 97;
            }
        }
        return rest;
    }
}
