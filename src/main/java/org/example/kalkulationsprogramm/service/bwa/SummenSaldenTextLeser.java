package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest den Layout-Text einer Summen- und Saldenliste (aus {@link PdfLayoutText}) in Kontozeilen.
 * Reine Klasse ohne Spring, ohne Datenbank, ohne KI – nichts verlässt den Server.
 *
 * <p><b>Zeilen:</b> Kontonummer (4–8 Ziffern) am Zeilenanfang, danach Bezeichnung und deutsche
 * Beträge („1.234,56“, „1234,56“, mit Minus vorn oder hinten, mit „S“/„H“ dahinter: H zählt
 * negativ). Ein Prozentwert in der Bezeichnung („70,42%“) ist kein Betrag.</p>
 *
 * <p><b>Spalten:</b> Steht ein DATEV-Spaltenkopf im Text („EB-Wert … Saldo“ und darunter
 * „Soll Haben Soll Haben“), wird jeder Betrag über seine rechte Kante der nächsten Spalte
 * zugeordnet: Monat = Soll − Haben des Monats, kumuliert = Soll − Haben seit Jahresbeginn (oder
 * der Saldo, wenn nur er dasteht). Ohne Kopf gilt: ein Betrag = Saldo (kumuliert), zwei Beträge =
 * Monat und kumuliert, mehr Beträge = der letzte als Saldo.</p>
 *
 * <p><b>Kopfdaten:</b> Dokumentart aus dem Text („Summen und Salden“ → zählt, „Vorjahresvergleich“,
 * „Betriebswirtschaftliche Auswertung“ → Auswertung), Monat und Jahr aus „Juli 2026“/„Jul/2026“,
 * Kontenrahmen aus „SKR 03/04“ oder aus typischen Konten (Erlöse 8xxx = SKR03, 4xxx = SKR04 …).</p>
 *
 * <p>Alle Muster sind ReDoS-sicher (possessive Quantifizierer, keine verschachtelten
 * Wiederholungen); überlange Zeilen werden gekürzt.</p>
 */
public final class SummenSaldenTextLeser {

    /** Eine gelesene Kontozeile; jeder Betrag kann fehlen. */
    public record Zeile(String konto, String bezeichnung, BigDecimal betragMonat, BigDecimal betragKumuliert) {
    }

    /**
     * @param spaltenErkannt ein DATEV-Spaltenkopf wurde gefunden (Monat und kumuliert sauber getrennt)
     */
    public record Ergebnis(BwaDokumentArt dokumentArt, BwaKontenrahmen kontenrahmen, Integer jahr, Integer monat,
                           boolean spaltenErkannt, List<Zeile> zeilen) {
    }

    private enum Spalte { EB, MONAT_SOLL, MONAT_HABEN, KUM_SOLL, KUM_HABEN, SALDO }

    private record SpaltenKante(Spalte spalte, int ende) {
    }

    private record Betrag(BigDecimal wert, int start, int ende) {
    }

    private static final int MAX_ZEILENLAENGE = 1_000;
    private static final int MAX_ZEILEN = 50_000;
    private static final int KOPF_ZEILEN = 30;
    /** So weit (in Zeichen) darf die rechte Kante eines Betrags von der Spaltenkante abweichen. */
    private static final int TOLERANZ = 8;

    private static final Pattern KONTOZEILE = Pattern.compile("^\\h*+(\\d{4,8}+)\\h++(.*+)$");
    /**
     * Betrag mit Vorzeichen vorn/hinten und S/H. Die Gruppen 1, 4 und 5 nehmen immer teil (ggf.
     * leer): Bei optionalen Gruppen behält Java sonst eine Teilübereinstimmung aus einem früheren
     * Suchversuch (etwa das „-“ in „KFZ-STEUERN“).
     */
    private static final Pattern BETRAG = Pattern.compile(
            "(?<![\\d.,])(-?+)(\\d{1,3}+(?:\\.\\d{3})++|\\d++),(\\d{2})(?![\\d%,.])(-?+)((?:\\h?+[SH](?![\\p{L}\\d]))?+)");
    private static final Pattern SOLL_HABEN = Pattern.compile("(?<![\\p{L}])(Soll|Haben)(?![\\p{L}])");
    private static final Pattern SALDO = Pattern.compile("(?<![\\p{L}])Saldo(?![\\p{L}])");
    private static final Pattern EB_WERT = Pattern.compile("EB-Wert");
    private static final Pattern SKR = Pattern.compile("(?i)\\bSKR\\h?+0?+([34])\\b");
    private static final Pattern MONAT_LANG = Pattern.compile(
            "(?iu)(?<![\\p{L}])(januar|februar|m(?:ä|ae)rz|april|mai|juni|juli|august|september|oktober|november|dezember)"
                    + "\\h++(20\\d{2})(?!\\d)");
    private static final Pattern MONAT_KURZ = Pattern.compile(
            "(?iu)(?<![\\p{L}])(jan|feb|m(?:ä|ae)r|mrz|apr|mai|jun|jul|aug|sep|okt|nov|dez)\\.?+(?:\\h++|/)(20\\d{2})(?!\\d)");

    private SummenSaldenTextLeser() {
    }

    public static Ergebnis lies(String text) {
        List<String> zeilen = zeilen(text);
        String kopf = String.join("\n", zeilen.subList(0, Math.min(KOPF_ZEILEN, zeilen.size())));
        List<Zeile> konten = new ArrayList<>();
        List<SpaltenKante> layout = null;
        boolean spaltenErkannt = false;
        String letzteSaldoZeile = null;
        for (String zeile : zeilen) {
            Matcher konto = KONTOZEILE.matcher(zeile);
            if (konto.matches()) {
                Zeile gelesen = leseKontozeile(konto, layout);
                if (gelesen != null) {
                    konten.add(gelesen);
                }
                continue;
            }
            if (SALDO.matcher(zeile).find()) {
                letzteSaldoZeile = zeile;
            }
            List<SpaltenKante> neu = spaltenkopf(zeile, letzteSaldoZeile);
            if (neu != null) {
                layout = neu;
                spaltenErkannt = true;
            }
        }
        int[] monatJahr = monatUndJahr(kopf);
        return new Ergebnis(art(kopf), kontenrahmen(kopf, konten),
                monatJahr == null ? null : monatJahr[1], monatJahr == null ? null : monatJahr[0],
                spaltenErkannt, List.copyOf(konten));
    }

    /** Dokumentart nur aus dem Dateinamen (Rückfall, wenn der Text nichts verrät). */
    public static BwaDokumentArt artAusDateiname(String dateiname) {
        if (dateiname == null) {
            return BwaDokumentArt.UNBEKANNT;
        }
        String name = dateiname.toLowerCase(Locale.ROOT);
        if (name.contains("summen") || name.contains("salden") || name.contains("susa")) {
            return BwaDokumentArt.SUMMEN_SALDEN;
        }
        if (name.contains("vorjahresvergleich") || name.contains("bwa") || name.contains("auswertung")
                || name.contains("betriebswirtschaftlich")) {
            return BwaDokumentArt.AUSWERTUNG;
        }
        return BwaDokumentArt.UNBEKANNT;
    }

    // ==================== Zeilen ====================

    private static List<String> zeilen(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(text.split("\\R", MAX_ZEILEN + 1))
                .limit(MAX_ZEILEN)
                .map(z -> z.length() > MAX_ZEILENLAENGE ? z.substring(0, MAX_ZEILENLAENGE) : z)
                .toList();
    }

    private static Zeile leseKontozeile(Matcher konto, List<SpaltenKante> layout) {
        String rest = konto.group(2);
        int versatz = konto.start(2);
        List<Betrag> betraege = betraege(rest, versatz);
        if (betraege.isEmpty()) {
            return null;
        }
        String bezeichnung = rest.substring(0, betraege.getFirst().start() - versatz).strip();
        BigDecimal[] werte = layout == null ? ohneSpalten(betraege) : nachSpalten(betraege, layout);
        if (werte == null) {
            return null;
        }
        return new Zeile(konto.group(1), bezeichnung, werte[0], werte[1]);
    }

    private static List<Betrag> betraege(String rest, int versatz) {
        List<Betrag> betraege = new ArrayList<>();
        Matcher m = BETRAG.matcher(rest);
        while (m.find()) {
            String ganz = m.group(2).replace(".", "");
            BigDecimal wert = new BigDecimal(ganz + "." + m.group(3));
            boolean negativ = !m.group(1).isEmpty() || !m.group(4).isEmpty() || m.group(5).endsWith("H");
            betraege.add(new Betrag(negativ ? wert.negate() : wert, versatz + m.start(), versatz + m.end(3)));
        }
        return betraege;
    }

    /** [Monat, kumuliert] ohne Spaltenkopf. */
    private static BigDecimal[] ohneSpalten(List<Betrag> betraege) {
        if (betraege.size() == 2) {
            return new BigDecimal[]{betraege.get(0).wert(), betraege.get(1).wert()};
        }
        return new BigDecimal[]{null, betraege.getLast().wert()};
    }

    /** [Monat, kumuliert] über die Spaltenkanten; {@code null}, wenn kein Betrag in eine Spalte passt. */
    private static BigDecimal[] nachSpalten(List<Betrag> betraege, List<SpaltenKante> layout) {
        BigDecimal[] proSpalte = new BigDecimal[Spalte.values().length];
        boolean getroffen = false;
        for (Betrag betrag : betraege) {
            Spalte spalte = naechsteSpalte(betrag.ende(), layout);
            if (spalte != null && proSpalte[spalte.ordinal()] == null) {
                proSpalte[spalte.ordinal()] = betrag.wert();
                getroffen = true;
            }
        }
        if (!getroffen) {
            return null;
        }
        boolean monatsSpalten = layout.stream().anyMatch(k -> k.spalte() == Spalte.MONAT_SOLL);
        BigDecimal monat = monatsSpalten
                ? nz(proSpalte[Spalte.MONAT_SOLL.ordinal()]).subtract(nz(proSpalte[Spalte.MONAT_HABEN.ordinal()]))
                : null;
        BigDecimal kumSoll = proSpalte[Spalte.KUM_SOLL.ordinal()];
        BigDecimal kumHaben = proSpalte[Spalte.KUM_HABEN.ordinal()];
        BigDecimal saldo = proSpalte[Spalte.SALDO.ordinal()];
        BigDecimal kumuliert;
        if (kumSoll != null || kumHaben != null) {
            kumuliert = nz(kumSoll).subtract(nz(kumHaben));
        } else if (saldo != null) {
            kumuliert = saldo.subtract(nz(proSpalte[Spalte.EB.ordinal()]));
        } else {
            kumuliert = null;
        }
        return new BigDecimal[]{monat, kumuliert};
    }

    private static Spalte naechsteSpalte(int ende, List<SpaltenKante> layout) {
        Spalte beste = null;
        int besterAbstand = Integer.MAX_VALUE;
        for (SpaltenKante kante : layout) {
            int abstand = Math.abs(kante.ende() - ende);
            if (abstand < besterAbstand) {
                besterAbstand = abstand;
                beste = kante.spalte();
            }
        }
        return besterAbstand <= TOLERANZ ? beste : null;
    }

    /**
     * Erkennt die Zeile „Soll Haben Soll Haben“ (bzw. nur ein Paar). Die Kanten von EB-Wert und
     * Saldo kommen aus der letzten Kopfzeile mit „Saldo“ (oder derselben Zeile).
     */
    private static List<SpaltenKante> spaltenkopf(String zeile, String saldoZeile) {
        List<Integer> enden = new ArrayList<>();
        Matcher m = SOLL_HABEN.matcher(zeile);
        while (m.find()) {
            enden.add(m.end());
        }
        if (enden.size() != 2 && enden.size() != 4) {
            return null;
        }
        List<SpaltenKante> layout = new ArrayList<>();
        String kopf = saldoZeile == null ? zeile : saldoZeile;
        Matcher eb = EB_WERT.matcher(kopf);
        if (eb.find()) {
            layout.add(new SpaltenKante(Spalte.EB, eb.end()));
        }
        if (enden.size() == 4) {
            layout.add(new SpaltenKante(Spalte.MONAT_SOLL, enden.get(0)));
            layout.add(new SpaltenKante(Spalte.MONAT_HABEN, enden.get(1)));
            layout.add(new SpaltenKante(Spalte.KUM_SOLL, enden.get(2)));
            layout.add(new SpaltenKante(Spalte.KUM_HABEN, enden.get(3)));
        } else {
            String klein = kopf.toLowerCase(Locale.ROOT);
            boolean kumuliert = klein.contains("kum") || klein.contains("jahr");
            layout.add(new SpaltenKante(kumuliert ? Spalte.KUM_SOLL : Spalte.MONAT_SOLL, enden.get(0)));
            layout.add(new SpaltenKante(kumuliert ? Spalte.KUM_HABEN : Spalte.MONAT_HABEN, enden.get(1)));
        }
        Matcher saldo = SALDO.matcher(kopf);
        if (saldo.find()) {
            layout.add(new SpaltenKante(Spalte.SALDO, saldo.end()));
        }
        return layout;
    }

    // ==================== Kopfdaten ====================

    private static BwaDokumentArt art(String kopf) {
        String text = kopf.toLowerCase(Locale.GERMAN).replaceAll("\\h++", " ");
        if (text.contains("summen und salden") || text.contains("summen- und salden")
                || text.contains("summen-/salden") || text.contains("saldenliste")) {
            return BwaDokumentArt.SUMMEN_SALDEN;
        }
        if (text.contains("vorjahresvergleich") || text.contains("betriebswirtschaftliche auswertung")
                || text.contains("bwa-nr") || text.contains("bwa-form") || text.contains("kurzbericht")) {
            return BwaDokumentArt.AUSWERTUNG;
        }
        return BwaDokumentArt.UNBEKANNT;
    }

    /** [Monat, Jahr] oder {@code null}. Ausgeschriebene Monatsnamen gehen vor Abkürzungen. */
    private static int[] monatUndJahr(String kopf) {
        for (Pattern muster : List.of(MONAT_LANG, MONAT_KURZ)) {
            Matcher m = muster.matcher(kopf);
            if (m.find()) {
                return new int[]{monatsnummer(m.group(1)), Integer.parseInt(m.group(2))};
            }
        }
        return null;
    }

    private static int monatsnummer(String name) {
        String n = name.toLowerCase(Locale.GERMAN).replace("ä", "ae");
        return switch (n.substring(0, 3)) {
            case "jan" -> 1;
            case "feb" -> 2;
            case "mae", "mrz" -> 3;
            case "apr" -> 4;
            case "mai" -> 5;
            case "jun" -> 6;
            case "jul" -> 7;
            case "aug" -> 8;
            case "sep" -> 9;
            case "okt" -> 10;
            case "nov" -> 11;
            default -> 12;
        };
    }

    private static BwaKontenrahmen kontenrahmen(String kopf, List<Zeile> konten) {
        Matcher skr = SKR.matcher(kopf);
        if (skr.find()) {
            return "3".equals(skr.group(1)) ? BwaKontenrahmen.SKR03 : BwaKontenrahmen.SKR04;
        }
        int skr03 = 0;
        int skr04 = 0;
        boolean hat6 = false;
        boolean hat8 = false;
        for (Zeile zeile : konten) {
            if (zeile.konto().length() != 4) {
                continue;
            }
            int nr = Integer.parseInt(zeile.konto());
            hat6 |= nr >= 6000 && nr <= 6999;
            hat8 |= nr >= 8000 && nr <= 8999;
            String text = normalisiere(zeile.bezeichnung());
            if (text.contains("ERLOES") || text.contains("UMSATZ") || text.contains("UMSAETZE")) {
                skr03 += zwischen(nr, 8000, 8999);
                skr04 += zwischen(nr, 4000, 4999);
            }
            if (text.contains("LOHN") || text.contains("LOEHNE") || text.contains("GEHALT") || text.contains("GEHAELTER")) {
                skr03 += zwischen(nr, 4100, 4199);
                skr04 += zwischen(nr, 6000, 6199);
            }
            if (text.contains("KFZ") || text.contains("FAHRZEUG")) {
                skr03 += zwischen(nr, 4500, 4599);
                skr04 += zwischen(nr, 6500, 6599);
            }
            if (text.contains("PRIVAT")) {
                skr03 += zwischen(nr, 1800, 1899);
                skr04 += zwischen(nr, 2100, 2199);
            }
        }
        if (skr03 != skr04) {
            return skr03 > skr04 ? BwaKontenrahmen.SKR03 : BwaKontenrahmen.SKR04;
        }
        if (hat6 != hat8) {
            return hat6 ? BwaKontenrahmen.SKR04 : BwaKontenrahmen.SKR03;
        }
        return BwaKontenrahmen.UNBEKANNT;
    }

    private static int zwischen(int nr, int von, int bis) {
        return nr >= von && nr <= bis ? 1 : 0;
    }

    private static String normalisiere(String text) {
        return text.toUpperCase(Locale.GERMAN)
                .replace("Ä", "AE").replace("Ö", "OE").replace("Ü", "UE").replace("ß", "SS");
    }

    private static BigDecimal nz(BigDecimal wert) {
        return wert == null ? BigDecimal.ZERO : wert;
    }
}
