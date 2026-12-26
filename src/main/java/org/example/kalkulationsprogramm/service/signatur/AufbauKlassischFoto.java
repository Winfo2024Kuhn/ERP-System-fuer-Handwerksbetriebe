package org.example.kalkulationsprogramm.service.signatur;

import static org.example.kalkulationsprogramm.service.signatur.SignaturBausteine.*;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.FIRMA;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.FOTO;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.LOGO;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.NAME;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.POSITION;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.SLOGAN;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ZUSATZ;

import java.util.List;

/** Aufbau „Klassisch mit Foto“: Foto und Logo links, Kontakt rechts. */
final class AufbauKlassischFoto {

    private AufbauKlassischFoto() {
    }

    static String html(SignaturWerte w) {
        String kopf = angabe(w, NAME, schriftStil(w, 20, 26) + "font-weight:bold;color:" + w.farbe() + ";")
                + angabe(w, POSITION, schriftStil(w, 15, 22) + "color:" + TEXT + ";")
                + abteilungUndFirma(w, 15);
        String kontakt = kontaktTabelle(w);
        String trennlinie = !kopf.isEmpty() && (!kontakt.isEmpty() || !w.sozialeLinks().isEmpty())
                ? tabelleVolleBreite(abstand(14) + "<tr><td style=\"border-top:1px solid " + LINIE
                        + ";height:1px;font-size:0;line-height:0;\">&nbsp;</td></tr>" + abstand(14))
                : "";
        String fuss = stapel(w, List.of(Teil.fest(sozialeKnoepfe(w)), new Teil(slogan(w, 13), SLOGAN),
                new Teil(kleingedrucktes(w), ZUSATZ)), 10);
        String fussBlock = fuss.isEmpty() ? ""
                : tabelle((kopf.isEmpty() && kontakt.isEmpty() ? "" : abstand(14)) + "<tr><td>" + fuss + "</td></tr>");
        return tabelle("<tr>" + bildSpalte(w) + "<td valign=\"middle\" style=\"vertical-align:middle;\">"
                + kopf + trennlinie + kontakt + fussBlock + "</td></tr>", "font-family:" + w.schrift() + ";");
    }

    private static String bildSpalte(SignaturWerte w) {
        if (!w.hat(FOTO) && !w.hat(LOGO)) {
            return "";
        }
        // In der Vorlage sitzt der Abstand an den Bildzeilen: Ohne Foto und Logo bleibt so keine leere Spalte stehen.
        String zelle = w.istVorlage() ? "<td align=\"center\" style=\"padding-right:30px;\">" : "<td align=\"center\">";
        String foto = w.hat(FOTO) ? "<tr" + w.wenn(FOTO) + ">" + zelle
                + bild(w, FOTO, 130, alt(w, NAME, "Foto"), "border-radius:12px;") + "</td></tr>" : "";
        String logo = w.hat(LOGO) ? "<tr" + w.wenn(LOGO) + ">" + zelle
                + bild(w, LOGO, 130, alt(w, FIRMA, "Logo"), "") + "</td></tr>" : "";
        String luecke = foto.isEmpty() || logo.isEmpty() ? "" : abstand(16, w.wenn(LOGO));
        return "<td valign=\"top\" style=\"vertical-align:top;" + (w.istVorlage() ? "" : "padding-right:30px;") + "\">"
                + tabelle(foto + luecke + logo) + "</td>";
    }

    private static String kontaktTabelle(SignaturWerte w) {
        StringBuilder zeilen = new StringBuilder();
        for (Kontakt k : kontakte(w)) {
            String wenn = w.wenn(k.wert());
            String kaestchen = tabelle("<tr><td width=\"20\" height=\"20\" align=\"center\" valign=\"middle\" style=\"width:20px;"
                    + "height:20px;background-color:" + w.farbe() + ";color:" + w.kontrast()
                    + ";font-family:Arial, Helvetica, sans-serif;font-size:11px;line-height:20px;font-weight:bold;text-align:center;"
                    + "border-radius:4px;\">" + k.kuerzel() + "</td></tr>");
            zeilen.append(zeilen.isEmpty() ? "" : abstand(6, wenn)).append("<tr").append(wenn).append(">")
                    .append("<td width=\"28\" valign=\"middle\" style=\"width:28px;vertical-align:middle;\">").append(kaestchen)
                    .append("</td><td valign=\"middle\" style=\"vertical-align:middle;").append(schriftStil(w, 14, 20))
                    .append("color:").append(GRAU).append(";\">").append(verlinkt(w, k, GRAU)).append("</td></tr>");
        }
        return zeilen.isEmpty() ? "" : tabelle(zeilen.toString());
    }
}
