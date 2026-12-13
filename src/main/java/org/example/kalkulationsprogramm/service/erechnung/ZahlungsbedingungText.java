package org.example.kalkulationsprogramm.service.erechnung;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest Skonto und Netto-Tage aus dem Freitext der Zahlungsbedingungen einer E-Rechnung, z. B.
 * „8 Tage/ 2% Skonto/ 30 Tage netto“, „Zahlung innerh. 14 Tage mit 2 % Skonto … 30 Tage rein
 * netto“, „zahlbar innerhalb 30 Tagen“ oder „sofort netto Kasse“ (= 0 Netto-Tage). Rein, ohne
 * Spring; nur {@link ERechnungSkonto} und {@link ERechnungZahlungsbedingungen} nutzen sie.
 *
 * <p>Ein „8 Tage“ ohne Bezug zu Zahlung, Skonto oder netto zählt nicht. XRechnung-Zeilen
 * ({@code #SKONTO#…}) überspringt die Klasse – die liest {@link ERechnungTexte#skonto(String)}.
 * Die Eingabe wird auf {@link #MAX_LAENGE} Zeichen gekürzt, alle Muster sind possessiv bzw.
 * begrenzt (kein ReDoS).
 *
 * @param nettoTage Zahlungsziel in Tagen; {@code null}, wenn der Text keines nennt
 * @param skonto alle Skonto-Stufen, die kürzeste Frist zuerst
 */
record ZahlungsbedingungText(Integer nettoTage, List<ERechnungSkonto> skonto) {

    static final int MAX_LAENGE = 2000;
    private static final int MAX_TAGE = 365;

    /** Zahlen nie aus der Mitte einer längeren Zahl (Datum, Belegnummer). */
    private static final String TAGE = "(?<!\\d)(\\d{1,3}+)\\s*+(?>Kalendertagen|Kalendertage|Tagen|Tage|Tag|Tg\\.?+)";
    private static final String PROZENT = "(?<!\\d)(\\d{1,2}+(?:[.,]\\d{1,2}+)?+)\\s*+(?:%|Prozent)";
    /**
     * Lücke zwischen den Teilen eines Skontos: keine Ziffer, kein %, nicht über eine schon erkannte
     * Stelle hinweg und nicht über „netto“, „sonst“ oder „ohne“ – sonst würde aus „2 % Skonto, netto
     * 30 Tage“ ein Skonto mit 30 Tagen. Je Zeichen ein fester Blick nach vorn, possessiv: linear.
     */
    private static final String LUECKE = luecke(40);
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    /** „14 Tage mit 2 % Skonto“, „10 Tage 2 %, 30 Tage netto“. */
    private static final Pattern TAGE_DANN_PROZENT = Pattern.compile(TAGE + LUECKE + PROZENT
            + "\\s*+(?:Skonto|(?=[\\s,;/]{0,5}+(?:und\\s++)?+\\d{1,3}+\\s*+Tag[a-z]{0,2}+\\s*+(?:rein\\s++)?+netto))",
            FLAGS);
    /**
     * Folgt auf die Tage gleich „netto“, ist es die Netto-Frist, nicht die Skonto-Frist. Die Lücke ist
     * hier begrenzt und genügsam statt possessiv, weil danach ein Wort folgt (linear, kein ReDoS).
     */
    private static final String SKONTO_FRIST_ENDE = "(?![^\\d%|]{0,15}?(?:netto|ohne\\s++Abzug))"
            // Folgt gleich ein Prozentsatz, gehören die Tage zur nächsten Stufe („…, 7 Tage 3 % Skonto“).
            + "(?!\\s*+[,;/]?+\\s*+\\d{1,2}+(?:[.,]\\d{1,2}+)?+\\s*+(?:%|Prozent))";
    /** „2 % Skonto bei Zahlung innerhalb von 10 Tagen“. */
    private static final Pattern PROZENT_SKONTO_DANN_TAGE = Pattern.compile(
            PROZENT + "\\s*+Skonto" + LUECKE + TAGE + SKONTO_FRIST_ENDE, FLAGS);
    /** „Skonto: 3 % bei Zahlung innerhalb 7 Tagen“. */
    private static final Pattern SKONTO_PROZENT_DANN_TAGE = Pattern.compile(
            "Skonto" + luecke(15) + PROZENT + LUECKE + TAGE + SKONTO_FRIST_ENDE, FLAGS);

    private static final List<Pattern> NETTO = List.of(
            Pattern.compile(TAGE + "[^\\d%|]{0,15}?(?:netto|ohne\\s++Abzug)", FLAGS),
            Pattern.compile("netto[^\\d%|]{0,25}+" + TAGE, FLAGS),
            Pattern.compile("(?:zahlbar|Zahlung|zahlen|f(?:ä|ae)llig)[^\\d%|]{0,30}+" + TAGE, FLAGS));
    /** „sofort“ nur als eigenes Wort: „bei sofortiger Zahlung 3 % Skonto“ ist keine Netto-Frist. */
    private static final Pattern SOFORT = Pattern.compile("\\bsofort\\b|rein\\s++netto|netto\\s++Kasse", FLAGS);

    private static String luecke(int hoechstens) {
        return "(?:(?!netto|sonst|ohne)[^\\d%|]){0," + hoechstens + "}+";
    }

    static ZahlungsbedingungText lies(String roh) {
        String text = vorbereiten(roh);
        if (text.isEmpty()) {
            return new ZahlungsbedingungText(null, List.of());
        }
        StringBuilder rest = new StringBuilder(text);
        List<ERechnungSkonto> stufen = new ArrayList<>();
        // Prozent-zuerst-Muster vorn: sonst läse „30 Tage netto, 2 % Skonto 8 Tage“ 30 Tage Skonto.
        skonto(PROZENT_SKONTO_DANN_TAGE, rest, stufen, 2, 1);
        skonto(SKONTO_PROZENT_DANN_TAGE, rest, stufen, 2, 1);
        skonto(TAGE_DANN_PROZENT, rest, stufen, 1, 2);
        stufen.sort(Comparator.comparingInt(ERechnungSkonto::tage));
        return new ZahlungsbedingungText(nettoTage(rest.toString()), List.copyOf(stufen));
    }

    /** Ohne XRechnung-Zeilen ({@code #…}), einzeilig, gekürzt. */
    private static String vorbereiten(String roh) {
        if (roh == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (String zeile : roh.substring(0, Math.min(roh.length(), MAX_LAENGE)).split("\\R")) {
            if (!zeile.strip().startsWith("#")) {
                text.append(zeile).append(' ');
            }
        }
        // „|“ markiert erkannte Stellen; im Eingabetext hat es keine Bedeutung.
        return ERechnungTexte.einzeilig(text.toString().replace('|', ' '));
    }

    /** Sammelt die Treffer und überdeckt sie mit „|“, damit kein zweites Muster sie noch einmal liest. */
    private static void skonto(Pattern muster, StringBuilder text, List<ERechnungSkonto> ziel, int tageGruppe,
            int prozentGruppe) {
        Matcher treffer = muster.matcher(text);
        List<int[]> bereiche = new ArrayList<>();
        while (treffer.find()) {
            int tage = Integer.parseInt(treffer.group(tageGruppe));
            BigDecimal prozent = new BigDecimal(treffer.group(prozentGruppe).replace(',', '.'));
            if (tage <= MAX_TAGE && prozent.compareTo(BigDecimal.valueOf(100)) < 0
                    && ERechnungSkonto.gilt(tage, prozent)) {
                ERechnungSkonto stufe = new ERechnungSkonto(tage, prozent.stripTrailingZeros());
                if (!ziel.contains(stufe)) {
                    ziel.add(stufe);
                }
            }
            bereiche.add(new int[] { treffer.start(), treffer.end() });
        }
        for (int[] bereich : bereiche) {
            for (int i = bereich[0]; i < bereich[1]; i++) {
                text.setCharAt(i, '|');
            }
        }
    }

    /** Größte genannte Netto-Frist; ohne Tage 0 bei „sofort“/„rein netto“, sonst {@code null}. */
    private static Integer nettoTage(String rest) {
        Integer groesste = null;
        for (Pattern muster : NETTO) {
            Matcher treffer = muster.matcher(rest);
            while (treffer.find()) {
                int tage = Integer.parseInt(treffer.group(1));
                if (tage <= MAX_TAGE && (groesste == null || tage > groesste)) {
                    groesste = tage;
                }
            }
        }
        if (groesste == null && SOFORT.matcher(rest).find()) {
            return 0;
        }
        return groesste;
    }
}
