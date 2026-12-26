package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.domain.SignaturPersonAngaben;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.signatur.AutomatischeMailSignaturDto;
import org.example.kalkulationsprogramm.dto.signatur.FirmenstandardDto;
import org.example.kalkulationsprogramm.dto.signatur.PersonSignatur;
import org.example.kalkulationsprogramm.dto.signatur.SignaturBenutzerDto;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.repository.EmailSignatureRepository;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Firmenstandard, Abgleich, persönliche Angaben und automatische E-Mails mit echter Datenbank (H2). */
@DataJpaTest(showSql = false)
@Import({ FirmenstandardService.class, SignaturVorbelegung.class, SignaturAbgleich.class, PersonSignaturService.class,
        AutomatischeMailSignaturService.class, EmailSignatureService.class, SignaturAbgleichJpaTest.Uhr.class })
class SignaturAbgleichJpaTest {

    @TestConfiguration
    static class Uhr {
        @Bean
        Clock clock() {
            return Clock.systemDefaultZone();
        }
    }

    private static final SignaturDaten FIRMA = SignaturDaten.builder().vorlage("kompakt").firma("Mustermann Metallbau GmbH")
            .telefon("01234 567890").email("info@mustermann-metallbau.example").build();

    @Autowired TestEntityManager em;
    @Autowired FirmenstandardService firmenstandard;
    @Autowired SignaturAbgleich abgleich;
    @Autowired PersonSignaturService personen;
    @Autowired AutomatischeMailSignaturService automatisch;
    @Autowired EmailSignatureRepository signaturen;

    private FrontendUserProfile benutzer(String name, boolean aktiv) {
        FrontendUserProfile p = new FrontendUserProfile();
        p.setDisplayName(name);
        p.setActive(aktiv);
        return em.persist(p);
    }

    private EmailSignature alte(FrontendUserProfile besitzer, String datenJson) {
        EmailSignature s = new EmailSignature();
        s.setName("Alte");
        s.setHtml("<p>Alt</p>");
        s.setBesitzer(besitzer);
        s.setVorlageDaten(datenJson);
        return em.persist(s);
    }

    private FirmenstandardDto.Gespeichert speichere(SignaturDaten daten, Long version) {
        FirmenstandardDto.Gespeichert g = firmenstandard.speichern(new FirmenstandardDto.Speichern(daten, false, false, version), "Chef Mustermann");
        em.flush();
        em.clear();
        return g;
    }

    private EmailSignature standardSignatur(FrontendUserProfile p) {
        return em.find(FrontendUserProfile.class, p.getId()).getDefaultSignature();
    }

    @Test
    @DisplayName("Ohne Firmenstandard ändert der Abgleich nichts")
    void ohneStandard() {
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        max.setDefaultSignature(alte(max, null));
        em.flush();

        assertThat(abgleich.alle()).isZero();
        assertThat(abgleich.benutzer(List.of(max.getId()))).isZero();
        assertThat(standardSignatur(max).getHtml()).isEqualTo("<p>Alt</p>");
        PersonSignatur ich = personen.laden(max.getId());
        assertThat(ich.firmenstandardVorhanden()).isFalse();
        assertThat(ich.html()).contains("Alt");
        assertThatThrownBy(() -> personen.speichern(max.getId(), SignaturPerson.AUTOMATISCH))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @DisplayName("Erstes Speichern: jeder aktive Benutzer hat danach eine erzeugte Signatur, Altes bleibt liegen")
    void erstesSpeichern() {
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        FrontendUserProfile weg = benutzer("Erika Musterfrau", false);
        EmailSignature alt = alte(max, "{\"position\":\"Metallbaumeister\",\"mobil\":\"0170 1234567\",\"telefon\":\"01234/567890\"}");
        max.setDefaultSignature(alt);
        OutOfOfficeSchedule geplant = notiz(alt, LocalDate.now().plusDays(3));
        OutOfOfficeSchedule vorbei = notiz(alt, LocalDate.now().minusDays(3));

        FirmenstandardDto.Gespeichert g = speichere(FIRMA, null);

        assertThat(g.aktualisiert()).isEqualTo(1);
        assertThat(g.standard().vorhanden()).isTrue();
        assertThat(g.standard().geaendertVon()).isEqualTo("Chef Mustermann");
        EmailSignature neu = standardSignatur(max);
        assertThat(neu.isAusFirmenstandard()).isTrue();
        assertThat(neu.getHtml()).contains("Max Mustermann", "Metallbaumeister", "0170 1234567", "Mustermann Metallbau GmbH");
        assertThat(standardSignatur(weg)).isNull();
        assertThat(em.find(EmailSignature.class, alt.getId()).getHtml()).isEqualTo("<p>Alt</p>");
        assertThat(em.find(OutOfOfficeSchedule.class, geplant.getId()).getSignature().getId()).isEqualTo(neu.getId());
        assertThat(em.find(OutOfOfficeSchedule.class, vorbei.getId()).getSignature().getId()).isEqualTo(alt.getId());
        // Gleiche Nummer wie die Firma: bleibt automatisch.
        assertThat(personen.laden(max.getId()).eigene())
                .isEqualTo(new SignaturPerson(null, "Metallbaumeister", null, null, "0170 1234567", null, null));
    }

    private OutOfOfficeSchedule notiz(EmailSignature s, LocalDate bis) {
        OutOfOfficeSchedule o = new OutOfOfficeSchedule();
        o.setTitle("Urlaub");
        o.setStartAt(bis.minusDays(1));
        o.setEndAt(bis);
        o.setSignature(s);
        return em.persist(o);
    }

    @Test
    @DisplayName("Aus einer fremden, vom Admin zugewiesenen Signatur werden keine Personendaten übernommen")
    void fremdeSignaturNicht() {
        FrontendUserProfile chef = benutzer("Chef Mustermann", true);
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        max.setDefaultSignature(alte(chef, "{\"name\":\"Chef Mustermann\",\"position\":\"Geschäftsführer\"}"));

        speichere(FIRMA, null);

        assertThat(standardSignatur(max).getHtml()).contains("Max Mustermann").doesNotContain("Geschäftsführer", "Chef");
        assertThat(standardSignatur(chef).getHtml()).contains("Geschäftsführer");
    }

    @Test
    @DisplayName("Erneutes Speichern: dieselbe Zeile, eigene Angaben bleiben; alter Stand wird abgelehnt")
    void erneutesSpeichern() {
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        Long version = speichere(FIRMA, null).standard().version();
        personen.speichern(max.getId(), new SignaturPerson(null, "Meister", null, null, null, null, null));
        em.flush();
        Long id = standardSignatur(max).getId();

        speichere(FIRMA.toBuilder().firma("Neu GmbH").build(), version);

        assertThat(standardSignatur(max).getId()).isEqualTo(id);
        assertThat(standardSignatur(max).getHtml()).contains("Neu GmbH", "Meister");
        assertThatThrownBy(() -> speichere(FIRMA, version))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> speichere(FIRMA, null)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @DisplayName("Eigenes HTML des Admins gilt genauso für alle, mit den Angaben jedes Benutzers")
    void eigenesHtml() {
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        FrontendUserProfile erika = benutzer("Erika Musterfrau", true);
        max.setDefaultSignature(alte(max, "{\"position\":\"Metallbaumeister\"}"));

        speichere(FIRMA.toBuilder().vorlage("eigenes-html")
                .eigenesHtml("<p>{{NAME}} – {{FIRMA}}</p><p data-wenn=\"POSITION\">Rolle: {{POSITION}}</p>").build(), null);

        assertThat(standardSignatur(max).getHtml()).contains("Max Mustermann – Mustermann Metallbau GmbH", "Rolle: Metallbaumeister")
                .doesNotContain("data-wenn", "{{");
        assertThat(standardSignatur(erika).getHtml()).contains("Erika Musterfrau").doesNotContain("Rolle");
        assertThat(personen.laden(max.getId()).fotoMoeglich()).isFalse();
    }

    @Test
    @DisplayName("Neuer Mitarbeitername steht nach dem Abgleich in der Signatur")
    void mitarbeiterGeaendert() {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        em.persist(m);
        FrontendUserProfile max = benutzer("mm", true);
        max.setMitarbeiter(m);
        speichere(FIRMA, null);
        assertThat(standardSignatur(max).getHtml()).contains("Max Mustermann");

        em.find(Mitarbeiter.class, m.getId()).setNachname("Beispiel");
        em.flush();
        em.clear();
        abgleich.benutzer(List.of(max.getId()));
        em.flush();

        assertThat(standardSignatur(max).getHtml()).contains("Max Beispiel");
    }

    @Test
    @DisplayName("Benutzer löschen: seine erzeugte Signatur verschwindet mit ihm")
    void entfernen() {
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        speichere(FIRMA, null);
        Long id = standardSignatur(max).getId();
        notiz(em.find(EmailSignature.class, id), LocalDate.now().plusDays(3));

        abgleich.entferneFuer(max.getId());
        em.flush();
        em.clear();

        assertThat(signaturen.findById(id)).isEmpty();
        assertThat(standardSignatur(max)).isNull();
    }

    @Test
    @DisplayName("Benutzerliste: nur aktive, nach Name, in Seiten")
    void benutzerliste() {
        benutzer("max Mustermann", true);
        benutzer("Erika Musterfrau", true);
        benutzer("Weg", false);
        em.flush();
        em.clear();

        Seite<SignaturBenutzerDto> erste = personen.benutzer(0, 1);
        Seite<SignaturBenutzerDto> zweite = personen.benutzer(1, 1);

        assertThat(erste.gesamt()).isEqualTo(2);
        assertThat(erste.eintraege()).extracting(SignaturBenutzerDto::name).containsExactly("Erika Musterfrau");
        assertThat(zweite.eintraege()).extracting(SignaturBenutzerDto::name).containsExactly("max Mustermann");
        assertThat(personen.benutzer(9, 25).eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Die Benutzerliste lädt keine Signatur und kein Foto, zeigt aber, ob es ein Foto gibt")
    void benutzerlisteOhneBilder() {
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        max.setRoleSet(EnumSet.of(FrontendUserRole.ADMIN, FrontendUserRole.USER));
        FrontendUserProfile erika = benutzer("Erika Musterfrau", true);
        speichere(FIRMA, null);
        personen.speichern(max.getId(), new SignaturPerson(null, "Meister", null, null, null, null, "https://example.com/max.png"));
        personen.speichern(erika.getId(), new SignaturPerson(null, null, null, null, null, null, ""));
        em.flush();
        em.clear();
        Statistics zaehler = em.getEntityManager().getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        zaehler.setStatisticsEnabled(true);
        zaehler.clear();

        List<SignaturBenutzerDto> liste = personen.benutzer(0, 25).eintraege();

        assertThat(liste).extracting(SignaturBenutzerDto::hatFoto).containsExactly(false, true);
        assertThat(liste).extracting(SignaturBenutzerDto::angepasst).containsExactly(true, true);
        assertThat(zaehler.getEntityStatistics(EmailSignature.class.getName()).getLoadCount()).isZero();
        assertThat(zaehler.getEntityStatistics(SignaturPersonAngaben.class.getName()).getLoadCount()).isZero();
        zaehler.setStatisticsEnabled(false);
    }

    @Test
    @DisplayName("Der Abgleich schreibt nur die Standard-Signatur – ein gleichzeitig geändertes Passwort bleibt")
    void nurDieStandardSignatur() {
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        em.flush();
        // Eine andere Anfrage ändert das Passwort, nachdem der Abgleich den Benutzer geladen hat.
        em.getEntityManager().createNativeQuery("UPDATE frontend_user_profile SET password_hash = 'neu' WHERE id = ?1")
                .setParameter(1, max.getId()).executeUpdate();

        speichere(FIRMA, null);

        assertThat(em.find(FrontendUserProfile.class, max.getId()).getPasswordHash()).isEqualTo("neu");
        assertThat(standardSignatur(max)).isNotNull();
    }

    @Test
    @DisplayName("Altes Logo über http: der Vorschlag lässt es weg, damit das Speichern nicht daran scheitert")
    void vorschlagOhneHttpBild() {
        alte(null, "{\"vorlage\":\"banner\",\"firma\":\"Alt GmbH\",\"logoUrl\":\"http://example.com/l.png\","
                + "\"bannerUrl\":\"https://example.com/b.png\"}").setFirmenVorlage(true);
        em.flush();

        SignaturDaten daten = firmenstandard.laden().daten();

        assertThat(daten.logoUrl()).isEmpty();
        assertThat(daten.bannerUrl()).isEqualTo("https://example.com/b.png");
        assertThat(speichere(daten, null).standard().vorhanden()).isTrue();
    }

    @Test
    @DisplayName("Vorschlag vor dem ersten Speichern: frühere Firmen-Vorlage ohne deren Personenangaben")
    void vorschlag() {
        EmailSignature vorlage = alte(null, "{\"vorlage\":\"banner\",\"firma\":\"Alt GmbH\",\"name\":\"Chef\",\"mobil\":\"0170 1\",\"telefon\":\"0170 1\"}");
        vorlage.setFirmenVorlage(true);
        em.flush();

        FirmenstandardDto dto = firmenstandard.laden();

        assertThat(dto.vorhanden()).isFalse();
        assertThat(dto.version()).isNull();
        assertThat(dto.daten().vorlage()).isEqualTo("banner");
        assertThat(dto.daten().firma()).isEqualTo("Alt GmbH");
        assertThat(dto.daten().name()).isEmpty();
        assertThat(dto.daten().mobil()).isEmpty();
        assertThat(dto.daten().telefon()).isEmpty();
    }

    @Test
    @DisplayName("Automatische E-Mails: Platzhalter gilt als nicht eingerichtet, der Firmenstandard ändert sie nie")
    void automatischeMails() {
        EmailSignature platzhalter = alte(null, null);
        platzhalter.setHtml("<div data-system-placeholder=\"1\">Bitte eintragen</div>");
        platzhalter.setSystemDefault(true);
        em.flush();
        assertThat(automatisch.laden().eingerichtet()).isFalse();
        assertThat(automatisch.laden().html()).isNull();

        AutomatischeMailSignaturDto dto = automatisch.speichern(FIRMA.toBuilder().name("Ihr Büro-Team").build());

        assertThat(dto.eingerichtet()).isTrue();
        assertThat(dto.mitFormular()).isTrue();
        assertThat(dto.html()).contains("Büro-Team");
        speichere(FIRMA.toBuilder().firma("Neu GmbH").build(), null);
        assertThat(automatisch.laden().html()).contains("Büro-Team").doesNotContain("Neu GmbH");
        assertThat(signaturen.findFirstByIsSystemDefaultTrue()).map(EmailSignature::getId).contains(platzhalter.getId());
        assertThatThrownBy(() -> automatisch.speichern(SignaturDaten.leer())).hasMessageContaining("leer");
    }

    @Test
    @DisplayName("Gehört die bisherige System-Signatur einem Benutzer, bleibt seine Signatur unangetastet")
    void automatischeMailsEigeneZeile() {
        FrontendUserProfile max = benutzer("Max Mustermann", true);
        EmailSignature alt = alte(max, null);
        alt.setSystemDefault(true);
        max.setDefaultSignature(alt);
        em.flush();
        assertThat(automatisch.laden().mitFormular()).isFalse();
        assertThat(automatisch.laden().html()).contains("Alt");

        automatisch.speichern(FIRMA);
        em.flush();
        em.clear();

        assertThat(standardSignatur(max).getHtml()).isEqualTo("<p>Alt</p>");
        assertThat(standardSignatur(max).isSystemDefault()).isFalse();
        assertThat(signaturen.findFirstByIsSystemDefaultTrue().orElseThrow().getId()).isNotEqualTo(alt.getId());
    }

    @Test
    @DisplayName("Alte Signatur mit http-Bildern: das Formular lässt sie weg und lässt sich wieder speichern")
    void automatischeMailsAlteHttpBilder() {
        alte(null, "{\"vorlage\":\"klassisch-foto\",\"firma\":\"Alt GmbH\",\"fotoUrl\":\"http://example.com/f.png\","
                + "\"logoUrl\":\"http://example.com/l.png\",\"bannerUrl\":\"https://example.com/b.png\"}").setSystemDefault(true);
        em.flush();

        SignaturDaten daten = automatisch.laden().daten();

        assertThat(daten.fotoUrl()).isEmpty();
        assertThat(daten.logoUrl()).isEmpty();
        assertThat(daten.bannerUrl()).isEqualTo("https://example.com/b.png");
        assertThat(automatisch.speichern(daten).html()).contains("Alt GmbH");
    }

    @Test
    @DisplayName("Speichern ohne Firmennamen oder mit leerem eigenen HTML wird abgelehnt")
    void ungueltig() {
        assertThatThrownBy(() -> speichere(SignaturDaten.leer(), null)).hasMessageContaining("Firmennamen");
        assertThatThrownBy(() -> automatisch.speichern(FIRMA.toBuilder().vorlage("eigenes-html").build())).hasMessageContaining("Eigenes HTML");
        assertThatThrownBy(() -> personen.laden(-1L))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
