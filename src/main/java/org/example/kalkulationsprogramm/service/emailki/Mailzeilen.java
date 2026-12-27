package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Wortlisten;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Erkennt, was in einer E-Mail nur Rahmen ist: Ankündigung der KI, Anrede, Grußformel und Name. Die Regeln sind eng
 * gefasst, denn alles, was hier als Rahmen gilt, fällt aus der Mail weg oder zählt nicht als Inhalt. Ein Gruß ist nur
 * ein Gruß, wenn in der Zeile sonst höchstens ein Name steht; ein PS, ein Satz oder eine Zahl ist immer Inhalt.
 */
public final class Mailzeilen {

    /** Höchstens so viele Zeilen (Name, Firma, PS …) dürfen nach der Grußzeile noch folgen. */
    private static final int ZEILEN_NACH_GRUSS = 4;
    private static final int MAX_NAME_WOERTER = 5;
    private static final int MAX_ZEILE = 200;

    private static final Pattern GRUSSFORMEL = Pattern.compile("(?:(?:mit\\s++)?(?:freundlich\\p{L}*+|freundl\\.|viele\\p{L}*+"
            + "|best\\p{L}*+|herzlich\\p{L}*+|lieb\\p{L}*+|sch[öo]ne\\p{L}*+|sonnig\\p{L}*+)\\s++gr(?:ü|ue|u)(?:ß|ss)\\p{L}*+"
            + "|gr(?:ü|ue|u)(?:ß|ss)e?+|vg|lg|mfg|hochachtungsvoll|best regards|kind regards)(?!\\p{L})[\\s,.!]*+",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern HERKUNFT = Pattern.compile("(?:aus|von)\\s++", Pattern.CASE_INSENSITIVE);

    private static final Pattern BEGRUESSUNG = Pattern.compile("(?:hallo|hi|hey|moin|servus|grüß\\s++(?:gott|dich|sie)|sehr\\s++geehrte[rs]?+"
            + "|guten\\s++(?:tag|morgen|abend)|(?<liebe>liebe[rs]?+))(?!\\p{L})", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern ANREDE_WORT = Pattern.compile("\\s*+([^\\s,!]*+)\\s*+([,!]?+)\\s*+");
    private static final Set<String> ANREDEWOERTER = Set.of("herr", "herrn", "frau", "familie", "damen", "herren", "und", "zusammen", "alle",
            "allerseits", "miteinander", "team", "kollegen", "kolleginnen", "leute", "ihr", "lieben", "liebe", "lieber", "nochmal", "moin", "dr.",
            "prof.", "von", "van", "zu", "hr.", "fr.", "fam.");
    /** Danach kommt ein Name, auch wenn er wie ein anderes Wort aussieht: „Herr Sonntag“, „Frau Keller“. */
    private static final Set<String> VOR_NAMEN = Set.of("herr", "herrn", "frau", "familie", "hr.", "fr.", "fam.", "dr.", "prof.");
    private static final Pattern KEIN_ANREDEWORT = Pattern.compile("[\\d.?:;]");
    private static final int MAX_ANREDEWOERTER = 8;

    /** Lücke der KI wie „[Ihr Name]“ unter dem Gruß. */
    private static final Pattern NAMENSLUECKE = Pattern.compile("\\[[^\\[\\]]{0,30}+]");
    private static final Pattern LEERRAUM = Pattern.compile("\\s++");
    private static final Pattern KEIN_NAME = Pattern.compile("[\\d:?!;…/]");
    private static final Set<String> NAMENSZUSATZ = Set.of("von", "van", "de", "der", "den", "vom", "zu", "zur", "und", "&", "i.a.",
            "i.v.", "ppa.", "-");
    private static final Set<String> KURZFORM_AM_ENDE = Set.of("e.k.", "e.v.", "co.");
    private static final Set<String> RECHTSFORM = Set.of("gmbh", "mbh", "ag", "kg", "ohg", "gbr", "ug", "co.", "co", "e.k.", "e.v.", "se");

    private Mailzeilen() {
    }

    /** Ankündigung der KI wie „Hier ist der überarbeitete Text:“; endet immer mit einem Doppelpunkt. */
    static boolean istEinleitung(String zeile) {
        String klein = zeile == null ? "" : zeile.strip().toLowerCase(Locale.ROOT);
        if (!klein.endsWith(":")) {
            return false;
        }
        boolean stichwort = klein.contains("hier ist") || klein.contains("überarbeitet") || klein.contains("ueberarbeitet")
                || klein.contains("verbessert") || klein.contains("optimiert") || klein.endsWith("version:")
                || klein.endsWith("text:") || klein.endsWith("mail:") || klein.equals("antwort:");
        boolean hoeflich = List.of("gerne", "gern ", "natürlich", "natuerlich", "selbstverständlich", "selbstverstaendlich", "klar",
                "sicher").stream().anyMatch(klein::startsWith);
        return stichwort || hoeflich;
    }

    /** Eine reine Grußformel, höchstens noch mit Name oder Herkunft („Viele Grüße aus Musterstadt“) in derselben Zeile. */
    public static boolean istGruss(String zeile) {
        if (zeile == null || zeile.length() > MAX_ZEILE) {
            return false;
        }
        String text = zeile.strip();
        Matcher formel = GRUSSFORMEL.matcher(text);
        if (!formel.lookingAt()) {
            return false;
        }
        String rest = text.substring(formel.end());
        Matcher herkunft = HERKUNFT.matcher(rest);
        return rest.isEmpty() || (herkunft.lookingAt() ? koennteNameSein(rest.substring(herkunft.end())) : istName(rest));
    }

    /** Bekannter Vorname, Beispielname oder Firma mit Rechtsform unter einem Gruß. Im Zweifel {@code false}, dann bleibt die Zeile. */
    public static boolean istName(String zeile) {
        String text = zeile == null || zeile.length() > MAX_ZEILE ? "" : zeile.strip();
        if (NAMENSLUECKE.matcher(text).matches()) {
            String luecke = text.toLowerCase(Locale.ROOT);
            return luecke.contains("name") || luecke.contains("firma");
        }
        return koennteNameSein(text) && LEERRAUM.splitAsStream(text).map(Mailzeilen::ohneKomma)
                .anyMatch(wort -> Wortlisten.istBekannterName(wort) || RECHTSFORM.contains(wort.toLowerCase(Locale.ROOT)));
    }

    /**
     * Sieht aus wie ein Name, auch ein seltener. Nur für die Suche nach Namen in fremden Mails: Dort ist es besser, ein Wort zu
     * viel zu tauschen; entfernt wird danach nie etwas.
     */
    public static boolean koennteNameSein(String zeile) {
        String text = zeile == null || zeile.length() > MAX_ZEILE ? "" : zeile.strip();
        if (text.isEmpty() || KEIN_NAME.matcher(text).find()) {
            return false;
        }
        String[] woerter = LEERRAUM.split(text);
        String letztes = woerter[woerter.length - 1].toLowerCase(Locale.ROOT);
        if (woerter.length > MAX_NAME_WOERTER || text.endsWith(".") && !KURZFORM_AM_ENDE.contains(letztes)) {
            return false;
        }
        for (String wort : woerter) {
            String kern = ohneKomma(wort.toLowerCase(Locale.ROOT));
            boolean zusatz = woerter.length > 1 && (NAMENSZUSATZ.contains(kern) || RECHTSFORM.contains(kern));
            if (!zusatz && (Wortlisten.keinNamenswort(kern) || woerter.length > 1 && !Character.isUpperCase(wort.codePointAt(0)))) {
                return false;
            }
        }
        return true;
    }

    private static String ohneKomma(String wort) {
        return wort.endsWith(",") ? wort.substring(0, wort.length() - 1) : wort;
    }

    /**
     * Nummern der Zeilen, die am Ende der Mail nur Rahmen sind: die letzte Grußzeile und die Namen direkt darunter.
     * Die erste Zeile mit Inhalt beendet den Rahmen, sie und alles danach bleibt. Leerzeilen gehen nur mit, wenn danach
     * nichts mehr kommt oder noch ein Name.
     */
    static List<Integer> schlusszeilen(List<String> zeilen) {
        int gruss = -1;
        int danach = 0;
        for (int i = zeilen.size() - 1; i >= 0 && gruss < 0; i--) {
            if (istGruss(zeilen.get(i))) {
                gruss = i;
            } else if (!zeilen.get(i).isBlank() && ++danach > ZEILEN_NACH_GRUSS) {
                return List.of();
            }
        }
        List<Integer> rahmen = new ArrayList<>();
        List<Integer> leer = new ArrayList<>();
        for (int i = gruss; gruss >= 0 && i < zeilen.size(); i++) {
            if (zeilen.get(i).isBlank()) {
                leer.add(i);
            } else if (i == gruss || istName(zeilen.get(i))) {
                rahmen.addAll(leer);
                leer.clear();
                rahmen.add(i);
            } else {
                return rahmen;
            }
        }
        rahmen.addAll(leer);
        return rahmen;
    }

    /**
     * Die Zeile ohne führende Anrede; leer, wenn sie nur aus der Anrede besteht. Steht vor dem ersten Komma mehr als Namen
     * („Hallo Herr Mustermann danke für die Pläne, …“), bleibt die ganze Zeile.
     */
    static String ohneAnrede(String zeile) {
        String text = zeile.strip();
        Matcher begruessung = BEGRUESSUNG.matcher(text);
        if (!begruessung.lookingAt()) {
            return text;
        }
        Matcher wort = ANREDE_WORT.matcher(text);
        int stelle = begruessung.end();
        boolean bekannt = false;
        boolean nameErwartet = false;
        for (int i = 0; i < MAX_ANREDEWOERTER && stelle < text.length(); i++) {
            wort.region(stelle, text.length()).lookingAt();
            boolean amEnde = wort.end() >= text.length() || !wort.group(2).isEmpty();
            if (!wort.group(1).isEmpty() && !gehoertZurAnrede(wort.group(1)) && !(nameErwartet && istNachname(wort.group(1), amEnde))) {
                return text;
            }
            nameErwartet = VOR_NAMEN.contains(wort.group(1).toLowerCase(Locale.ROOT));
            bekannt = Wortlisten.istBekannterName(wort.group(1));
            stelle = wort.end();
            if (!wort.group(2).isEmpty()) {
                return text.substring(stelle);
            }
        }
        boolean nurAnrede = stelle >= text.length() && (begruessung.group("liebe") == null || bekannt);
        return nurAnrede ? "" : text;
    }

    /** Kleingeschrieben nur, wenn die Anrede damit endet („hallo frau sonntag,“). */
    private static boolean istNachname(String wort, boolean amEnde) {
        return !KEIN_ANREDEWORT.matcher(wort).find() && !Wortlisten.nieName(wort) && (Character.isUpperCase(wort.codePointAt(0)) || amEnde);
    }

    private static boolean gehoertZurAnrede(String wort) {
        if (ANREDEWOERTER.contains(wort.toLowerCase(Locale.ROOT))) {
            return true;
        }
        return !KEIN_ANREDEWORT.matcher(wort).find() && !Wortlisten.keinNamenswort(wort)
                && (Character.isUpperCase(wort.codePointAt(0)) || Wortlisten.istBekannterName(wort));
    }
}
