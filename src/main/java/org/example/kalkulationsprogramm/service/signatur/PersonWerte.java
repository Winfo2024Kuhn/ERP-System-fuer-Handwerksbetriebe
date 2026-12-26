package org.example.kalkulationsprogramm.service.signatur;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.SignaturPersonAngaben;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;

/**
 * Regel für die persönlichen Angaben einer Signatur: eigener Wert vor Vorgabe. Ohne Datenbank, damit sich jede Regel
 * einzeln testen lässt.
 */
final class PersonWerte {

    private PersonWerte() {
    }

    /**
     * Automatische Werte. Telefonnummern des Mitarbeiters nur, wenn der Admin den Schalter eingeschaltet hat – es sind
     * oft private Nummern (Art. 25 Abs. 2 DSGVO). {@code Mitarbeiter.email} wird nie benutzt, sie ist oft privat.
     */
    static SignaturPerson vorgabe(FrontendUserProfile profil, Firmenstandard standard) {
        Mitarbeiter m = profil.getMitarbeiter();
        String festnetz = m != null && standard.festnetzAusMitarbeiter() ? text(m.getFestnetz()) : "";
        return new SignaturPerson(name(profil, m), "", abteilung(m),
                festnetz.isEmpty() ? standard.daten().telefon() : festnetz,
                m != null && standard.handyAusMitarbeiter() ? text(m.getTelefon()) : "",
                email(profil.getEmailAbsender(), standard), "");
    }

    private static String name(FrontendUserProfile profil, Mitarbeiter m) {
        String name = m == null ? "" : (text(m.getVorname()) + " " + text(m.getNachname())).strip();
        return name.isEmpty() ? text(profil.getDisplayName()) : name;
    }

    /** Nur bei genau einer Abteilung ist klar, welche in die Signatur gehört. */
    private static String abteilung(Mitarbeiter m) {
        return m == null || m.getAbteilungen() == null || m.getAbteilungen().size() != 1 ? ""
                : text(m.getAbteilungen().iterator().next().getName());
    }

    private static String email(EmailAbsender postfach, Firmenstandard standard) {
        String adresse = postfach == null ? "" : text(postfach.getEmailAdresse());
        return adresse.isEmpty() ? standard.daten().email() : adresse;
    }

    /** Was wirklich in der Signatur steht. */
    static SignaturPerson wirksam(SignaturPerson eigene, SignaturPerson vorgabe) {
        return new SignaturPerson(oder(eigene.name(), vorgabe.name()), oder(eigene.position(), vorgabe.position()),
                oder(eigene.abteilung(), vorgabe.abteilung()), oder(eigene.telefon(), vorgabe.telefon()),
                oder(eigene.mobil(), vorgabe.mobil()), oder(eigene.email(), vorgabe.email()),
                oder(eigene.fotoUrl(), vorgabe.fotoUrl()));
    }

    /** Firmenstandard mit den persönlichen Angaben. */
    static SignaturDaten einsetzen(SignaturDaten standard, SignaturPerson person) {
        return standard.toBuilder().name(person.name()).position(person.position()).abteilung(person.abteilung())
                .telefon(person.telefon()).mobil(person.mobil()).email(person.email()).fotoUrl(person.fotoUrl()).build();
    }

    static SignaturPerson eigene(SignaturPersonAngaben a) {
        return a == null ? SignaturPerson.AUTOMATISCH : new SignaturPerson(a.getName(), a.getPosition(), a.getAbteilung(),
                a.getTelefon(), a.getMobil(), a.getEmail(), a.getFotoUrl());
    }

    static void uebertrage(SignaturPerson person, SignaturPersonAngaben ziel) {
        ziel.setName(person.name());
        ziel.setPosition(person.position());
        ziel.setAbteilung(person.abteilung());
        ziel.setTelefon(person.telefon());
        ziel.setMobil(person.mobil());
        ziel.setEmail(person.email());
        ziel.setFotoUrl(person.fotoUrl());
    }

    private static String oder(String eigener, String vorgabe) {
        return eigener == null ? vorgabe : eigener;
    }

    private static String text(String wert) {
        return wert == null ? "" : wert.strip();
    }
}
