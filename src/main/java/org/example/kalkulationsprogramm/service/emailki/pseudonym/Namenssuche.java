package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.service.emailki.Mailzeilen;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabe.Art;
import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabe.Geschlecht;
import org.example.kalkulationsprogramm.util.KontaktMuster;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabensuche.GROSS_KLEIN_EGAL;
import static org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabensuche.MAIL;
import static org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabensuche.jede;

/**
 * Findet Namen in der Mail selbst; in den Stammdaten steht oft nur der Nachname. Quellen: Kopfzeilen des Verlaufs
 * („schrieb …“, „Von:“), „Herr/Frau …“, Anrede, Unterschrift nach dem Gruß, der Teil der Mailadresse vor dem @ (nur wenn das
 * Wort großgeschrieben im Text steht) und eine feste Liste häufiger Vornamen. Beliebige großgeschriebene Wörter gelten
 * nie als Name; ein seltener Name mitten im Satz ohne solchen Hinweis bleibt deshalb unerkannt.
 */
final class Namenssuche {

    private static final String WORT = "\\p{Lu}[\\p{L}'’-]++";
    private static final String NAME = "(" + WORT + ")(?:[ \\u00A0](" + WORT + "))?+";
    private static final String SATZANFANG = "(?:^[> ]{0,10}+|(?<=[.!?,;:][ \\u00A0]))";

    private static final Pattern SCHRIEB = Pattern.compile("(?:(?:Uhr|\\d)[, ]{0,3}schrieb[ ](?<nach>[^<>:\\n]{1,80}?)[ ]?+(?:<|:|an[ ][^\\s:]{3,200}+:)"
            + "|^[> ]{0,10}+(?<vor>[^<>:\\n]{1,80}?)[ ](?:<[^<>\\n]{3,200}+>[ ])?+schrieb:)", Pattern.MULTILINE);
    private static final Pattern KOPFZEILE = Pattern.compile("^[> ]{0,10}+(?:Von|An|Cc|Kopie|From|To):[ ]?+([^\\n]{1,1000}+)", Pattern.MULTILINE | GROSS_KLEIN_EGAL);
    private static final Pattern HERR_FRAU = Pattern.compile("(?<!\\p{L})(?:(?<herr>Herrn?+|Hr\\.)|(?<frau>Frau|(?<!(?i:am|ab|bis)[ ])(?<kurz>Fr\\.))|Familie|Fam\\.)[ \\u00A0]"
            + "(?:(?:Dr|Prof|Ing|Dipl\\.-Ing)\\.[ ]?+)*+(?:von[ ](?:der[ ])?+)?+(?<eins>" + WORT + ")(?:[ \\u00A0](?<zwei>" + WORT + "))?+");
    private static final Pattern ANREDE = Pattern.compile(SATZANFANG + "(?i:hallo|hi|hey|moin|servus|liebe[rs]?+|sehr[ ]geehrte[rs]?+"
            + "|guten[ ](?:tag|morgen|abend)|grüß[ ](?:gott|dich))[ ]" + NAME, Pattern.MULTILINE | Pattern.UNICODE_CASE);
    private static final Pattern ANREDE_KLEIN = Pattern.compile(SATZANFANG + "(?:hallo|hi|hey|moin|servus|liebe[rs]?+)[ ]"
            + "([\\p{L}'’-]{3,30}+)[ ]?+(?:[,!]|$)", Pattern.MULTILINE | GROSS_KLEIN_EGAL);
    private static final Pattern ANREDE_HERR_FRAU_KLEIN = Pattern.compile(SATZANFANG + "(?:hallo|guten[ ]tag|guten[ ]morgen|liebe[rs]?+|sehr[ ]geehrte[rs]?+)[ ]"
            + "(?:(?<herr>herrn?+|hr\\.)|(?<frau>frau|fr\\.))[ ](?<eins>[\\p{L}'’-]{3,30}+)(?<zwei>)", Pattern.MULTILINE | GROSS_KLEIN_EGAL);
    private static final Pattern GRUSS_IN_ZEILE = Pattern.compile("(?<!\\p{L})(?i:(?:viele|liebe|beste|herzliche|freundliche[nr]?+|schöne)[ ]"
            + "gr(?:ü|ue)(?:ß|ss)en?+|gru(?:ß|ss)|vg|lg|mfg)[,.!]?+[ ]" + NAME, Pattern.UNICODE_CASE);
    private static final Pattern GROSSES_WORT = Pattern.compile("(?<![\\p{L}\\p{N}])\\p{Lu}\\p{Ll}{2,20}+(?!\\p{L})");
    private static final Pattern ZITATZEICHEN = Pattern.compile("^[> ]++");
    private static final Pattern TRENNER_VOR_AT = Pattern.compile("[._+-]");
    private static final Pattern NUR_BUCHSTABEN = Pattern.compile("\\p{L}{3,30}+");
    private static final Pattern BESITZ = Pattern.compile("['’]s$");
    private static final Set<String> NAMENSZUSATZ = Set.of("von", "van", "de", "der", "den", "vom", "zu", "zur");
    private static final int NAMENSZEILEN_NACH_GRUSS = 3;

    private Namenssuche() {
    }

    /** @param eigener Text des Nutzers: Dort zählt eine Zeile nach dem Gruß nur mit bekanntem Namen, denn sie kann eine Notiz sein */
    static void suche(String text, boolean eigener, Angabensammler ziel) {
        jede(SCHRIEB, text, m -> schrieb(m.group("nach") != null ? m.group("nach") : m.group("vor"), ziel));
        jede(KOPFZEILE, text, m -> adressen(m.group(1), ziel));
        jede(HERR_FRAU, text, m -> {
            // „liefern Fr. Montage“ ist der Freitag.
            if (m.group("kurz") == null || !Wortlisten.keinNamenswort(m.group("eins"))) {
                herrOderFrau(m, ziel);
            }
        });
        jede(ANREDE_HERR_FRAU_KLEIN, text, m -> herrOderFrau(m, ziel));
        jede(ANREDE, text, m -> nachHinweis(m.group(1), m.group(2), ziel));
        jede(ANREDE_KLEIN, text, m -> nachHinweis(m.group(1), null, ziel));
        jede(GRUSS_IN_ZEILE, text, m -> nachHinweis(m.group(1), m.group(2), ziel));
        unterschriften(text.lines().map(z -> ZITATZEICHEN.matcher(z).replaceFirst("")).toList(), eigener, ziel);
        jede(GROSSES_WORT, text, m -> {
            if (Wortlisten.istVorname(m.group())) {
                ziel.person(m.group(), "");
            }
        });
    }

    /** „Wie mein Mann schrieb:“ nennt keinen Namen; nur durchgehend Großgeschriebenes zählt. */
    private static void schrieb(String wer, Angabensammler ziel) {
        boolean name = KontaktMuster.LEERRAUM.splitAsStream(wer.strip())
                .allMatch(w -> !Character.isLowerCase(w.codePointAt(0)) || NAMENSZUSATZ.contains(w));
        if (name) {
            ziel.name(wer);
        }
    }

    /** „Max Mustermann &lt;max@example.org&gt;; …“ */
    static void adressen(String zeile, Angabensammler ziel) {
        for (String teil : zeile.split("[;>]")) {
            int klammer = teil.indexOf('<');
            String name = (klammer >= 0 ? teil.substring(0, klammer) : teil).strip();
            ziel.name(name.startsWith(",") ? name.substring(1) : name);
            jede(MAIL, teil, m -> ziel.mail(m.group()));
        }
    }

    /** „silvia.beispiel@“: Die Teile vor dem @ zählen nur, wenn sie großgeschrieben im Text stehen. */
    static void ausMailadressen(String text, Angabensammler ziel) {
        for (Angabe mail : ziel.angaben()) {
            if (mail.art() != Art.MAIL) {
                continue;
            }
            String[] teile = TRENNER_VOR_AT.split(mail.echt().substring(0, mail.echt().indexOf('@')));
            for (int i = 0; i < teile.length; i++) {
                String teil = teile[i];
                if (NUR_BUCHSTABEN.matcher(teil).matches() && !Wortlisten.istPostfach(teil) && !Wortlisten.nieName(teil)) {
                    boolean vorname = i == 0 && teile.length > 1;
                    Matcher imText = Pattern.compile("(?<![\\p{L}\\p{N}@._-])" + Pattern.quote(gross(teil)) + "(?:s)?(?![\\p{L}\\p{N}@])").matcher(text);
                    if (imText.find()) {
                        ziel.person(vorname ? gross(teil) : "", vorname ? "" : gross(teil));
                    }
                }
            }
        }
    }

    private static String gross(String wort) {
        return Character.toUpperCase(wort.charAt(0)) + wort.substring(1).toLowerCase(Locale.ROOT);
    }

    private static void herrOderFrau(Matcher m, Angabensammler ziel) {
        String erster = BESITZ.matcher(m.group("eins")).replaceFirst("");
        // „Frau Testhuber's Zaun“: Nach dem Besitz kommt kein Name mehr.
        String zweiter = erster.equals(m.group("eins")) ? m.group("zwei") : null;
        if (Wortlisten.nieName(erster)) {
            return;
        }
        Geschlecht anrede = m.group("herr") != null ? Geschlecht.HERR : m.group("frau") != null ? Geschlecht.FRAU : null;
        boolean beide = zweiter != null && !zweiter.isEmpty() && !Wortlisten.keinNamenswort(zweiter);
        ziel.person(beide ? erster : "", beide ? zweiter : erster, anrede);
    }

    /** Nach „Hallo“ oder „LG“ steht zuerst der Vorname; ein zweites Wort zählt nur, wenn es kein Satzwort ist. */
    private static void nachHinweis(String erster, String zweiter, Angabensammler ziel) {
        if (!Wortlisten.keinNamenswort(erster)) {
            ziel.person(erster, zweiter != null && !Wortlisten.keinNamenswort(zweiter) ? zweiter : "");
        }
    }

    private static void unterschriften(List<String> zeilen, boolean eigener, Angabensammler ziel) {
        for (int i = 0; i < zeilen.size(); i++) {
            int namen = 0;
            for (int j = i + 1; Mailzeilen.istGruss(zeilen.get(i)) && j < zeilen.size() && namen < NAMENSZEILEN_NACH_GRUSS; j++) {
                if (eigener ? Mailzeilen.istName(zeilen.get(j)) : Mailzeilen.koennteNameSein(zeilen.get(j))) {
                    ziel.name(zeilen.get(j));
                    namen++;
                } else if (!zeilen.get(j).isBlank()) {
                    break;
                }
            }
        }
    }
}
