package org.example.kalkulationsprogramm.service.zeugnis;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.PositionsSuchtext;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;

/**
 * Was für ein Erzeugnis eine Zeile beschreibt: Form, Maße, Werkstoff und Chargen in vergleichbarer Schreibweise. Fehlt
 * ein eigenes Feld, wird in der Bezeichnung gesucht, denn auf Lieferscheinen steht oft alles in einem Text. Rein.
 *
 * @param form      Erzeugnisform, {@code null} = unbekannt
 * @param masse     z. B. 50 und 5 für „50 x 5 mm“; leer = unbekannt
 * @param werkstoff Name wie „s235jr“ oder Nummer wie „1.4301“, {@code null} = unbekannt
 * @param chargen   leer = unbekannt
 */
record Erzeugnis(Form form, List<BigDecimal> masse, String werkstoff, Set<String> chargen) {

    /** Längere Texte kommen aus keinem Feld der Datenbank. */
    private static final int MAX_TEXT = 500;
    private static final int MAX_MASSE = 6;

    /** Längere Stangen und Tafeln gibt es nicht; ein größerer Wert mit Punkt ist eine Kommazahl. */
    private static final BigDecimal LAENGSTES_MASS = new BigDecimal(18_000);
    /** Breiter ist kein Rohr; was darüber liegt, ist eine Länge. */
    private static final BigDecimal BREITESTES_ROHR = new BigDecimal(500);
    private static final BigDecimal ZWEI = new BigDecimal(2);

    /** Alle Ausdrücke possessiv, die Texte kommen aus fremden Belegen. */
    private static final String ZAHL_TEXT = "\\d++(?:\\.\\d{3}(?!\\d))*+(?:[.,]\\d++)?+";
    private static final Pattern ZAHL = Pattern.compile(ZAHL_TEXT);
    private static final Pattern MASSKETTE = Pattern.compile(ZAHL_TEXT + "(?:x" + ZAHL_TEXT + ")++");
    /** „6.000“: Tausender oder drei Nachkommastellen. */
    private static final Pattern PUNKT_VOR_DREI = Pattern.compile("[1-9]\\d{0,2}+(?:\\.\\d{3})++");
    private static final String STAB = "(?:stahl|stähle|eisen|material|stab|stäbe|stangen|stange|profil)?+(?!\\p{L})";
    private static final Pattern RUND_MASS = Pattern.compile("(?:ø|\\bd\\s?+=|\\bdm\\b\\.?+|" + wort("rd")
            + "\\.?+|(?<!g)rund(?:rohr(?!\\p{L})|" + STAB + "))\\s*+(" + ZAHL_TEXT + ")");
    private static final Pattern PROFIL_MASS = Pattern.compile("\\b(?:hea|heb|hem|ipe|unp|upn|upe|inp)\\s*+(\\d++)");
    private static final Pattern WERKSTOFF_NUMMER = Pattern.compile("\\b1\\.\\d{4}+");
    private static final Pattern WERKSTOFF_NAME = Pattern.compile("\\bs\\s?+\\d{3}+[a-z0-9+]*+");
    private static final Pattern CHARGE_TRENNER = Pattern.compile("[,;/|]|\\bund\\b");
    private static final Pattern NICHT_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]++");

    /** Nur als eigenes Wort, eine Ziffer darf daran hängen: „HEA200“ ja, „heat“ nein. */
    private static String wort(String woerter) {
        return "(?<!\\p{L})(?:" + woerter + ")(?!\\p{L})";
    }

    /**
     * Formen, die auf Zeugnissen und Belegen vorkommen. Die genaueren stehen vor den allgemeinen. Teilwörter zählen
     * nicht: „grundiert“ ist nicht rund, eine Flachkopfschraube kein Flachstahl.
     */
    enum Form {
        RECHTECKROHR("rechteckrohr|rechteckhohlprofil|" + wort("rro|rhp")),
        QUADRATROHR("quadratrohr|vierkantrohr|formrohr|quadrathohlprofil|" + wort("qro|qhp")),
        ROHR("rohr(?:en|es|e|s|profil)?+(?!\\p{L})|hohlprofil|hollow section|" + wort("ro|tubes?|tubing|pipes?")),
        HEA(wort("hea|he\\s?+\\d++\\s?+a")),
        HEB(wort("heb|he\\s?+\\d++\\s?+b")),
        HEM(wort("hem|he\\s?+\\d++\\s?+m")),
        IPE(wort("ipe(?:aa|a|o|v)?+")),
        INP(wort("inp")),
        UPROFIL(wort("upn|unp|upe") + "|(?<!\\p{L})u-?+(?:profil|stahl)"),
        WINKEL("winkel" + STAB + "|(?<!\\p{L})l-?+(?:profil|stahl)|" + wort("angles?")),
        TPROFIL("(?<!\\p{L})t-?+(?:profil|stahl)"),
        FLACH("flach" + STAB + "|" + wort("fl") + "|" + wort("flat") + "(?![\\s-]?+(?:rolled|product))"),
        VIERKANT("vierkant" + STAB + "|(?<!\\p{N})" + wort("4kt|vkt") + "|" + wort("square")
                + "(?!\\s?+(?:met|mm|inch))"),
        SECHSKANT("sechskant" + STAB + "|(?<!\\p{N})" + wort("6kt") + "|" + wort("hexagon")
                + "(?!\\s?+(?:head|socket|nut|bolt|screw))"),
        RUND("(?<!g)rund" + STAB + "|" + wort("rd|round")),
        BLECH("blech(?!schraub|schere|mutter|bearbeit)|" + wort("plates?|tafeln?") + "|(?<!data )" + wort("sheets?")
                + "(?!\\s?+(?:no|nr|\\d++\\s?+(?:of|/)))");

        private final Pattern muster;

        Form(String muster) {
            this.muster = Pattern.compile(muster);
        }

        static Form in(String text) {
            for (Form form : values()) {
                if (form.muster.matcher(text).find()) {
                    return form;
                }
            }
            return null;
        }
    }

    static Erzeugnis von(GespeichertePosition p) {
        String text = normal(p.bezeichnung());
        String abmessung = normal(p.abmessung());
        List<BigDecimal> masse = abmessung.isEmpty() ? List.of() : zahlen(abmessung);
        if (masse.isEmpty()) {
            masse = masseAus(text);
        }
        String werkstoff = werkstoff(normal(p.werkstoff()), true).or(() -> werkstoff(text, false)).orElse(null);
        Form form = Form.in(text);
        return new Erzeugnis(genauer(form == null ? Form.in(abmessung) : form, masse), masse, werkstoff,
                chargen(p.charge()));
    }

    /** „Rohr 60x60x5“ und „Vierkantrohr 60x40x3“: Erst die Maße sagen, ob es quadratisch oder rechteckig ist. */
    private static Form genauer(Form form, List<BigDecimal> masse) {
        if (form != Form.ROHR && form != Form.QUADRATROHR || masse.size() < 2) {
            return form;
        }
        BigDecimal erste = masse.get(0);
        BigDecimal zweite = masse.get(1);
        // Eine Wand ist höchstens halb so dick wie das Rohr breit, sonst ist die zweite Zahl eine Kante.
        boolean eckig = zweite.compareTo(BREITESTES_ROHR) < 0 && (zweite.multiply(ZWEI).compareTo(erste) >= 0
                || masse.size() > 2 && masse.get(2).multiply(ZWEI).compareTo(zweite) <= 0);
        if (!eckig) {
            return form;
        }
        return erste.equals(zweite) ? Form.QUADRATROHR : Form.RECHTECKROHR;
    }

    private static String normal(String text) {
        if (text == null) {
            return "";
        }
        String kurz = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
        String normal = PositionsSuchtext.normalisiere(kurz);
        return normal == null ? "" : normal.toLowerCase(Locale.ROOT);
    }

    private static List<BigDecimal> masseAus(String text) {
        Matcher kette = MASSKETTE.matcher(text);
        if (kette.find()) {
            return zahlen(kette.group());
        }
        for (Pattern muster : List.of(PROFIL_MASS, RUND_MASS)) {
            Matcher m = muster.matcher(text);
            if (m.find()) {
                return zahlen(m.group(1));
            }
        }
        return List.of();
    }

    private static List<BigDecimal> zahlen(String text) {
        List<String> zahlen = ZAHL.matcher(text).results().limit(MAX_MASSE).map(MatchResult::group).toList();
        boolean tausender = punktTrenntTausender(zahlen);
        return zahlen.stream().map(z -> zahl(z, tausender).stripTrailingZeros()).toList();
    }

    /**
     * „50x5x6.000“ sind 6000, „50.000x5.000“ sind 50 und 5: Haben alle Zahlen drei Stellen hinter dem Punkt oder
     * käme ein unmögliches Maß heraus, sind es Nachkommastellen.
     */
    private static boolean punktTrenntTausender(List<String> zahlen) {
        List<String> fraglich = zahlen.stream().filter(z -> PUNKT_VOR_DREI.matcher(z).matches()).toList();
        return fraglich.size() < zahlen.size()
                && fraglich.stream().allMatch(z -> ohnePunkte(z).compareTo(LAENGSTES_MASS) <= 0);
    }

    private static BigDecimal zahl(String text, boolean tausender) {
        if (text.indexOf(',') >= 0) {
            return new BigDecimal(text.replace(".", "").replace(',', '.'));
        }
        boolean mehrerePunkte = text.indexOf('.') != text.lastIndexOf('.');
        return mehrerePunkte || tausender && PUNKT_VOR_DREI.matcher(text).matches() ? ohnePunkte(text)
                : new BigDecimal(text);
    }

    private static BigDecimal ohnePunkte(String text) {
        return new BigDecimal(text.replace(".", ""));
    }

    /** Die Nummer zählt vor dem Namen: „1.4301 / X5CrNi18-10“ ist 1.4301. */
    private static Optional<String> werkstoff(String text, boolean eigenesFeld) {
        Matcher nummer = WERKSTOFF_NUMMER.matcher(text);
        if (nummer.find()) {
            return Optional.of(nummer.group());
        }
        Matcher name = WERKSTOFF_NAME.matcher(text);
        if (name.find()) {
            return Optional.of(name.group().replace(" ", "") + (eigenesFeld ? rest(text, name.end()) : ""));
        }
        String ganz = NICHT_ALNUM.matcher(text).replaceAll("");
        return eigenesFeld && !ganz.isEmpty() ? Optional.of(ganz) : Optional.empty();
    }

    /** „s 235 jr“: Der Zusatz steht im eigenen Feld manchmal mit Abstand dahinter. */
    private static String rest(String text, int ab) {
        return text.startsWith(" j", ab) ? NICHT_ALNUM.matcher(text.substring(ab)).replaceAll("") : "";
    }

    boolean istWerkstoffnummer() {
        return werkstoff != null && werkstoff.startsWith("1.");
    }

    /** Alle Chargen im Feld; „123/456“ kann auch eine einzige sein, deshalb zählt der ganze Text mit. */
    private static Set<String> chargen(String feld) {
        Set<String> chargen = new HashSet<>();
        if (feld == null || feld.length() > MAX_TEXT) {
            return chargen;
        }
        nimmAuf(chargen, feld);
        for (String teil : CHARGE_TRENNER.split(feld)) {
            nimmAuf(chargen, teil);
        }
        return chargen;
    }

    private static void nimmAuf(Set<String> chargen, String text) {
        String charge = PositionsSuchtext.charge(text);
        if (charge != null) {
            chargen.add(charge);
        }
    }
}
