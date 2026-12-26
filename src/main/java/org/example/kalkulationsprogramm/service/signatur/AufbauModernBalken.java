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

/** Aufbau „Modern mit Farbbalken“: rundes Foto, farbiger Balken, Logo rechts. */
final class AufbauModernBalken {

    private AufbauModernBalken() {
    }

    static String html(SignaturWerte w) {
        String kopf = angabe(w, NAME, schriftStil(w, 19, 25) + "font-weight:bold;color:" + TEXT + ";")
                + angabe(w, POSITION, schriftStil(w, 12, 18)
                        + "font-weight:bold;letter-spacing:1px;text-transform:uppercase;color:" + w.farbe() + ";")
                + abteilungUndFirma(w, 13);
        String inhalt = stapel(w, List.of(Teil.fest(kopf), Teil.fest(kontaktZeilenMitKuerzel(w, 13)), Teil.fest(sozialeKnoepfe(w))), 10);
        String zellen = (w.hat(FOTO) ? "<td" + w.wenn(FOTO) + " valign=\"middle\" style=\"vertical-align:middle;padding-right:18px;\">"
                + bild(w, FOTO, 96, alt(w, NAME, "Foto"), "border-radius:50%;") + "</td>" : "")
                + "<td width=\"4\" style=\"width:4px;background-color:" + w.farbe() + ";font-size:0;line-height:0;\">&nbsp;</td>"
                + "<td valign=\"middle\" style=\"vertical-align:middle;padding-left:18px;\">" + inhalt + "</td>"
                + (w.hat(LOGO) ? "<td" + w.wenn(LOGO) + " valign=\"middle\" style=\"vertical-align:middle;padding-left:28px;\">"
                        + bild(w, LOGO, 110, alt(w, FIRMA, "Logo"), "") + "</td>" : "");
        String unten = stapel(w, List.of(new Teil(slogan(w, 13), SLOGAN), new Teil(kleingedrucktes(w), ZUSATZ)), 6);
        return tabelle("<tr><td>" + tabelle("<tr>" + zellen + "</tr>") + "</td></tr>"
                + (unten.isEmpty() ? "" : abstand(14) + "<tr><td>" + unten + "</td></tr>"), "font-family:" + w.schrift() + ";");
    }
}
