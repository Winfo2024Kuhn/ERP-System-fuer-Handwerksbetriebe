package org.example.kalkulationsprogramm.service.signatur;

import static org.example.kalkulationsprogramm.service.signatur.SignaturBausteine.*;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.BANNER;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.FIRMA;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.LOGO;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.NAME;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.POSITION;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.SLOGAN;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ZUSATZ;

import java.util.List;

/** Aufbau „Mit Banner“: Werbebanner unter dem Kontakt. */
final class AufbauBanner {

    private AufbauBanner() {
    }

    static String html(SignaturWerte w) {
        String kopf = angabe(w, NAME, schriftStil(w, 18, 24) + "font-weight:bold;color:" + w.farbe() + ";")
                + angabe(w, POSITION, schriftStil(w, 14, 21) + "color:" + TEXT + ";")
                + abteilungUndFirma(w, 14);
        String inhalt = stapel(w, List.of(Teil.fest(kopf), Teil.fest(kontaktZeilenMitKuerzel(w, 13)), Teil.fest(sozialeKnoepfe(w))), 10);
        String logo = w.hat(LOGO) ? "<td" + w.wenn(LOGO) + " valign=\"top\" style=\"vertical-align:top;padding-left:32px;\">"
                + bild(w, LOGO, 120, alt(w, FIRMA, "Logo"), "") + "</td>" : "";
        String oben = tabelle("<tr><td valign=\"top\" style=\"vertical-align:top;\">" + inhalt + "</td>" + logo + "</tr>");
        String unten = stapel(w, List.of(new Teil(slogan(w, 13), SLOGAN), new Teil(kleingedrucktes(w), ZUSATZ)), 6);
        String wenn = w.wenn(BANNER);
        return tabelle("<tr><td>" + oben + "</td></tr>"
                + (w.hat(BANNER) ? abstand(16, wenn) + "<tr" + wenn + "><td>" + banner(w) + "</td></tr>" : "")
                + (unten.isEmpty() ? "" : abstand(12) + "<tr><td>" + unten + "</td></tr>"),
                "font-family:" + w.schrift() + ";max-width:560px;");
    }

    private static String banner(SignaturWerte w) {
        String bild = bild(w, BANNER, 560, w.hat(FIRMA) ? "Banner " + w.html(FIRMA) : "Banner",
                "width:100%;max-width:560px;border-radius:6px;");
        return w.bannerLink().isEmpty() ? bild
                : "<a href=\"" + SignaturSicherheit.escape(w.bannerLink()) + "\" style=\"text-decoration:none;\">" + bild + "</a>";
    }
}
