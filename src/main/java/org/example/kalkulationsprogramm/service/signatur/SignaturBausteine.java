package org.example.kalkulationsprogramm.service.signatur;

import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ABTEILUNG;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ADRESSE;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.EMAIL;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.EMAIL_LINK;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.FAX;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.FIRMA;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.MOBIL;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.MOBIL_LINK;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.SLOGAN;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.TELEFON;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.TELEFON_LINK;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.WEBSITE;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.WEBSITE_LINK;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ZUSATZ;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Gemeinsame Teile der Signatur-Aufbauten. E-Mail-Programme verstehen nur wenig HTML und CSS, darum: verschachtelte
 * Tabellen, Inline-Styles, feste Bildbreiten, keine SVG-Icons. Leere Angaben fallen ersatzlos weg.
 */
final class SignaturBausteine {

    static final String TEXT = "#292524";
    static final String GRAU = "#57534e";
    static final String HELLGRAU = "#78716c";
    static final String LINIE = "#e7e5e4";
    static final String TRENNER = "#d6d3d1";
    static final String STRICH = "<span style=\"color:" + TRENNER + ";\">&nbsp;|&nbsp;</span>";
    static final String PUNKT = "<span style=\"color:" + TRENNER + ";\">&nbsp;·&nbsp;</span>";
    static final String UMBRUCH = "<br>";

    /** Eine Kontaktangabe; {@code link} darf fehlen. */
    record Kontakt(String kuerzel, String bezeichnung, SignaturPlatzhalter wert, SignaturPlatzhalter link) {
    }

    /** Ein Stück HTML und die Angabe, ohne die es wegfällt ({@code null} = steht immer da). */
    record Teil(String html, SignaturPlatzhalter wenn) {
        static Teil fest(String html) {
            return new Teil(html, null);
        }
    }

    private static final List<Kontakt> KONTAKTE = List.of(
            new Kontakt("T", "Tel.", TELEFON, TELEFON_LINK),
            new Kontakt("M", "Mobil", MOBIL, MOBIL_LINK),
            new Kontakt("F", "Fax", FAX, null),
            new Kontakt("@", "E-Mail", EMAIL, EMAIL_LINK),
            new Kontakt("W", "Web", WEBSITE, WEBSITE_LINK),
            new Kontakt("A", "Adresse", ADRESSE, null));

    private SignaturBausteine() {
    }

    static List<Kontakt> kontakte(SignaturWerte w) {
        return KONTAKTE.stream().filter(k -> w.hat(k.wert())).toList();
    }

    static List<Kontakt> kontakteOhneAdresse(SignaturWerte w) {
        return kontakte(w).stream().filter(k -> k.wert() != ADRESSE).toList();
    }

    static String tabelle(String inhalt) {
        return tabelle(inhalt, "");
    }

    static String tabelle(String inhalt, String stil) {
        return "<table cellpadding=\"0\" cellspacing=\"0\" border=\"0\" role=\"presentation\""
                + " style=\"border-collapse:collapse;" + stil + "\">" + inhalt + "</table>";
    }

    static String tabelleVolleBreite(String inhalt) {
        return "<table cellpadding=\"0\" cellspacing=\"0\" border=\"0\" role=\"presentation\" width=\"100%\""
                + " style=\"border-collapse:collapse;width:100%;\">" + inhalt + "</table>";
    }

    static String abstand(int hoehe) {
        return abstand(hoehe, "");
    }

    static String abstand(int hoehe, String wenn) {
        return "<tr" + wenn + "><td height=\"" + hoehe + "\" style=\"height:" + hoehe
                + "px;font-size:0;line-height:0;\">&nbsp;</td></tr>";
    }

    static String verlinkt(SignaturWerte w, Kontakt k, String farbe) {
        String href = k.link() == null ? "" : w.html(k.link());
        return href.isEmpty()
                ? "<span style=\"color:" + farbe + ";\">" + w.html(k.wert()) + "</span>"
                : "<a href=\"" + href + "\" style=\"color:" + farbe + ";text-decoration:none;\">" + w.html(k.wert()) + "</a>";
    }

    static String zeile(String inhalt, String stil) {
        return zeile(inhalt, stil, "");
    }

    static String zeile(String inhalt, String stil, String wenn) {
        return "<p" + wenn + " style=\"margin:0;" + stil + "\">" + inhalt + "</p>";
    }

    static String schriftStil(SignaturWerte w, int groesse, int zeilenhoehe) {
        return "font-family:" + w.schrift() + ";font-size:" + groesse + "px;line-height:" + zeilenhoehe + "px;";
    }

    /** Zeile mit einer einzelnen Angabe; leer, wenn die Angabe fehlt. */
    static String angabe(SignaturWerte w, SignaturPlatzhalter p, String stil) {
        return w.hat(p) ? zeile(w.html(p), stil, w.wenn(p)) : "";
    }

    static String bild(SignaturWerte w, SignaturPlatzhalter bild, int breite, String alt, String extraStil) {
        return "<img src=\"" + w.html(bild) + "\" width=\"" + breite + "\" alt=\"" + alt + "\" style=\"display:block;width:"
                + breite + "px;max-width:" + breite + "px;height:auto;border:0;outline:none;text-decoration:none;" + extraStil + "\">";
    }

    /** Ersatztext eines Bildes: die Angabe, sonst ein festes Wort. */
    static String alt(SignaturWerte w, SignaturPlatzhalter p, String sonst) {
        return w.hat(p) ? w.html(p) : sonst;
    }

    static String kleingedrucktes(SignaturWerte w) {
        if (!w.hat(ZUSATZ)) {
            return "";
        }
        String zeilen = w.wert(ZUSATZ).lines().map(String::strip).filter(z -> !z.isEmpty())
                .map(SignaturSicherheit::escape).collect(Collectors.joining(UMBRUCH));
        return zeile(zeilen, schriftStil(w, 11, 16) + "color:" + HELLGRAU + ";");
    }

    static String slogan(SignaturWerte w, int groesse) {
        return w.hat(SLOGAN) ? zeile(w.html(SLOGAN),
                schriftStil(w, groesse, groesse + 7) + "font-style:italic;color:" + w.farbe() + ";") : "";
    }

    /** Teile untereinander mit Abstand; leere fallen weg. */
    static String stapel(SignaturWerte w, List<Teil> teile, int luecke, String stil) {
        List<Teil> gefuellt = teile.stream().filter(t -> !t.html().isEmpty()).toList();
        if (gefuellt.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Teil teil : gefuellt) {
            String wenn = w.wenn(teil.wenn());
            sb.append(sb.isEmpty() ? "" : abstand(luecke, wenn)).append("<tr").append(wenn).append("><td>")
                    .append(teil.html()).append("</td></tr>");
        }
        return tabelle(sb.toString(), stil);
    }

    static String stapel(SignaturWerte w, List<Teil> teile, int luecke) {
        return stapel(w, teile, luecke, "");
    }

    /**
     * Teile nebeneinander bzw. mit Zeilenumbruch. In der Vorlage steckt der Trenner im jeweiligen Teil, damit er mit
     * ihm wegfällt – ein sichtbarer Trenner außerdem, wenn schon die erste Angabe fehlt.
     */
    static String reihe(SignaturWerte w, List<Teil> teile, String trenner) {
        if (!w.istVorlage()) {
            return teile.stream().map(Teil::html).collect(Collectors.joining(trenner));
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < teile.size(); i++) {
            Teil teil = teile.get(i);
            String davor = i == 0 ? "" : UMBRUCH.equals(trenner) ? trenner
                    : "<span" + w.wenn(teile.get(0).wenn()) + ">" + trenner + "</span>";
            sb.append("<span").append(w.wenn(teil.wenn())).append(">").append(davor).append(teil.html()).append("</span>");
        }
        return sb.toString();
    }

    /** Die vorhandenen der genannten Angaben als Teile. */
    static List<Teil> teile(SignaturWerte w, SignaturPlatzhalter... angaben) {
        return Stream.of(angaben).filter(w::hat).map(p -> new Teil(w.html(p), p)).toList();
    }

    static String abteilungUndFirma(SignaturWerte w, int groesse) {
        List<Teil> teile = teile(w, ABTEILUNG, FIRMA);
        return teile.isEmpty() ? "" : zeile(reihe(w, teile, STRICH), schriftStil(w, groesse, groesse + 8) + "color:" + GRAU + ";");
    }

    static String kontaktZeilenMitKuerzel(SignaturWerte w, int groesse) {
        return kontakte(w).stream().map(k -> zeile(
                "<span style=\"color:" + w.farbe() + ";font-weight:bold;\">" + k.kuerzel() + "</span>&nbsp;&nbsp;" + verlinkt(w, k, GRAU),
                schriftStil(w, groesse, groesse + 8) + "color:" + GRAU + ";", w.wenn(k.wert()))).collect(Collectors.joining());
    }

    /** Kleine farbige Knöpfe mit Text – funktionieren ohne Bilder in jedem Programm. */
    static String sozialeKnoepfe(SignaturWerte w) {
        if (w.sozialeLinks().isEmpty()) {
            return "";
        }
        String zellen = w.sozialeLinks().stream().map(link -> "<td style=\"background-color:" + w.farbe()
                + ";border-radius:4px;padding:4px 9px;\"><a href=\"" + SignaturSicherheit.escape(link.href()) + "\" style=\"color:"
                + w.kontrast() + ";text-decoration:none;font-size:11px;font-weight:bold;font-family:" + w.schrift() + ";\">"
                + link.titel() + "</a></td>")
                .collect(Collectors.joining("<td width=\"6\" style=\"width:6px;font-size:0;line-height:0;\">&nbsp;</td>"));
        return tabelle("<tr>" + zellen + "</tr>");
    }

    /** Soziale Netzwerke als schlichte Textlinks („Facebook · Instagram“). */
    static String sozialeTextLinks(SignaturWerte w) {
        return w.sozialeLinks().stream().map(link -> "<a href=\"" + SignaturSicherheit.escape(link.href()) + "\" style=\"color:"
                + w.farbe() + ";text-decoration:none;font-weight:bold;\">" + link.titel() + "</a>")
                .collect(Collectors.joining(PUNKT));
    }
}
