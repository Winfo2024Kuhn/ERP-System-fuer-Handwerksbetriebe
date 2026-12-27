package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabe.Art;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabe.Geschlecht;
import org.example.kalkulationsprogramm.util.KontaktMuster;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Sammelt, was in den Texten ersetzt werden soll, und zerlegt es: Namen in Vor- und Nachname (jeder Teil wird auch einzeln
 * gefunden), Firmen ohne Rechtsform. Leere, zu kurze und nichtssagende Werte fallen weg. Der erste Eintrag gewinnt.
 */
public final class Angabensammler {

    private static final Pattern RECHTSFORM = Pattern.compile(
            "(?i)[\\s,]++(?:gmbh|mbh|ug|ag|kg|ohg|gbr|e\\.\\s?k\\.|e\\.\\s?v\\.|e\\.\\s?g\\.|se|inc\\.?|ltd\\.?)(?![\\p{L}\\p{N}]).*+$");
    private static final Pattern FIRMENWORT = Pattern.compile("(?i)(?:bau|technik|service|verein|gemeinde|stadt|schule|kirche|amt|verwaltung"
            + "|gruppe|werke|handel|bank|versicherung|architekten|architekturbüro|ingenieure|schlosserei|team|büro|shop)(?!\\p{L})");
    /** Wörter in Firmennamen, die Branche oder Betrieb nennen und deshalb kein Familienname sind. */
    private static final Pattern BRANCHE = Pattern.compile("(?i).*+(?<=bau|technik|service|werke?|werkstatt|handel|bank|schlosserei|tischlerei|schreinerei|gruppe"
            + "|betriebe?|center|zentrum|hof|haus|studio|montage|systeme|partner|söhne|sohn|brüder|bedachungen|immobilien|planung|logistik|reinigung"
            + "|vertrieb|verwaltung|küchen|möbel|energie|solar|design)|(?:metall|stahl|holz|glas|elektro|sanitär|heizung|dach|garten|fenster|türen"
            + "|treppen|küchen|maler|industrie|spedition|transport|auto|eisen|beton|natur|stein)\\p{L}*+");
    private static final Pattern FAMILIENNAME = Pattern.compile("\\p{Lu}\\p{Ll}[\\p{L}-]++");
    private static final Pattern HAUSNUMMER = Pattern.compile("[ \\u00A0]++\\d.*+$");
    private static final Pattern STRASSENNAME = Pattern.compile("(?!(?i:am|im|an|auf|in|zum|zur|der)[ ])(?!(?i:park|stell|arbeits|geh|rad|fuß|feld|heim)(?:platz|weg)$)"
            + "\\p{Lu}[\\p{L} .-]{2,60}(?<=(?i:straße|strasse|str\\.|weg|allee|gasse|platz|ring|damm|ufer|steig|graben|chaussee|promenade))");
    private static final Pattern IN_KLAMMERN = Pattern.compile("\\([^()]{0,100}+\\)");
    private static final Pattern RAND = Pattern.compile("^[^\\p{L}\\p{N}]++|[^\\p{L}\\p{N}.]++$");
    private static final Pattern NUR_ZIFFERN = Pattern.compile("\\d++");
    private static final Pattern HAT_ZIFFER = Pattern.compile("\\d");
    private static final int MIN_NAME = 3;
    private static final int MIN_NUR_ZIFFERN = 5;
    private static final int MAX_NAMENSTEILE = 4;
    private static final int MAX_NAME = 300;
    private static final int MAX_WERT = 3_000;

    private final List<Angabe> angaben = new ArrayList<>();
    private final Map<Integer, Set<Geschlecht>> anreden = new HashMap<>();
    private int personen;

    List<Angabe> angaben() {
        return List.copyOf(angaben);
    }

    /** Alles aus {@code andere}, was {@code zaehlt}, samt den Anreden. */
    void uebernimm(Angabensammler andere, Predicate<Angabe> zaehlt) {
        // Gruppennummern verschieben, damit zwei Personen nie dieselbe bekommen.
        andere.angaben.stream().filter(zaehlt)
                .forEach(a -> angaben.add(new Angabe(a.art(), a.echt(), a.gruppe() == 0 ? 0 : a.gruppe() + personen, a.vorname())));
        andere.anreden.forEach((gruppe, anrede) -> anreden.put(gruppe + personen, anrede));
        personen += andere.personen;
    }

    /** Herr oder Frau, wenn für diese Person (gleiche Gruppe oder gleicher Namensteil) nur eines davon vorkommt; sonst {@code null}. */
    Geschlecht geschlecht(Angabe name) {
        Set<String> teile = new HashSet<>(Set.of(name.schluessel()));
        angaben.stream().filter(a -> a.art() == Art.NAME && a.gruppe() == name.gruppe()).map(Angabe::schluessel).forEach(teile::add);
        Set<Geschlecht> alle = EnumSet.noneOf(Geschlecht.class);
        angaben.stream().filter(a -> a.art() == Art.NAME && teile.contains(a.schluessel()))
                .forEach(a -> alle.addAll(anreden.getOrDefault(a.gruppe(), Set.of())));
        return alle.size() == 1 ? alle.iterator().next() : null;
    }

    public void person(String vorname, String nachname) {
        person(vorname, nachname, null);
    }

    public void person(String vorname, String nachname, boolean herr, boolean frau) {
        person(vorname, nachname, geschlecht(herr, frau));
    }

    void person(String vorname, String nachname, Geschlecht anrede) {
        personen++;
        if (anrede != null) {
            anreden.put(personen, EnumSet.of(anrede));
        }
        namensteile(vorname, true);
        namensteile(nachname, false);
    }

    /** Name aus den Stammdaten: Steht dort nur ein Wort, ist es der Nachname. */
    public void stammname(String voll, boolean herr, boolean frau) {
        if (voll == null || voll.isBlank()) {
            return;
        }
        Geschlecht anrede = geschlecht(herr, frau);
        if (KontaktMuster.LEERRAUM.matcher(voll.strip()).find()) {
            name(voll, anrede);
        } else if (istFirma(voll)) {
            firma(voll);
        } else {
            person("", voll, anrede);
        }
    }

    /** „Vorname Nachname“, „Nachname, Vorname“, nur ein Vorname oder eine Firma. */
    public void name(String voll) {
        name(voll, null);
    }

    private void name(String voll, Geschlecht anrede) {
        String name = voll == null ? "" : IN_KLAMMERN.matcher(voll).replaceAll(" ").strip();
        name = RAND.matcher(name).replaceAll("").strip();
        if (name.isEmpty() || name.contains("@") || name.length() > MAX_NAME) {
            return;
        }
        int komma = name.indexOf(',');
        String[] teile = KontaktMuster.LEERRAUM.split(name);
        if (istFirma(name) || teile.length > MAX_NAMENSTEILE) {
            firma(name);
        } else if (komma > 0) {
            person(name.substring(komma + 1), name.substring(0, komma), anrede);
        } else if (teile.length == 1) {
            person(name, "", anrede);
        } else {
            person(teile[0], name.substring(teile[0].length()), anrede);
        }
    }

    public void firma(String firma) {
        String kern = firma == null ? "" : RECHTSFORM.matcher(firma.strip()).replaceFirst("").strip();
        if (!Wortlisten.nieName(kern) && !Wortlisten.auchAlltagswort(kern)) {
            nimm(Art.FIRMA, kern, MIN_NAME);
        }
        familienname(kern);
    }

    /** „Metallbau Schmidt“ heißt in der Mail oft nur „Schmidt“. */
    private void familienname(String firma) {
        String[] woerter = KontaktMuster.LEERRAUM.split(firma);
        if (woerter.length < 2 || !Arrays.stream(woerter).allMatch(w -> w.length() <= MAX_NAME)
                || Arrays.stream(woerter).noneMatch(w -> BRANCHE.matcher(w).matches())) {
            return;
        }
        for (String wort : woerter) {
            if (FAMILIENNAME.matcher(wort).matches() && !BRANCHE.matcher(wort).matches() && !Wortlisten.auchAlltagswort(wort)
                    && !Wortlisten.keinNamenswort(wort)) {
                person("", wort);
            }
        }
    }

    public void ort(String plz, String ort) {
        if (plz != null && NUR_ZIFFERN.matcher(plz.strip()).matches()) {
            nimm(Art.PLZ, plz, MIN_NUR_ZIFFERN);
        }
        nimm(Art.ORT, ort, MIN_NAME);
    }

    /** Straße mit Hausnummer; ist der Name für sich eindeutig („Lindenstraße“), wird er auch ohne Nummer gefunden. */
    public void strasse(String strasse) {
        nimm(Art.STRASSE, strasse, MIN_NUR_ZIFFERN);
        String ohneNummer = strasse == null ? "" : HAUSNUMMER.matcher(strasse.strip()).replaceFirst("");
        if (STRASSENNAME.matcher(ohneNummer).matches()) {
            nimm(Art.STRASSE, ohneNummer, MIN_NUR_ZIFFERN);
        }
    }

    /** Ein einzelnes Wort wie „Balkon“ verrät niemanden und bleibt, damit die KI den Sinn versteht. */
    public void bauvorhaben(String bauvorhaben) {
        if (bauvorhaben != null && (KontaktMuster.LEERRAUM.matcher(bauvorhaben.strip()).find() || HAT_ZIFFER.matcher(bauvorhaben).find())) {
            nimm(Art.BAUVORHABEN, bauvorhaben, MIN_NUR_ZIFFERN);
        }
    }

    /** Kurze reine Zahlen bleiben stehen: „1200“ kann auch ein Preis oder ein Maß sein. */
    public void nummer(String nummer) {
        if (nummer != null && HAT_ZIFFER.matcher(nummer).find()) {
            nimm(Art.NUMMER, nummer, NUR_ZIFFERN.matcher(nummer.strip()).matches() ? MIN_NUR_ZIFFERN : MIN_NAME);
        }
    }

    public void telefon(String telefon) {
        nimm(Art.TELEFON, telefon, MIN_NUR_ZIFFERN);
    }

    public void mail(String mail) {
        if (mail != null && mail.contains("@")) {
            nimm(Art.MAIL, mail, MIN_NAME);
        }
    }

    public void ustId(String ustId) {
        nimm(Art.USTID, ustId, MIN_NUR_ZIFFERN);
    }

    void iban(String iban) {
        nimm(Art.IBAN, iban, MIN_NUR_ZIFFERN);
    }

    void link(String link) {
        nimm(Art.LINK, link, MIN_NUR_ZIFFERN);
    }

    private static Geschlecht geschlecht(boolean herr, boolean frau) {
        return herr ? Geschlecht.HERR : frau ? Geschlecht.FRAU : null;
    }

    private static boolean istFirma(String name) {
        return RECHTSFORM.matcher(name).find() || FIRMENWORT.matcher(name).find();
    }

    private void namensteile(String teile, boolean vorname) {
        if (teile == null) {
            return;
        }
        for (String teil : KontaktMuster.LEERRAUM.split(teile)) {
            String sauber = RAND.matcher(teil).replaceAll("");
            if (!sauber.endsWith(".") && !HAT_ZIFFER.matcher(sauber).find() && !Wortlisten.nieName(sauber)
                    && sauber.length() >= MIN_NAME) {
                angaben.add(new Angabe(Art.NAME, mitGrossemAnfang(sauber), personen, vorname));
            }
        }
    }

    /** „hallo max“ ist nur schnell getippt; in der fertigen Mail steht „Max“. */
    private static String mitGrossemAnfang(String name) {
        return name.equals(name.toLowerCase(Locale.ROOT)) ? name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1) : name;
    }

    private void nimm(Art art, String wert, int mindestens) {
        String sauber = wert == null ? "" : wert.strip();
        if (sauber.length() <= MAX_WERT && Angabe.schluessel(sauber).length() >= mindestens) {
            angaben.add(new Angabe(art, sauber, 0, false));
        }
    }
}
