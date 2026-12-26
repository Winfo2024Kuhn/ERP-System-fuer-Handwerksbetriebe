package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.LinkedHashSet;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PersonWerteTest {

    private static final SignaturDaten FIRMA = SignaturDaten.builder().firma("Mustermann Metallbau GmbH")
            .telefon("01234 567890").email("info@mustermann-metallbau.example").build();

    private static Firmenstandard standard(boolean handy, boolean festnetz) {
        return new Firmenstandard(FIRMA, handy, festnetz);
    }

    private static FrontendUserProfile profil(String... abteilungen) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setTelefon("0170 1234567");
        m.setFestnetz("01234 111");
        m.setEmail("privat@example.org");
        m.setAbteilungen(new LinkedHashSet<>(Arrays.stream(abteilungen).map(name -> {
            Abteilung a = new Abteilung();
            a.setId((long) name.hashCode());
            a.setName(name);
            return a;
        }).toList()));
        FrontendUserProfile p = new FrontendUserProfile();
        p.setDisplayName("max");
        p.setMitarbeiter(m);
        return p;
    }

    @Test
    @DisplayName("Schalter aus: keine Nummer und nie die E-Mail aus dem Mitarbeiter")
    void ohneSchalterFirmenwerte() {
        assertThat(PersonWerte.vorgabe(profil("Werkstatt"), standard(false, false))).isEqualTo(new SignaturPerson(
                "Max Mustermann", "", "Werkstatt", "01234 567890", "", "info@mustermann-metallbau.example", ""));
    }

    @Test
    @DisplayName("Schalter an: Handy und Festnetz des Mitarbeiters; fehlt das Festnetz, gilt die Firmennummer")
    void mitSchaltern() {
        SignaturPerson v = PersonWerte.vorgabe(profil(), standard(true, true));
        assertThat(v.mobil()).isEqualTo("0170 1234567");
        assertThat(v.telefon()).isEqualTo("01234 111");

        FrontendUserProfile ohneFestnetz = profil();
        ohneFestnetz.getMitarbeiter().setFestnetz(" ");
        assertThat(PersonWerte.vorgabe(ohneFestnetz, standard(true, true)).telefon()).isEqualTo("01234 567890");
    }

    @Test
    @DisplayName("Mehrere Abteilungen: keine, denn das Programm kann nicht wissen, welche")
    void mehrereAbteilungen() {
        assertThat(PersonWerte.vorgabe(profil("Werkstatt", "Büro"), standard(false, false)).abteilung()).isEmpty();
    }

    @Test
    @DisplayName("Ohne Mitarbeiter: Anzeigename; das Postfach schlägt die Firmenadresse")
    void ohneMitarbeiter() {
        FrontendUserProfile p = new FrontendUserProfile();
        p.setDisplayName("Erika Musterfrau");
        EmailAbsender postfach = new EmailAbsender();
        postfach.setEmailAdresse("erika@mustermann-metallbau.example");
        p.setEmailAbsender(postfach);

        SignaturPerson v = PersonWerte.vorgabe(p, standard(true, true));

        assertThat(v.name()).isEqualTo("Erika Musterfrau");
        assertThat(v.email()).isEqualTo("erika@mustermann-metallbau.example");
        assertThat(v.mobil()).isEmpty();
    }

    @Test
    @DisplayName("null = automatisch, leer = bewusst leer")
    void eigeneVorVorgabe() {
        SignaturPerson vorgabe = new SignaturPerson("Max", "", "Werkstatt", "1", "2", "3", "");
        SignaturPerson eigene = new SignaturPerson(null, "Meister", "", null, "", null, null);

        assertThat(PersonWerte.wirksam(eigene, vorgabe)).isEqualTo(new SignaturPerson("Max", "Meister", "", "1", "", "3", ""));
        assertThat(eigene.angepasst()).isTrue();
        assertThat(SignaturPerson.AUTOMATISCH.angepasst()).isFalse();
    }
}
