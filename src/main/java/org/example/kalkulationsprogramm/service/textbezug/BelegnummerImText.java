package org.example.kalkulationsprogramm.service.textbezug;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;

/**
 * Sucht im sichtbaren Text einer Rechnung nach den Nummern anderer Belege („Ursprünglicher Auftrag
 * AU-2026-1234“). Reine Klasse ohne Spring und Datenbank.
 *
 * <p>Es zählt nur die <b>ganze</b> Nummer: „AU-12345“ steht nicht in „AU-12345-01“ und „12345“ weder in
 * „99-12345“ noch im Betrag „12345,67“. Groß-/Kleinschreibung und Trennzeichen dürfen abweichen
 * ({@link Suchmuster}), aber nie über einen Zeilenumbruch hinweg. Eine Fundstelle zählt nicht, wenn die
 * Beschriftung davor etwas anderes meint ({@link NummernBeschriftung}); steht die Nummer noch an einer
 * unverdächtigen Stelle, zählt diese. Reine Zahlen bis {@value #MAX_ZIFFERN_KURZ} Ziffern zählen nur
 * hinter „Auftrag“, „Lieferschein“ und Ähnlichem ({@link AuftragsBeschriftung}). Nummern mit weniger als {@value #MIN_ZIFFERN} Ziffern und
 * Datumsangaben sind nicht trennscharf und werden nie gefunden.
 */
public final class BelegnummerImText {

    static final int MIN_ZIFFERN = 5;
    static final int MAX_ZIFFERN_KURZ = 7;
    /** Rund 500 eng bedruckte Seiten – mehr Text wird nicht durchsucht. */
    static final int MAX_TEXT = 2_000_000;
    private static final int MIN_ZIFFERN_VOR_KOMMA = 4;
    private static final int MAX_LEERZEICHEN = 3;
    /** Länge von „01.07.2026“. */
    private static final int MAX_DATUM = 10;

    private static final Pattern DATUM_ANFANG = Pattern.compile("\\d{1,2}\\.\\d{1,2}\\.(?:\\d{4}|\\d{2})(?!\\d)");
    private static final Pattern DATUM_ENDE = Pattern.compile("(?<!\\d)\\d{1,2}\\.\\d{1,2}\\.(?:\\d{4}|\\d{2})$");
    /** „12/2026“ und „2026-12“ sind ein Monat, keine Belegnummer. */
    private static final Pattern MONAT = Pattern.compile(
            "(?:0?[1-9]|1[0-2])[^\\p{L}\\d]{1,3}20\\d{2}|20\\d{2}[^\\p{L}\\d]{1,3}(?:0?[1-9]|1[0-2])");

    private record Stelle(int von, int bis) {
    }

    private final String text;
    /** Hier steht die eigene Rechnungsnummer – sie nennt nie einen anderen Beleg. */
    private final List<Stelle> eigeneNummer;

    /**
     * @param text          Text der Rechnung, Zeilen getrennt; {@code null} = leer
     * @param eigeneNummer  Nummer der Rechnung selbst, darf fehlen
     */
    public BelegnummerImText(String text, String eigeneNummer) {
        String roh = text == null ? "" : text;
        this.text = (roh.length() > MAX_TEXT ? roh.substring(0, MAX_TEXT) : roh).toLowerCase(Locale.ROOT);
        this.eigeneNummer = stellen(Suchmuster.von(eigeneNummer));
    }

    /** Nur Buchstaben und Ziffern, klein; leer bei {@code null}. */
    public static String normalisiert(String nummer) {
        if (nummer == null) {
            return "";
        }
        StringBuilder ergebnis = new StringBuilder(nummer.length());
        nummer.toLowerCase(Locale.ROOT).chars().filter(Character::isLetterOrDigit)
                .forEach(c -> ergebnis.append((char) c));
        return ergebnis.toString();
    }

    /** Steht diese Belegnummer als ganze Nummer an mindestens einer unverdächtigen Stelle im Text? */
    public boolean nennt(String nummer) {
        if (text.isEmpty() || !istTrennscharf(nummer)) {
            return false;
        }
        boolean brauchtBeschriftung = istKurzeReineZahl(nummer);
        for (Stelle stelle : stellen(Suchmuster.von(nummer))) {
            boolean eigene = eigeneNummer.stream().anyMatch(e -> stelle.von() < e.bis() && e.von() < stelle.bis());
            if (!eigene && !istGeldbetrag(stelle) && !NummernBeschriftung.meintAndereNummer(text, stelle.von())
                    && (!(brauchtBeschriftung || schraegstrichAmRand(stelle))
                            || AuftragsBeschriftung.stehtVor(text, stelle.von(), stelle.bis()))) {
                return true;
            }
        }
        return false;
    }

    /** „70001“ kann auch Postleitzahl, Menge oder Artikel sein und zählt nur hinter „Auftrag“ und Ähnlichem. */
    private static boolean istKurzeReineZahl(String nummer) {
        String zeichen = normalisiert(nummer);
        return zeichen.length() <= MAX_ZIFFERN_KURZ && zeichen.chars().allMatch(Character::isDigit);
    }

    /** Lang genug und keine Datumsangabe – nur solche Nummern werden gesucht. */
    static boolean istTrennscharf(String nummer) {
        if (nummer == null || nummer.length() > Suchmuster.MAX_NUMMER || MONAT.matcher(nummer.trim()).matches()) {
            return false;
        }
        return LieferantDokumentAbgleich.ohneDatum(nummer).chars().filter(Character::isDigit).count() >= MIN_ZIFFERN;
    }

    private List<Stelle> stellen(Suchmuster muster) {
        List<Stelle> stellen = new ArrayList<>();
        if (muster == null) {
            return stellen;
        }
        int start = text.indexOf(muster.erstesZeichen());
        while (start >= 0) {
            if (beginntHier(start)) {
                int ende = muster.ende(text, start);
                if (ende >= 0 && endetHier(ende)) {
                    stellen.add(new Stelle(start, ende));
                }
            }
            start = text.indexOf(muster.erstesZeichen(), start + 1);
        }
        return stellen;
    }

    /** Gehört das Zeichen davor nicht mehr zur Nummer? */
    private boolean beginntHier(int start) {
        if (start == 0) {
            return true;
        }
        char davor = text.charAt(start - 1);
        if (Character.isLetterOrDigit(davor)) {
            return false;
        }
        if (davor == ',') {
            // „70001,70002“ ist eine Aufzählung, „1,23456“ eine Zahl
            return !ziffer(start - 2) || buchstabe(start) || ziffernVor(start - 1) >= MIN_ZIFFERN_VOR_KOMMA;
        }
        if (Suchmuster.istVerbinder(davor) && buchstabeOderZiffer(start - 2)) {
            return davor == '.' ? endetMitNr(start - 1)
                    : endetMitDatum(start - 1) || gleichLangeZahlDavor(start);
        }
        // „99 - 12345“: Ziffern vor einem Bindestrich mit Leerzeichen gehören dazu
        int i = zurueckUeberLeerzeichen(start);
        if (i > 0 && text.charAt(i - 1) != '.' && Suchmuster.istVerbinder(text.charAt(i - 1))) {
            int vorher = zurueckUeberLeerzeichen(i - 1);
            return !ziffer(vorher - 1) || endetMitDatum(vorher) || gleichLangeZahlDavor(start);
        }
        return true;
    }

    /** Gehört das Zeichen danach nicht mehr zur Nummer? */
    private boolean endetHier(int ende) {
        if (ende >= text.length()) {
            return true;
        }
        char danach = text.charAt(ende);
        if (Character.isLetterOrDigit(danach)) {
            return false;
        }
        if (danach == ',') {
            int nachKomma = ziffernAb(ende + 1);
            return nachKomma > 2 || (nachKomma == 0 && !text.startsWith("-", ende + 1)
                    && !text.startsWith("\u2013", ende + 1));
        }
        if (Suchmuster.istVerbinder(danach) && buchstabeOderZiffer(ende + 1)) {
            return danach != '.' && (beginntMitDatum(ende + 1) || gleichLangeZahlDahinter(ende));
        }
        int i = vorUeberLeerzeichen(ende);
        if (i < text.length() && text.charAt(i) != '.' && Suchmuster.istVerbinder(text.charAt(i))) {
            int weiter = vorUeberLeerzeichen(i + 1);
            return !ziffer(weiter) || beginntMitDatum(weiter) || gleichLangeZahlDahinter(ende);
        }
        return true;
    }

    /**
     * „70001/70002“: Zwei gleich lange Zahlen ab {@value #MIN_ZIFFERN} Ziffern können eine Aufzählung sein.
     * Ob sie es sind, entscheidet die Beschriftung davor ({@link #schraegstrichAmRand}).
     */
    private boolean gleichLangeZahlDavor(int start) {
        int strich = zurueckUeberLeerzeichen(start) - 1;
        if (strich < 0 || text.charAt(strich) != '/') {
            return false;
        }
        int ende = zurueckUeberLeerzeichen(strich);
        int laenge = ziffernVor(ende);
        int davor = ende - laenge - 1;
        return laenge >= MIN_ZIFFERN && laenge == ziffernAb(start) && !buchstabe(davor)
                && (davor < 0 || text.charAt(davor) == '/' || !Suchmuster.istVerbinder(text.charAt(davor)));
    }

    private boolean gleichLangeZahlDahinter(int ende) {
        int strich = vorUeberLeerzeichen(ende);
        if (strich >= text.length() || text.charAt(strich) != '/') {
            return false;
        }
        int start = vorUeberLeerzeichen(strich + 1);
        int laenge = ziffernAb(start);
        int danach = start + laenge;
        return laenge >= MIN_ZIFFERN && laenge == ziffernVor(ende) && !buchstabe(danach)
                && (danach >= text.length() || text.charAt(danach) == '/'
                        || !Suchmuster.istVerbinder(text.charAt(danach)) || !buchstabeOderZiffer(danach + 1));
    }

    private boolean schraegstrichAmRand(Stelle stelle) {
        return gleichLangeZahlDavor(stelle.von()) || gleichLangeZahlDahinter(stelle.bis());
    }

    private boolean istGeldbetrag(Stelle stelle) {
        int danach = vorUeberLeerzeichen(stelle.bis());
        int davor = zurueckUeberLeerzeichen(stelle.von());
        return text.startsWith("€", danach) || (text.startsWith("eur", danach) && !buchstabeOderZiffer(danach + 3))
                || text.startsWith("€", davor - 1)
                || (text.startsWith("eur", davor - 3) && !buchstabeOderZiffer(davor - 4));
    }

    /** „Auftrag-Nr.12345“: Der Punkt gehört zur Abkürzung, nicht zur Nummer. */
    private boolean endetMitNr(int punkt) {
        return (text.startsWith("nr", punkt - 2) || text.startsWith("no", punkt - 2)) && !buchstabe(punkt - 3);
    }

    private boolean beginntMitDatum(int pos) {
        return DATUM_ANFANG.matcher(text).region(pos, text.length()).lookingAt();
    }

    private boolean endetMitDatum(int ende) {
        // Ein Zeichen mehr, damit das Lookbehind eine längere Ziffernfolge erkennt
        return DATUM_ENDE.matcher(text.substring(Math.max(0, ende - MAX_DATUM - 1), ende)).find();
    }

    private int zurueckUeberLeerzeichen(int pos) {
        int i = pos;
        while (i > 0 && pos - i < MAX_LEERZEICHEN && Suchmuster.istLeerzeichen(text.charAt(i - 1))) {
            i--;
        }
        return i;
    }

    private int vorUeberLeerzeichen(int pos) {
        int i = pos;
        while (i < text.length() && i - pos < MAX_LEERZEICHEN && Suchmuster.istLeerzeichen(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private int ziffernAb(int pos) {
        int i = pos;
        while (ziffer(i)) {
            i++;
        }
        return i - pos;
    }

    private int ziffernVor(int ende) {
        int i = ende;
        while (ziffer(i - 1)) {
            i--;
        }
        return ende - i;
    }

    private boolean ziffer(int pos) {
        return pos >= 0 && pos < text.length() && Character.isDigit(text.charAt(pos));
    }

    private boolean buchstabe(int pos) {
        return pos >= 0 && pos < text.length() && Character.isLetter(text.charAt(pos));
    }

    private boolean buchstabeOderZiffer(int pos) {
        return ziffer(pos) || buchstabe(pos);
    }
}
