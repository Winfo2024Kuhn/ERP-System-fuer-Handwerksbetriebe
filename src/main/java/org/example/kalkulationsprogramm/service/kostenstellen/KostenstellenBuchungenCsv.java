package org.example.kalkulationsprogramm.service.kostenstellen;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungDto;

/**
 * Baut die Buchungsliste einer Kostenstelle als CSV für Excel: UTF-8 mit BOM, Trennzeichen
 * {@code ;}, Zeilenende CRLF, deutsches Dezimalkomma ohne Tausenderpunkt, Datum {@code dd.MM.yyyy}.
 *
 * <p>Schutz vor Formeln (CSV-Injection): Textzellen aus Nutzereingaben, die mit {@code =},
 * {@code +}, {@code -}, {@code @} (auch hinter führendem Leerraum), Tab oder Wagenrücklauf beginnen, bekommen ein Hochkomma
 * vorangestellt. Zahlen und Datum erzeugt das Programm selbst; negative Beträge bleiben deshalb
 * Zahlen. Jede Zelle steht in Anführungszeichen, enthaltene Anführungszeichen werden verdoppelt.</p>
 */
public final class KostenstellenBuchungenCsv {

    private static final String KOPF = "Datum;Lieferant;Nummer;Beschreibung;Art;Betrag netto;Betrag im Zeitraum;"
            + "Anteil %;Verteilt über Jahre";
    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final byte[] BOM = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };
    private static final int NAME_MAX = 50;

    private KostenstellenBuchungenCsv() {
    }

    public static byte[] erstelle(List<KostenstellenBuchungDto> buchungen) {
        StringBuilder csv = new StringBuilder();
        for (String spalte : KOPF.split(";")) {
            zelle(csv, spalte);
        }
        zeilenende(csv);
        for (KostenstellenBuchungDto b : buchungen) {
            zelle(csv, b.datum() == null ? "" : DATUM.format(b.datum()));
            zelle(csv, entschaerft(b.lieferantName()));
            zelle(csv, entschaerft(b.nummer()));
            zelle(csv, entschaerft(b.beschreibung()));
            zelle(csv, "LIEFERANT_DOKUMENT".equals(b.quelle()) ? "Lieferantenrechnung" : "Beleg & Kasse");
            zelle(csv, zahl(b.betrag()));
            zelle(csv, zahl(b.betragImZeitraum()));
            zelle(csv, b.prozent() == null ? "" : prozent(b.prozent()));
            zelle(csv, b.streckungJahre() == null ? "" : String.valueOf(b.streckungJahre()));
            zeilenende(csv);
        }
        byte[] text = csv.toString().getBytes(StandardCharsets.UTF_8);
        byte[] datei = new byte[BOM.length + text.length];
        System.arraycopy(BOM, 0, datei, 0, BOM.length);
        System.arraycopy(text, 0, datei, BOM.length, text.length);
        return datei;
    }

    /**
     * Dateiname {@code Kostenstelle-<Name>-<Jahr|alle>.csv} nur aus {@code A–Z a–z 0–9 _ -}, damit
     * er gefahrlos in der Kopfzeile {@code Content-Disposition} stehen kann.
     */
    public static String dateiname(String bezeichnung, Integer jahr) {
        String name = bezeichnung == null ? "" : bezeichnung
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
                .replace("Ä", "Ae").replace("Ö", "Oe").replace("Ü", "Ue")
                .replaceAll("[^A-Za-z0-9-]++", "_");
        if (name.length() > NAME_MAX) {
            name = name.substring(0, NAME_MAX);
        }
        name = name.replaceAll("^_++", "").replaceAll("_++$", "");
        return "Kostenstelle-" + (name.isEmpty() ? "" : name + "-") + (jahr == null ? "alle" : jahr) + ".csv";
    }

    private static void zelle(StringBuilder csv, String wert) {
        if (!csv.isEmpty() && csv.charAt(csv.length() - 1) != '\n') {
            csv.append(';');
        }
        csv.append('"').append(wert.replace("\"", "\"\"")).append('"');
    }

    private static void zeilenende(StringBuilder csv) {
        csv.append("\r\n");
    }

    private static String entschaerft(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        // Excel übergeht führenden Leerraum: " =1+1" wäre sonst weiter eine Formel
        String ohneLeerraum = text.stripLeading();
        char erstes = text.charAt(0);
        boolean formel = erstes == '\t' || erstes == '\r'
                || (!ohneLeerraum.isEmpty() && "=+-@".indexOf(ohneLeerraum.charAt(0)) >= 0);
        return formel ? "'" + text : text;
    }

    private static String zahl(BigDecimal betrag) {
        return betrag == null ? "" : betrag.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static String prozent(double prozent) {
        return BigDecimal.valueOf(prozent).stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
