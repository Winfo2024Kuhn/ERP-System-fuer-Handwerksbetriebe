package org.example.kalkulationsprogramm.service.signatur;

import static org.example.kalkulationsprogramm.service.signatur.SignaturBausteine.*;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ADRESSE;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.FIRMA;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.LOGO;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.NAME;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.POSITION;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.SLOGAN;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ZUSATZ;

import java.util.List;
import java.util.stream.Stream;

/** Aufbau „Kompakt“: wenige Zeilen, Logo klein links. */
final class AufbauKompakt {

    private AufbauKompakt() {
    }

    static String html(SignaturWerte w) {
        List<Teil> kopfTeile = Stream.of(NAME, POSITION, FIRMA).filter(w::hat).map(p -> new Teil(p == NAME
                ? "<strong style=\"color:" + w.farbe() + ";\">" + w.html(p) + "</strong>"
                : "<span style=\"color:" + GRAU + ";\">" + w.html(p) + "</span>", p)).toList();
        String kopf = kopfTeile.isEmpty() ? "" : zeile(reihe(w, kopfTeile, STRICH), schriftStil(w, 14, 21) + "color:" + TEXT + ";");

        List<Teil> kontaktTeile = kontakteOhneAdresse(w).stream().map(k -> new Teil("<span style=\"color:" + w.farbe()
                + ";font-weight:bold;\">" + k.kuerzel() + "</span>&nbsp;" + verlinkt(w, k, GRAU), k.wert())).toList();
        String kontakt = kontaktTeile.isEmpty() ? ""
                : zeile(reihe(w, kontaktTeile, PUNKT), schriftStil(w, 12, 19) + "color:" + GRAU + ";");
        String adresse = angabe(w, ADRESSE, schriftStil(w, 12, 19) + "color:" + HELLGRAU + ";");
        String social = sozialeTextLinks(w);

        String text = stapel(w, List.of(Teil.fest(kopf + kontakt + adresse),
                Teil.fest(social.isEmpty() ? "" : zeile(social, schriftStil(w, 12, 19))),
                new Teil(slogan(w, 12), SLOGAN), new Teil(kleingedrucktes(w), ZUSATZ)), 4);
        String logo = w.hat(LOGO) ? "<td" + w.wenn(LOGO) + " valign=\"middle\" style=\"vertical-align:middle;padding-right:14px;\">"
                + bild(w, LOGO, 72, alt(w, FIRMA, "Logo"), "") + "</td>" : "";
        return tabelle("<tr>" + logo + "<td valign=\"middle\" style=\"vertical-align:middle;\">" + text + "</td></tr>",
                "font-family:" + w.schrift() + ";");
    }
}
