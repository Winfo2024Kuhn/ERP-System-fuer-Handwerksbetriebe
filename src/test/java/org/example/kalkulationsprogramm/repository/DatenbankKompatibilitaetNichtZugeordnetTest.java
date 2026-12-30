package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailOrdner;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektArt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import jakarta.persistence.EntityManager;

/**
 * Ordner „Nicht zugeordnet“ ({@link EmailOrdnerSql#NICHT_ZUGEORDNET}) gegen echtes PostgreSQL: welche
 * Absender als bekannt gelten, wann eine Mail nicht dazugehört und dass die Abfrage ihren schnellen
 * Plan behält. Jede Mail steht entweder hier oder im Posteingang, nie in beiden.
 *
 * <p>Jeder Testfall läuft in einer zurückgerollten Transaktion; eine Kennung trennt die Testdaten von
 * allem, was sonst in der Wegwerf-Datenbank liegt.</p>
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetNichtZugeordnetTest {

    private static final LocalDate ANGELEGT = LocalDate.of(2026, 10, 1);

    /** Wo die Adresse eines bekannten Kunden stehen kann. */
    enum Quelle { PROJEKT, ANFRAGE, KUNDE, ANSPRECHPARTNER }

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired EntityManager em;
    @Autowired EmailRepository emailRepository;
    @Autowired EmailSucheRepository sucheRepository;

    String kennung;
    int laufendeNummer;

    @BeforeEach
    void vorbereiten() {
        // Ohne „e“: Der Suchtext macht aus „ae“ ein „a“, die Kennung wäre dann nicht mehr zu finden.
        kennung = "k" + UUID.randomUUID().toString().replace("-", "").replace("e", "x").substring(0, 10);
    }

    @ParameterizedTest
    @EnumSource(Quelle.class)
    @DisplayName("Jede Quelle trifft: nackte Adresse und „Name <adresse>“, Groß-/Kleinschreibung egal")
    void bekannteAdresse(Quelle quelle) {
        bekannt(quelle, "Max.Mustermann." + kennung + "@Example.com");

        Email nackt = mailVon("max.mustermann." + kennung + "@example.com");
        Email mitName = mailVon("Max Mustermann <max.mustermann." + kennung + "@example.com>");
        Email gross = mailVon("MAX MUSTERMANN <MAX.MUSTERMANN." + kennung.toUpperCase() + "@EXAMPLE.COM>");

        pruefe(Set.of(nackt, mitName, gross), Set.of());
    }

    @ParameterizedTest
    @EnumSource(Quelle.class)
    @DisplayName("Nicht dabei: fremde oder längere Adresse, außerhalb der Karenzzeit, Newsletter")
    void nichtGetroffen(Quelle quelle) {
        String adresse = "max." + kennung + "@example.com";
        bekannt(quelle, adresse);

        Email treffer = mailVon(adresse);
        Email unbekannt = mailVon("Erika Musterfrau <erika." + kennung + "@example.com>");
        Email davorLaenger = mailVon("Erika <erika-" + adresse + ">");
        Email dahinterLaenger = mailVon("Erika <" + adresse + ".example.org>");
        Email nurImNamen = mailVon("\"" + adresse + "\" <fremd." + kennung + "@example.org>");
        Email zuFrueh = mail(adresse, e -> e.setSentAt(ANGELEGT.minusMonths(1).minusDays(1).atTime(12, 0)));
        Email zuSpaet = mail(adresse, e -> e.setSentAt(ANGELEGT.plusMonths(1).plusDays(1).atTime(12, 0)));
        Email newsletter = mail(adresse, e -> e.setSubject("Unser Newsletter " + kennung));

        pruefe(Set.of(treffer), Set.of(unbekannt, davorLaenger, dahinterLaenger, nurImNamen, zuFrueh, zuSpaet,
                newsletter));
    }

    @ParameterizedTest
    @EnumSource(Quelle.class)
    @DisplayName("„_“ und „%“ in der gespeicherten Adresse sind normale Zeichen, keine Platzhalter")
    void keinePlatzhalter(Quelle quelle) {
        bekannt(quelle, "max_m." + kennung + "@example.com");
        bekannt(quelle, "erika%" + kennung + "@example.com");

        Email genau = mailVon("Max Mustermann <max_m." + kennung + "@example.com>");
        Email genauProzent = mailVon("Erika Musterfrau <erika%" + kennung + "@example.com>");
        Email aehnlich = mailVon("Max Mustermann <maxxm." + kennung + "@example.com>");
        Email aehnlichProzent = mailVon("Erika Musterfrau <erika.lang." + kennung + "@example.com>");

        pruefe(Set.of(genau, genauProzent), Set.of(aehnlich, aehnlichProzent));
    }

    @Test
    @DisplayName("Ohne Absender oder ohne Klammern: kein Fehler, die Mail bleibt im Posteingang")
    void ohneAbsender() {
        for (Quelle quelle : Quelle.values()) {
            bekannt(quelle, quelle.name() + "." + kennung + "@example.com");
        }

        Email ohne = mailVon(null);
        Email leer = mailVon("");
        Email nurName = mailVon("Max Mustermann");
        Email offeneKlammer = mailVon("Max Mustermann <projekt." + kennung + "@example.com");
        Email leereKlammer = mailVon("Max Mustermann <>");

        pruefe(Set.of(), Set.of(ohne, leer, nurName, offeneKlammer, leereKlammer));
    }

    @ParameterizedTest
    @EnumSource(value = EmailOrdner.class, names = { "UNASSIGNED", "INBOX" })
    @DisplayName("EXPLAIN: Bekannte Adressen werden einmal als Hash-Tabelle berechnet, nicht je Mail")
    void schnellerPlan(EmailOrdner ordner) {
        String plan = ((List<?>) em.createNativeQuery(
                "EXPLAIN SELECT e.id FROM email e WHERE " + EmailOrdnerSql.bedingung(ordner)).getResultList())
                .stream().map(String::valueOf).collect(Collectors.joining("\n"));

        assertThat(plan).as("je ein Hash für den ganzen Absender und die Adresse in Klammern")
                .containsPattern("(?s)hashed SubPlan.*OR.*hashed SubPlan");
    }

    // ------------------------------------------------------------------
    // Hilfen
    // ------------------------------------------------------------------

    /** Liste und Suche „Nicht zugeordnet“ zeigen genau {@code erwartet}, der Posteingang genau den Rest. */
    private void pruefe(Set<Email> erwartet, Set<Email> imPosteingang) {
        em.flush();
        Set<Long> liste = emailRepository.findUnassigned().stream()
                .filter(e -> e.getMessageId().contains(kennung)).map(Email::getId).collect(Collectors.toSet());

        assertThat(liste).as("Ordnerliste").isEqualTo(ids(erwartet));
        assertThat(suche(EmailOrdner.UNASSIGNED)).as("Suche im Ordner").isEqualTo(ids(erwartet));
        assertThat(suche(EmailOrdner.INBOX)).as("Posteingang").isEqualTo(ids(imPosteingang));
    }

    private Set<Long> suche(EmailOrdner ordner) {
        return Set.copyOf(sucheRepository.sucheIds(
                new EmailSuchAbfrage(List.of("%" + kennung + "%"), ordner, null, Set.of(), 0, 100)));
    }

    private static Set<Long> ids(Set<Email> mails) {
        return mails.stream().map(Email::getId).collect(Collectors.toSet());
    }

    private Email mailVon(String absender) {
        return mail(absender, e -> { });
    }

    private Email mail(String absender, Consumer<Email> anpassen) {
        Email e = new Email();
        e.setMessageId("<" + kennung + "-" + (++laufendeNummer) + "@example.com>");
        e.setDirection(EmailDirection.IN);
        e.setZuordnungTyp(EmailZuordnungTyp.KEINE);
        e.setFromAddress(absender);
        e.setRecipient("info@example.com");
        e.setSubject("Treppe " + kennung);
        e.setSentAt(LocalDateTime.of(2026, 10, 1, 8, 0));
        anpassen.accept(e);
        em.persist(e);
        return e;
    }

    /** Hinterlegt die Adresse nur in dieser einen Quelle, mit Vorgang vom {@link #ANGELEGT}. */
    private void bekannt(Quelle quelle, String adresse) {
        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann");
        kunde.setKundennummer("K-" + kennung + "-" + (++laufendeNummer));
        if (quelle == Quelle.KUNDE) {
            kunde.setKundenEmails(new ArrayList<>(List.of(adresse)));
        }
        em.persist(kunde);
        if (quelle == Quelle.ANFRAGE) {
            Anfrage anfrage = new Anfrage();
            anfrage.setKunde(kunde);
            anfrage.setAnlegedatum(ANGELEGT);
            anfrage.setKundenEmails(new ArrayList<>(List.of(adresse)));
            em.persist(anfrage);
            return;
        }
        if (quelle == Quelle.ANSPRECHPARTNER) {
            KundeAnsprechpartner person = new KundeAnsprechpartner();
            person.setKunde(kunde);
            person.setNachname("Mustermann");
            person.setEmail(adresse);
            em.persist(person);
        }
        projekt(kunde, quelle == Quelle.PROJEKT ? List.of(adresse) : List.of());
    }

    private void projekt(Kunde kunde, List<String> adressen) {
        Projekt projekt = new Projekt();
        projekt.setBauvorhaben("Treppe");
        projekt.setAuftragsnummer("A-" + kennung + "-" + (++laufendeNummer));
        projekt.setAnlegedatum(ANGELEGT);
        projekt.setBruttoPreis(BigDecimal.TEN);
        projekt.setBezahlt(false);
        projekt.setAbgeschlossen(false);
        projekt.setProjektArt(ProjektArt.values()[0]);
        projekt.setKundenId(kunde);
        projekt.setKundenEmails(new ArrayList<>(adressen));
        em.persist(projekt);
    }
}
