package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabe.Art;
import org.example.kalkulationsprogramm.util.KontaktMuster;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Das Verzeichnis einer Anfrage: echter Wert gegen Beispielwert und zurück. Die KI bekommt nur die Beispielwerte; Vorschau
 * und Mail zeigen wieder die echten.
 *
 * <ul>
 *   <li>Ein Durchgang über den Text, längste Werte zuerst, nur ganze Wörter: Es gibt keine Kettenersetzung.</li>
 *   <li>Vor- und Nachname werden einzeln ersetzt und passen so in jeder Kombination; ein Genitiv-s bleibt erhalten.</li>
 *   <li>Alltagswörter wie „Klein“ und Kleingeschriebenes werden nur ersetzt, wenn sie erkennbar als Name stehen.</li>
 *   <li>Zurück kommt die Schreibweise, die in der Mail stand, nicht die aus den Stammdaten.</li>
 *   <li>Im HTML zählt der zusammenhängende Text ({@link HtmlText}); ein Wert wird nie als HTML eingesetzt.</li>
 *   <li>{@link Restsuche} findet auch ganz anders gegliederte Werte. Ein ungewöhnliches Zeichen lässt nie die Anfrage scheitern.</li>
 * </ul>
 *
 * Lebt nur während der Anfrage und wird nie geloggt.
 */
public final class Pseudonyme {

    private record Eintrag(Angabe angabe, String beispiel) {
    }

    /** Ein echter Wert im Text. {@code rest}: ungewohnt gegliedert, nur von der {@link Restsuche} gefunden. */
    private record Stelle(Eintrag eintrag, String wert, Fund fund, boolean rest) {
    }

    private static final int GROSS_KLEIN_EGAL = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String GENITIV = "(?<s>['’]?s|(?<=[sßxzSẞXZ])['’](?!\\p{L}))?+";
    private static final Pattern STRASSE = Pattern.compile("stra(?:ß|ss)e|str\\.", GROSS_KLEIN_EGAL);
    private static final String STRASSE_ODER_STR = "(?>stra(?>ß|ss)e|str\\.?)";
    private static final Pattern NICHT_WORT = Pattern.compile("[^\\p{L}\\p{N}]++");
    private static final Pattern NAME_DAVOR = Pattern.compile("(?:(?<!\\p{L})(?:Herrn?|Frau|Hr\\.|Fr\\.|Familie|Fam\\.|Firma|Dr\\.|Hallo|Hi|Hey|Moin|Servus|Guten[ ](?:Tag|Morgen|Abend)|geehrte[rs]?|Liebe[rs]?"
            + "|LG|VG|MfG|Grüße|Grüßen|Gruß)|\\d{5})[,.!]?[ \\u00A0\\n]{1,2}$", GROSS_KLEIN_EGAL);
    private static final Pattern WORT_DAVOR = Pattern.compile("([\\p{L}'’-]{3,40}+)[ \\u00A0]$");
    private static final Pattern WORT_DANACH = Pattern.compile("^,?[ \\u00A0]([\\p{L}'’-]{3,40}+)");
    private static final Pattern ZEILENENDE = Pattern.compile("^[,!]?\\h*+(?:\\R|$)");
    private static final Pattern ZEILENUMBRUCH = Pattern.compile("\\h*+\\R\\s*+");
    private static final List<Art> SCHLUESSELARTEN = List.of(Art.LINK, Art.MAIL, Art.NUMMER, Art.TELEFON, Art.NAME);
    private static final int UMFELD = 45;

    private final Map<String, Eintrag> nachEcht = new HashMap<>();
    private final Map<String, Eintrag> nachBeispiel = new HashMap<>();
    /** Schreibweise in der Mail; fehlt sie, gilt die der Angabe. */
    private final Map<Eintrag, String> schreibweisen = new HashMap<>();
    private final Set<Angabe> angaben;
    private final Pattern echte;
    private final Pattern beispiele;
    private final String quelle;

    /**
     * @param bekannt Werte aus den Stammdaten; nur die in den Texten vorkommenden zählen
     * @param alle    alle Texte (Klartext), die an die KI gehen, der eigene des Nutzers zuerst; ein Fund in einem gilt für alle
     * @param links   Linkadressen der Texte
     */
    public static Pseudonyme fuer(Angabensammler bekannt, List<String> alle, List<String> links) {
        List<String> texte = alle.stream().map(KontaktMuster::zusammengesetzt).toList();
        String alleTexte = String.join("\n\n", texte);
        String quelle = alleTexte + "\n" + String.join("\n", links);
        String schluesselText = Angabe.schluessel(quelle);
        Angabensammler funde = new Angabensammler();
        funde.uebernimm(bekannt, a -> a.art() == Art.MAIL || schluesselText.contains(a.schluessel()));
        links.forEach(funde::link);
        for (int i = 0; i < texte.size(); i++) {
            Angabensuche.suche(texte.get(i), funde);
            Namenssuche.suche(texte.get(i), i == 0, funde);
        }
        Namenssuche.ausMailadressen(alleTexte, funde);
        return new Pseudonyme(funde, quelle);
    }

    private Pseudonyme(Angabensammler funde, String quelle) {
        this.quelle = quelle.toLowerCase(Locale.ROOT);
        Beispielwerte vergabe = new Beispielwerte(this::stehtImOriginal);
        Set<String> echteMuster = new HashSet<>();
        for (Angabe angabe : funde.angaben()) {
            // Gleicher Wert anders geschrieben: gleicher Beispielwert, aber auch diese Schreibweise wird gesucht.
            echteMuster.add(muster(angabe.art(), angabe.echt()));
            nachEcht.computeIfAbsent(Angabe.schluessel(angabe.art(), angabe.echt()),
                    s -> new Eintrag(angabe, vergabe.fuer(angabe, angabe.vorname() ? funde.geschlecht(angabe) : null)));
        }
        this.angaben = nachEcht.values().stream().map(Eintrag::angabe).collect(Collectors.toSet());
        nachEcht.values().forEach(e -> nachBeispiel.put(Angabe.schluessel(e.beispiel()), e));
        this.echte = alternativen(echteMuster);
        this.beispiele = alternativen(nachEcht.values().stream().map(e -> muster(e.angabe().art(), e.beispiel())).collect(Collectors.toSet()));
        merkeSchreibweisen(quelle);
    }

    public String maskiere(String text) {
        String zusammengesetzt = KontaktMuster.zusammengesetzt(text);
        return Fund.ersetze(zusammengesetzt, echteIn(zusammengesetzt));
    }

    public String echt(String text) {
        return Fund.ersetze(text, beispieleIn(text));
    }

    /** Ersetzt in Text und Linkadressen unter {@code wurzel}. */
    public void maskiere(Element wurzel) {
        HtmlText.ersetze(wurzel, this::echteIn);
        links(wurzel, this::maskiere);
    }

    public void echt(Element wurzel) {
        HtmlText.ersetze(wurzel, this::beispieleIn);
        links(wurzel, this::echt);
    }

    /** Letzter Blick auf die fertige Nachricht an die KI: Was von den bekannten Werten noch darin steht, wird jetzt ersetzt. */
    public String schlusspruefung(String prompt) {
        return maskiere(prompt);
    }

    /** {@code true}, wenn die KI einen Beispielwert erfunden hat, zu dem es keinen echten gibt. */
    public boolean hatFremdeBeispielwerte(String maskiert) {
        String rest = beispiele == null ? maskiert : beispiele.matcher(maskiert).replaceAll(" ");
        return Beispielwerte.ERKENNBAR.matcher(rest).results()
                .anyMatch(treffer -> !quelle.contains(treffer.group().toLowerCase(Locale.ROOT)));
    }

    /** {@code true}, wenn eine ausgetauschte Angabe aus {@code vorher} in {@code nachher} fehlt; bei Personen reicht ein Namensteil. */
    public boolean fehlt(String vorher, String nachher) {
        List<Angabe> da = angabenIn(nachher);
        return angabenIn(vorher).stream().anyMatch(gesucht -> da.stream().noneMatch(vorhanden -> vorhanden.equals(gesucht)
                || gesucht.art() == Art.NAME && vorhanden.art() == Art.NAME && vorhanden.gruppe() == gesucht.gruppe()));
    }

    private List<Angabe> angabenIn(String maskiert) {
        if (beispiele == null) {
            return List.of();
        }
        return beispiele.matcher(maskiert).results().flatMap(t -> eintragZu(t.group(1)).stream()).map(Eintrag::angabe).toList();
    }

    private static void links(Element wurzel, UnaryOperator<String> ersatz) {
        for (Element link : wurzel.select("a[href]")) {
            link.attr("href", ersatz.apply(link.attr("href")));
        }
    }

    private List<Fund> echteIn(String text) {
        return stellen(text).stream().map(Stelle::fund).toList();
    }

    /** Alle echten Werte in Textreihenfolge; überschneiden sich zwei, zählt der längere („Stahlwerk-Nordheim“ vor „Nordheim“). */
    private List<Stelle> stellen(String text) {
        List<Stelle> alle = new ArrayList<>();
        Matcher treffer = echte == null ? null : echte.matcher(text);
        while (treffer != null && treffer.find()) {
            Eintrag eintrag = eintragFuer(treffer.group("wert"));
            if (eintrag != null && alsNameGemeint(eintrag.angabe(), text, treffer)) {
                alle.add(new Stelle(eintrag, treffer.group("wert"), fund(text, treffer, eintrag, eintrag.beispiel()), false));
            }
        }
        for (Restsuche.Rest rest : Restsuche.suche(text, angaben)) {
            Eintrag eintrag = nachEcht.get(Angabe.schluessel(rest.angabe().art(), rest.angabe().echt()));
            alle.add(new Stelle(eintrag, text.substring(rest.start(), rest.ende()), new Fund(rest.start(), rest.ende(), eintrag.beispiel()), true));
        }
        alle.sort(Comparator.comparingInt((Stelle s) -> s.fund().start() - s.fund().ende()).thenComparing(Stelle::rest));
        TreeMap<Integer, Stelle> frei = new TreeMap<>();
        for (Stelle stelle : alle) {
            Map.Entry<Integer, Stelle> davor = frei.lowerEntry(stelle.fund().ende());
            if (davor == null || davor.getValue().fund().ende() <= stelle.fund().start()) {
                frei.put(stelle.fund().start(), stelle);
            }
        }
        return List.copyOf(frei.values());
    }

    private List<Fund> beispieleIn(String text) {
        List<Fund> funde = new ArrayList<>();
        if (beispiele != null) {
            Matcher treffer = beispiele.matcher(text);
            while (treffer.find()) {
                eintragZu(treffer.group("wert"))
                        .ifPresent(e -> funde.add(fund(text, treffer, e, schreibweisen.getOrDefault(e, e.angabe().echt()))));
            }
        }
        return funde;
    }

    /** Ein Apostroph hinter dem Namen gehört nicht dazu, wenn davor auch einer steht: „der Kunde 'Hans'“. */
    private static Fund fund(String text, Matcher treffer, Eintrag eintrag, String neu) {
        String endung = treffer.group("s");
        boolean inAnfuehrung = endung != null && endung.length() == 1 && !endung.equalsIgnoreCase("s")
                && treffer.start() > 0 && "'’‘‚".indexOf(text.charAt(treffer.start() - 1)) >= 0;
        return inAnfuehrung ? new Fund(treffer.start(), treffer.start("s"), neu)
                : new Fund(treffer.start(), treffer.end(), neu + genitiv(eintrag.angabe().art(), endung, neu));
    }

    /** Kleingeschriebene Namen kommen groß zurück („hallo max“ ist nur schnell getippt), alles andere genau wie zuerst geschrieben. */
    private void merkeSchreibweisen(String text) {
        List<Stelle> stellen = stellen(text);
        for (boolean rest : new boolean[] {false, true}) {
            for (Stelle stelle : stellen) {
                boolean kleinerName = stelle.eintrag().angabe().art().beugbar && stelle.wert().equals(stelle.wert().toLowerCase(Locale.ROOT));
                if (stelle.rest() == rest && !kleinerName) {
                    schreibweisen.putIfAbsent(stelle.eintrag(), ZEILENUMBRUCH.matcher(stelle.wert()).replaceAll(" "));
                }
            }
        }
    }

    /** Erst über die Schlüssel, vom genauesten zum gröbsten; sonst über das Muster, das den Treffer geliefert haben muss. */
    private Eintrag eintragFuer(String gefunden) {
        for (Art art : SCHLUESSELARTEN) {
            Eintrag eintrag = nachEcht.get(Angabe.schluessel(art, gefunden));
            if (eintrag != null) {
                return eintrag;
            }
        }
        return nachEcht.values().stream().filter(e -> passt(e.angabe().art(), e.angabe().echt(), gefunden)).findFirst().orElse(null);
    }

    private Optional<Eintrag> eintragZu(String beispiel) {
        Eintrag eintrag = nachBeispiel.get(Angabe.schluessel(beispiel));
        return eintrag != null ? Optional.of(eintrag)
                : nachEcht.values().stream().filter(e -> passt(e.angabe().art(), e.beispiel(), beispiel)).findFirst();
    }

    private static boolean passt(Art art, String wert, String gefunden) {
        return Pattern.compile(muster(art, wert), GROSS_KLEIN_EGAL).matcher(gefunden).matches();
    }

    private static String genitiv(Art art, String endung, String neu) {
        if (endung == null || !art.beugbar) {
            return endung == null ? "" : endung;
        }
        char letzter = Character.toLowerCase(neu.charAt(neu.length() - 1));
        return "sßxz".indexOf(letzter) >= 0 ? "’" : "s";
    }

    private boolean alsNameGemeint(Angabe angabe, String text, Matcher treffer) {
        boolean einzelnesWort = angabe.art() == Art.NAME || angabe.art() == Art.ORT
                || angabe.art() == Art.FIRMA && !KontaktMuster.LEERRAUM.matcher(angabe.echt()).find();
        boolean klein = Character.isLowerCase(treffer.group("wert").codePointAt(0));
        if (!einzelnesWort || !klein && !Wortlisten.auchAlltagswort(angabe.echt())) {
            return true;
        }
        String davor = text.substring(Math.max(0, treffer.start() - UMFELD), treffer.start());
        String danach = text.substring(treffer.end(), Math.min(text.length(), treffer.end() + UMFELD));
        boolean alleinInZeile = !klein && (davor.isBlank() || davor.endsWith("\n")) && ZEILENENDE.matcher(danach).lookingAt();
        return alleinInZeile || NAME_DAVOR.matcher(davor).find() || istName(WORT_DAVOR.matcher(davor)) || istName(WORT_DANACH.matcher(danach));
    }

    private boolean istName(Matcher nachbarwort) {
        if (!nachbarwort.find()) {
            return false;
        }
        Eintrag eintrag = nachEcht.get(Angabe.schluessel(Art.NAME, nachbarwort.group(1)));
        return eintrag != null && eintrag.angabe().art() == Art.NAME && !Wortlisten.auchAlltagswort(eintrag.angabe().echt());
    }

    private boolean stehtImOriginal(String kandidat) {
        return Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(kandidat.toLowerCase(Locale.ROOT)) + "(?:['’]?s)?(?![\\p{L}\\p{N}])")
                .matcher(quelle).find();
    }

    private static Pattern alternativen(Set<String> muster) {
        if (muster.isEmpty()) {
            return null;
        }
        String alle = muster.stream().sorted(Comparator.comparingInt(String::length).reversed()).collect(Collectors.joining("|"));
        return Pattern.compile("(?<![\\p{L}\\p{N}_])(?<wert>" + alle + ")" + GENITIV + "(?![\\p{L}\\p{N}_])", GROSS_KLEIN_EGAL);
    }

    private static String muster(Art art, String wert) {
        if (art == Art.LINK) {
            return "(?-iu:" + Pattern.quote(wert) + ")";
        }
        if (art == Art.MAIL) {
            return Pattern.quote(wert);
        }
        if (art.freiGegliedert()) {
            String zeichen = NICHT_WORT.matcher(wert).replaceAll("");
            return (wert.startsWith("+") ? "\\+" : "") + zeichen.chars().mapToObj(Character::toString)
                    .collect(Collectors.joining("[\\s\\u00A0()/.\\u2010-\\u2015-]{0,3}+"));
        }
        if (art == Art.STRASSE) {
            List<String> teile = new ArrayList<>();
            for (String teil : STRASSE.split(wert, -1)) {
                teile.add(KontaktMuster.tolerant(teil));
            }
            String muster = String.join(STRASSE_ODER_STR + "\\s*+", teile);
            // Ohne Hausnummer gehört der Leerraum dahinter nicht mehr dazu.
            return teile.getLast().isEmpty() ? muster.substring(0, muster.length() - "\\s*+".length()) : muster;
        }
        return KontaktMuster.tolerant(wert);
    }
}
