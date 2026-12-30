package org.example.kalkulationsprogramm.service.organigramm;

import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBausteineDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBekannt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammSpeichernDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammWiederherstellenDto;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dummy-Betrieb in der Datenbank: Max Mustermann (Werkstattleiter, Werkstatt) und Erika Musterfrau. Jeder Dienst
 * schreibt in seiner eigenen Transaktion wie im Betrieb; danach wird aufgeräumt.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ OrganigrammTestBasis.Dienste.class, OrganigrammService.class, OrganigrammStandService.class,
        OrganigrammAblage.class, OrganigrammStammdatenLader.class, OrganigrammJson.class })
public abstract class OrganigrammTestBasis {

    protected static final LocalDate HEUTE = LocalDate.of(2026, 12, 30);

    @Autowired protected OrganigrammService organigramm;
    @Autowired protected OrganigrammStandService staende;
    @Autowired protected EntityManager em;
    @Autowired protected TransactionTemplate tx;
    @MockitoBean protected PdfFirmenDesign firmenDesign;

    protected Long max;
    protected Long erika;
    protected Long werkstatt;
    protected Long werkstattleiter;
    protected final String kennung = UUID.randomUUID().toString().substring(0, 8);

    @TestConfiguration
    static class Dienste {
        @Bean ObjectMapper objectMapper() { return JsonMapper.builder().build(); }

        @Bean Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-30T08:00:00Z"), TelefonKonfiguration.ZEITZONE);
        }
    }

    @BeforeEach
    void betriebAnlegen() {
        given(firmenDesign.laden()).willReturn(PdfDesign.aus("#500010", null, "Muster Metallbau GmbH"));
        tx.executeWithoutResult(s -> {
            em.createQuery("DELETE FROM OrganigrammStand").executeUpdate();
            em.createQuery("DELETE FROM Organigramm").executeUpdate();
            Abteilung abteilung = neueAbteilung("Werkstatt " + kennung);
            MitarbeiterPosition position = new MitarbeiterPosition();
            position.setName("Werkstattleiter " + kennung);
            em.persist(position);
            Mitarbeiter m = neu("Max", "Mustermann");
            m.setPosition(position);
            m.setAbteilungen(Set.of(abteilung));
            Mitarbeiter e = neu("Erika", "Musterfrau");
            e.setIstGeschaeftsfuehrer(true);
            em.persist(m);
            em.persist(e);
            em.flush();
            max = m.getId();
            erika = e.getId();
            werkstatt = abteilung.getId();
            werkstattleiter = position.getId();
        });
    }

    @AfterEach
    void aufraeumen() {
        tx.executeWithoutResult(s -> {
            em.createQuery("DELETE FROM OrganigrammStand").executeUpdate();
            em.createQuery("DELETE FROM Organigramm").executeUpdate();
            em.createQuery("FROM Mitarbeiter m WHERE m.id IN :ids OR m.nachname = :kennung", Mitarbeiter.class)
                    .setParameter("ids", List.of(max, erika)).setParameter("kennung", kennung).getResultList()
                    .forEach(em::remove);
            em.flush();
            em.createQuery("DELETE FROM MitarbeiterPosition p WHERE p.id = :id").setParameter("id", werkstattleiter)
                    .executeUpdate();
            em.createQuery("DELETE FROM Abteilung a WHERE a.name LIKE :kennung").setParameter("kennung", "%" + kennung)
                    .executeUpdate();
        });
    }

    protected Abteilung neueAbteilung(String name) {
        Abteilung a = new Abteilung();
        a.setName(name);
        em.persist(a);
        return a;
    }

    protected static Mitarbeiter neu(String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname(nachname);
        return m;
    }

    protected void setzeAktiv(Long id, boolean aktiv) {
        tx.executeWithoutResult(s -> em.find(Mitarbeiter.class, id).setAktiv(aktiv));
    }

    /** Der Editor ist frisch geladen: Der Nutzer hat alles gesehen, was es gerade gibt. */
    protected OrganigrammDto speichere(long version, OrganigrammInhalt inhalt) {
        return speichere(version, inhalt, bausteineGeladen());
    }

    protected OrganigrammDto speichere(long version, OrganigrammInhalt inhalt, OrganigrammBekannt bekannt) {
        return organigramm.speichere(new OrganigrammSpeichernDto(version, inhalt, bekannt), "Erika Musterfrau");
    }

    protected OrganigrammDto stelleWiederHer(Long stand, long version, OrganigrammBekannt bekannt) {
        return staende.stelleWiederHer(stand, new OrganigrammWiederherstellenDto(version, bekannt), "Max");
    }

    /** Was das Frontend aus {@code /bausteine} als {@code bekannt} mitschickt. */
    protected OrganigrammBekannt bausteineGeladen() {
        OrganigrammBausteineDto b = organigramm.bausteine();
        return new OrganigrammBekannt(b.mitarbeiter().stream().map(OrganigrammBausteineDto.Person::id).toList(),
                b.abteilungen().stream().map(IdName::id).toList());
    }

    /** Max gehört danach zu keiner Abteilung mehr, und die Werkstatt ist gelöscht. */
    protected void loescheWerkstatt() {
        tx.executeWithoutResult(s -> {
            em.find(Mitarbeiter.class, max).setAbteilungen(new HashSet<>());
            em.flush();
            em.remove(em.find(Abteilung.class, werkstatt));
        });
    }

    protected void neuEingestelltUndNeueAbteilung() {
        tx.executeWithoutResult(s -> {
            em.persist(neu("Anna", kennung));
            neueAbteilung("Montage " + kennung);
        });
    }

    /** Blatt mit Max und der Werkstatt. */
    protected OrganigrammInhalt blatt() {
        return OrganigrammTestdaten.blatt(OrganigrammTestdaten.mitarbeiter("k-1", max),
                OrganigrammTestdaten.abteilung("k-2", werkstatt));
    }
}
