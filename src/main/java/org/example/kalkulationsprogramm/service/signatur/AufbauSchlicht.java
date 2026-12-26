package org.example.kalkulationsprogramm.service.signatur;

import static org.example.kalkulationsprogramm.service.signatur.SignaturBausteine.*;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ABTEILUNG;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ADRESSE;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.FIRMA;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.LOGO;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.NAME;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.POSITION;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.SLOGAN;
import static org.example.kalkulationsprogramm.service.signatur.SignaturPlatzhalter.ZUSATZ;

import java.util.List;
import java.util.stream.Stream;

/** Aufbau „Schlicht“: nur Text, das Logo klein darunter. */
final class AufbauSchlicht {

    private AufbauSchlicht() {
    }

    static String html(SignaturWerte w) {
        List<Teil> person = Stream.of(NAME, POSITION, ABTEILUNG).filter(w::hat).map(p -> new Teil(p == NAME
                ? "<strong style=\"font-size:14px;color:" + w.farbe() + ";\">" + w.html(p) + "</strong>" : w.html(p), p)).toList();
        List<Teil> betrieb = Stream.of(FIRMA, ADRESSE).filter(w::hat).map(p -> new Teil(p == FIRMA
                ? "<strong>" + w.html(p) + "</strong>" : w.html(p), p)).toList();
        List<Teil> kontakt = kontakteOhneAdresse(w).stream().map(k -> new Teil("<span style=\"color:" + HELLGRAU + ";\">"
                + k.bezeichnung() + ":</span>&nbsp;" + verlinkt(w, k, TEXT), k.wert())).toList();
        String social = sozialeTextLinks(w);
        return stapel(w, List.of(absatz(w, person), absatz(w, betrieb), absatz(w, kontakt),
                Teil.fest(social.isEmpty() ? "" : zeile(social, textStil(w))),
                new Teil(slogan(w, 13), SLOGAN),
                new Teil(w.hat(LOGO) ? bild(w, LOGO, 120, alt(w, FIRMA, "Logo"), "") : "", LOGO),
                new Teil(kleingedrucktes(w), ZUSATZ)), 10, "font-family:" + w.schrift() + ";");
    }

    private static Teil absatz(SignaturWerte w, List<Teil> zeilen) {
        return Teil.fest(zeilen.isEmpty() ? "" : zeile(reihe(w, zeilen, UMBRUCH), textStil(w)));
    }

    private static String textStil(SignaturWerte w) {
        return schriftStil(w, 13, 20) + "color:" + TEXT + ";";
    }
}
