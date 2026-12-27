package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.util.KontaktMuster;

import java.util.Arrays;
import java.util.Set;
import java.util.regex.Pattern;

/** Feste Wortlisten für die Namenserkennung; alles kleingeschrieben. */
public final class Wortlisten {

    /** Name und Alltagswort zugleich („Klein“, „Essen“): ersetzt nur, wenn das Wort im Satz erkennbar als Name steht. */
    private static final Set<String> AUCH_ALLTAGSWORT = Set.of("klein", "gross", "groß", "lang", "lange", "kurz", "weiss", "weiß", "schwarz",
            "braun", "grün", "roth", "rot", "blau", "jung", "alt", "neu", "stein", "berg", "bach", "wald", "feld", "winter", "sommer",
            "herbst", "ernst", "mai", "april", "august", "freitag", "zimmermann", "schlosser", "schreiner", "maurer", "maler", "schmied",
            "tischler", "dachdecker", "glaser", "bauer", "baum", "holz", "stahl", "eisen",
            "nagel", "hammer", "garten", "sohn", "mark", "rosa", "will", "hahn", "scharf",
            "stark", "reich", "gut", "recht", "schön", "kranz", "beil", "kern", "horn", "busch", "essen", "halle", "hof", "singen", "weiden",
            "regen", "kamen", "wenden", "haus", "tor", "bau", "metall", "metallbau", "schlosserei", "büro", "firma", "einkauf", "verkauf",
            "service", "sorge", "ehrlich", "fertig", "fest", "breit", "hoch", "beispiel", "muster", "keller", "frei", "mann", "dach", "wand", "mauer", "zaun", "tür",
            "fenster", "turm", "burg", "brunnen", "brücke", "ring", "stange", "balken", "brett", "nacht", "sonne", "mond", "stern", "sturm",
            "schnee", "frost", "eis", "wind", "kohl", "nuss", "salz", "zucker", "wein", "bier", "brot", "dick", "dünn", "krumm", "gerade", "leicht",
            "schwer", "hart", "weich", "warm", "kalt", "heiß", "kühl", "trocken", "still", "stolz", "treu", "schnell", "langsam", "gerecht", "sand",
            "kies", "lehm", "teich", "see", "kraft", "ecke", "winkel", "post", "test", "testen", "kunst", "licht", "sauer", "bitter",
            "montag", "dienstag", "mittwoch", "donnerstag", "samstag", "sonntag", "januar", "februar", "märz", "juni", "juli", "september",
            "oktober", "november", "dezember");
    /** Steht oft da, wo ein Name stehen könnte, ist aber nie einer. */
    private static final Set<String> NIE_NAME = Set.of("damen", "herren", "herr", "herrn", "frau", "familie", "zusammen", "alle", "allerseits",
            "miteinander", "kollegen", "kolleginnen", "leute", "kunde", "kunden", "team", "grüße", "grüßen", "gruß", "gruss", "gruesse", "dank",
            "danke", "bitte", "rechnung", "angebot", "auftrag", "termin", "anfrage", "projekt", "nachricht", "mail", "email", "e-mail", "anbei",
            "anlage", "anhang", "leider", "gerne", "gern", "wir", "ich", "sie", "ihr", "ihre", "ihren", "der", "die", "das", "den", "dem", "von",
            "van", "vom", "zu", "zur", "zum", "und", "ist", "hat", "am", "im", "in", "an", "wie", "wann", "was", "wo", "haben", "können",
            "könnten", "vielen", "für", "mit", "tag", "morgen", "abend", "dr", "prof", "dipl", "ing", "heute", "geschäftsführer", "geschäftsführerin", "inhaber", "inhaberin", "gott", "dich", "nochmal", "auch", "noch", "nur",
            "eine", "ein", "einen", "bei", "aus", "nach", "auf", "gmbh", "euro", "es", "ja", "nein", "ok", "okay", "passt", "hier", "hallo", "ps",
            "mein", "meine", "unser", "unsere", "dein", "deine");
    /** Notizen, wie sie in kurzen Mails groß geschrieben allein in einer Zeile stehen; dort nie ein Name. */
    private static final Set<String> NOTIZWORT = Set.of("dringend", "eilt", "eilig", "wichtig", "achtung", "zaun", "tor", "tür", "türen", "fenster", "geländer",
            "balkon", "treppe", "carport", "vordach", "dach", "gitter", "baustelle", "werkstatt", "lager", "material", "stahl", "edelstahl", "blech", "profil",
            "nord", "süd", "ost", "west", "links", "rechts", "oben", "unten", "innen", "außen", "eingang", "garage", "keller", "garten", "hof", "halle",
            "aufmaß", "montage", "besichtigung", "abnahme", "abholung", "lieferung", "reparatur", "skizze", "foto", "fotos", "bild", "bilder", "zeichnung",
            "zeichnungen", "maße", "maß", "farbe", "schlüssel", "adresse", "rückruf", "telefon", "nummer", "preis", "preise", "kosten", "frage", "fragen",
            "info", "infos", "hinweis", "notiz", "anlagen", "bezahlt", "erledigt", "offen", "fertig", "neu", "alt", "kein", "keine", "nicht", "bis", "du",
            "übermorgen", "gestern", "woche", "monat", "jahr", "uhr", "p.s.", "ps.", "nb", "firma", "montag", "dienstag", "mittwoch",
            "donnerstag", "freitag", "samstag", "sonntag", "januar", "februar", "märz", "april", "mai", "juni", "juli", "august", "september",
            "oktober", "november", "dezember");
    private static final Pattern SACHWORT = Pattern.compile(".{3,40}(?<=ung|ungen|heit|keit|tion|termin|stelle|plan|liste|nummer|zeit|kasten|tor|zaun|geländer|treppe|dach)");
    /** Kurze Vornamen, die am Satzanfang mitten im Text zu oft etwas anderes sind („Max. 5 m“); nur bei Anrede und Gruß benutzt. */
    private static final Set<String> KURZE_VORNAMEN = Set.of("max", "tim", "tom", "jan", "kai", "udo", "ute", "ben", "leon", "finn", "noah", "lea", "mia", "pia", "ali",
            "leo", "nils", "ina", "mila", "erik", "alina", "sina", "maja", "luisa", "rosa", "mark", "iris", "ernst", "heide");
    /** Vor dem @ steht oft eine Stelle statt einer Person. */
    private static final Set<String> POSTFACH = Set.of("info", "kontakt", "office", "mail", "email", "post", "buero", "büro", "service", "rechnung",
            "rechnungen", "buchhaltung", "einkauf", "verkauf", "vertrieb", "support", "bestellung", "bestellungen", "anfrage", "anfragen",
            "angebot", "angebote", "noreply", "reply", "team", "verwaltung", "zentrale", "empfang", "technik", "werkstatt", "bewerbung",
            "personal", "admin", "webmaster", "newsletter", "shop", "lager", "planung", "projekt", "projekte", "hausverwaltung", "sekretariat");
    /**
     * Häufige Vornamen für die Ansprache mitten im Satz („Ja, Silvia, …“). Wer auch ein normales Wort, ein Monat, eine Marke
     * oder ein Ort ist (Rosa, Mark, August, Ernst, Heide, Iris, Viola), steht nicht hier.
     */
    private static final Set<String> VORNAMEN = Set.of("alexander", "alexandra", "andrea", "andreas", "angela", "angelika", "anja", "anke",
            "anna", "anne", "annette", "annika", "antje", "antonia", "armin", "astrid", "barbara", "beate", "benjamin", "bernd", "bernhard",
            "bettina", "birgit", "björn", "brigitte", "britta", "carina", "carmen", "carola", "carolin", "caroline", "charlotte", "christa",
            "christian", "christiane", "christina", "christine", "christoph", "claudia", "clemens", "corinna", "cornelia", "dagmar", "daniel",
            "daniela", "david", "dennis", "detlef", "diana", "dieter", "dietmar", "dirk", "dominik", "doris", "dorothea", "eberhard", "elena",
            "elisabeth", "elke", "erich", "erika", "eva", "fabian", "felix", "florian", "franziska", "friedrich", "gabi", "gabriele", "georg",
            "gerald", "gerd", "gerhard", "gisela", "gudrun", "günter", "günther", "hannah", "hannelore", "hans", "harald", "heike", "heiko",
            "heinrich", "heinz", "helga", "helmut", "henning", "herbert", "hermann", "holger", "horst", "hubert", "ines", "ingo", "ingrid",
            "jakob", "jana", "janina", "jasmin", "jens", "jessica", "joachim", "johanna", "johannes", "jonas", "josef", "judith", "julia",
            "julian", "jürgen", "jutta", "karin", "karl", "karsten", "katharina", "kathrin", "katja", "katrin", "kerstin", "klaus", "konrad",
            "kristina", "kurt", "lars", "laura", "lena", "leonie", "lisa", "lothar", "lukas", "manfred", "manuel", "manuela", "marcel", "marco",
            "marcus", "margit", "maria", "marianne", "marie", "marina", "mario", "marion", "marko", "markus", "martin", "martina", "matthias",
            "maximilian", "melanie", "michael", "michaela", "miriam", "monika", "moritz", "nadine", "nadja", "natalie", "nicole", "niklas",
            "nina", "norbert", "olaf", "oliver", "patrick", "paul", "paula", "peter", "petra", "philipp", "rainer", "ralf", "ralph", "ramona",
            "rebecca", "regina", "reinhard", "renate", "robert", "roland", "rolf", "rudolf", "rüdiger", "sabine", "sabrina", "sandra", "sarah",
            "sebastian", "silke", "silvia", "simone", "sonja", "sophie", "stefan", "stefanie", "steffen", "stephan", "stephanie", "susanne",
            "sven", "sylvia", "tanja", "tatjana", "theresa", "thomas", "thorsten", "tobias", "torsten", "ulrich", "ulrike", "ursula", "uta",
            "uwe", "vanessa", "vera", "verena", "volker", "walter", "werner", "wilhelm", "wolfgang", "yvonne");

    private Wortlisten() {
    }

    static boolean auchAlltagswort(String wort) {
        return AUCH_ALLTAGSWORT.contains(klein(wort));
    }

    public static boolean nieName(String wort) {
        return NIE_NAME.contains(klein(wort));
    }

    static boolean istPostfach(String wort) {
        return POSTFACH.contains(klein(wort));
    }

    static boolean istVorname(String wort) {
        return VORNAMEN.contains(klein(wort));
    }

    /** Kann allein in einer Zeile oder nach der Anrede kein Name sein („Dringend“, „Baustelle“, „Zeichnung“). */
    public static boolean keinNamenswort(String wort) {
        String klein = klein(wort);
        return NIE_NAME.contains(klein) || NOTIZWORT.contains(klein) || SACHWORT.matcher(klein).matches();
    }

    /** Häufiger Vorname oder ein Beispielname, den {@link Pseudonyme} selbst vergeben hat; auch „Hans-Peter“. */
    public static boolean istBekannterName(String wort) {
        return Arrays.stream(wort.split("-")).anyMatch(teil -> istVorname(teil) || KURZE_VORNAMEN.contains(klein(teil)) || Beispielwerte.istName(teil));
    }

    private static String klein(String wort) {
        return KontaktMuster.klein(wort.strip());
    }
}
