package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.service.AufteilungsUebernahme;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Eingabe;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.example.kalkulationsprogramm.dto.WareneingangDto.PositionEingabe;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.LieferantBildService;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionNachtrag;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.reklamation.ReklamationErfassung;
import org.example.kalkulationsprogramm.service.scan.ScanRechte;
import org.example.kalkulationsprogramm.service.scan.ScanZugriff;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Wareneingang gegen eine echte (H2-)Datenbank, ohne Test-Transaktion: Sonst liefen Sperren und Rollback nicht wie im
 * Betrieb. Nur Dummy-Daten.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({WareneingangEinstellung.class, WareneingangZugriff.class, LieferungsPositionen.class, GeltendeBestellung.class, LieferungAbfrage.class,
        KontrolleErfassung.class, KontrolleFotos.class, MangelReklamation.class, ReklamationErfassung.class,
        LieferantDokumentPositionNachtrag.class, LieferantDokumentPositionService.class, AufteilungsUebernahme.class, SystemSettingsService.class,
        LieferantDateiablage.class, LaufendesNachlesen.class, WareneingangSchutz.class, BelegnetzLader.class,
        RechnungsRueckstellung.class, KontrolleSperre.class, WareneingangVerlaufBuch.class,
        MangelKlaerung.class, KontrolleBerichtigung.class,
        ReklamationAenderung.class, WareneingangListe.class, LieferungZeilen.class, NachweisAbfrage.class,
        NachweisBelege.class, LieferantBildService.class, WareneingangTestBasis.Konfiguration.class})
abstract class WareneingangTestBasis {

    static final String FLACHSTAHL = "Flachstahl 50x5 S235JR";
    static final String ROHR = "Rundrohr 42,4x2 verzinkt";

    /** Fester Ordner: Der Spring-Kontext gilt für alle Unterklassen, ein @TempDir wäre je Klasse ein anderer. */
    static final Path ABLAGE = Path.of("target", "test-wareneingang");

    @DynamicPropertySource
    static void ordner(DynamicPropertyRegistry r) {
        r.add("upload.path", () -> ABLAGE.toString());
    }

    @TestConfiguration
    static class Konfiguration {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults().findAndAddModules().build();
        }

        @Bean
        Clock uhr() {
            return Clock.systemDefaultZone();
        }
    }

    @Autowired EntityManager em;
    @Autowired PlatformTransactionManager transaktionen;
    @Autowired WareneingangEinstellung einstellung;
    @Autowired LieferungAbfrage abfrage;
    @Autowired KontrolleErfassung erfassung;
    @Autowired KontrolleFotos fotos;
    @Autowired LieferungsPositionen lieferungsPositionen;
    @MockitoBean ScanZugriff scanZugriff;
    @MockitoBean AngemeldeterMitarbeiterService angemeldet;

    /** In dieser Reihenfolge lässt sich löschen. */
    private static final List<String> TABELLEN = List.of("WareneingangVerlauf", "WareneingangFoto",
            "WareneingangPosition", "WareneingangKontrolle", "LieferantBild", "LieferantReklamation",
            "LieferantDokumentPosition", "LieferantDokumentProjektAnteil", "LieferantDokumentErsetzung",
            "LieferantGeschaeftsdokument", "EmailAttachment", "Email", "LieferantDokument", "Lieferanten",
            "Mitarbeiter", "Projekt");
    /** Höchste ID vor dem Test: Die PostgreSQL der Kompat-Tests hat auch Zeilen von anderen, die bleiben stehen. */
    private final Map<String, Long> vorher = new HashMap<>();

    TransactionTemplate tx;
    Long lieferant;
    Long max;
    Long erika;

    @BeforeEach
    void anlegen() {
        tx = new TransactionTemplate(transaktionen);
        vorher.clear();
        TABELLEN.forEach(was -> vorher.put(was, tx.execute(s -> em.createQuery(
                "SELECT COALESCE(MAX(x.id), 0) FROM " + was + " x", Long.class).getSingleResult())));
        lieferant = lieferant("Muster GmbH");
        max = mitarbeiter("Max");
        erika = mitarbeiter("Erika");
        darf(LieferantDokumentTyp.LIEFERSCHEIN);
        einstellung.speichere(true);
    }

    @AfterEach
    void aufraeumen() {
        einstellung.speichere(false);
        tx.executeWithoutResult(s -> {
            em.createNativeQuery("DELETE FROM lieferant_dokument_verknuepfung WHERE dokument_id > :vorher")
                    .setParameter("vorher", vorher.get("LieferantDokument")).executeUpdate();
            // Kontrolle und Reklamation verweisen aufeinander.
            em.createQuery("UPDATE LieferantReklamation r SET r.kontrolle = NULL WHERE r.id > :vorher")
                    .setParameter("vorher", vorher.get("LieferantReklamation")).executeUpdate();
            for (String was : TABELLEN) {
                em.createQuery("DELETE FROM " + was + " x WHERE x.id > :vorher")
                        .setParameter("vorher", vorher.get(was)).executeUpdate();
            }
        });
    }

    void darf(LieferantDokumentTyp... typen) {
        doReturn(new ScanRechte(Set.of(typen), false)).when(scanZugriff).rechte(anyLong());
    }

    Long lieferant(String name) {
        Lieferanten neu = new Lieferanten();
        neu.setLieferantenname(name);
        return speichere(neu).getId();
    }

    Long mitarbeiter(String vorname) {
        Mitarbeiter neu = new Mitarbeiter();
        neu.setVorname(vorname);
        neu.setNachname("Mustermann");
        neu.setAktiv(true);
        return speichere(neu).getId();
    }

    <T> T speichere(T neu) {
        tx.executeWithoutResult(s -> em.persist(neu));
        return neu;
    }

    record Zeile(PositionsArt art, String text, String menge, String einheit) {
    }

    static Zeile ware(String text, String menge) {
        return new Zeile(PositionsArt.WARE, text, menge, "Stk");
    }

    Long lieferschein(String nummer, Zeile... zeilen) {
        return dokument(LieferantDokumentTyp.LIEFERSCHEIN, nummer, LocalDateTime.now(), zeilen);
    }

    Long bestellung(String nummer, Zeile... zeilen) {
        return dokument(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, nummer, LocalDateTime.now(), zeilen);
    }

    Long dokument(LieferantDokumentTyp typ, String nummer, LocalDateTime hochgeladen, Zeile... zeilen) {
        return tx.execute(s -> {
            LieferantDokument d = new LieferantDokument();
            d.setLieferant(em.find(Lieferanten.class, lieferant));
            d.setTyp(typ);
            d.setUploadDatum(hochgeladen);
            LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
            daten.setDokument(d);
            daten.setDokumentNummer(nummer);
            daten.setDokumentDatum(LocalDate.of(2026, 9, 1));
            daten.setBetragNetto(new BigDecimal("777.77"));
            d.setGeschaeftsdaten(daten);
            em.persist(d);
            em.flush();
            int nr = 1;
            for (Zeile z : zeilen) {
                LieferantDokumentPosition p = new LieferantDokumentPosition();
                p.setGeschaeftsdokument(daten);
                p.setPositionNr(nr++);
                p.setPositionsArt(z.art());
                p.setBezeichnung(z.text());
                p.setMenge(z.menge() == null ? null : new BigDecimal(z.menge()));
                p.setMengeneinheit(z.einheit());
                p.setEinzelpreis(new BigDecimal("888.88"));
                em.persist(p);
            }
            return d.getId();
        });
    }

    /** Wie die Kette: Der Lieferschein verweist auf die Auftragsbestätigung. */
    void verknuepfe(Long von, Long nach) {
        tx.executeWithoutResult(s -> em.find(LieferantDokument.class, von).getVerknuepfteDokumente()
                .add(em.find(LieferantDokument.class, nach)));
    }

    void aendere(Long dokument, java.util.function.Consumer<LieferantDokument> aenderung) {
        tx.executeWithoutResult(s -> aenderung.accept(em.find(LieferantDokument.class, dokument)));
    }

    Long rechnung(String nummer, Zeile... zeilen) {
        return dokument(LieferantDokumentTyp.RECHNUNG, nummer, LocalDateTime.now(), zeilen);
    }

    /** Max kontrolliert am Handy; was er nicht nennt, passt. */
    void kontrolliere(Long lieferung, PositionEingabe... positionen) {
        erfassung.speichere(max, lieferung, eingabe(lieferung, positionen));
    }

    /** Max meldet eine falsche Menge. */
    void meldeFalscheMenge(Long lieferung, String bezeichnung, String angekommen) {
        kontrolliere(lieferung, mangel(position(lieferung, bezeichnung), WareneingangMangel.MENGE_FALSCH, angekommen,
                null));
    }

    Long reklamation(Long lieferung) {
        return tx.execute(s -> em.createQuery("SELECT k.reklamation.id FROM WareneingangKontrolle k "
                + "WHERE k.lieferschein.id = :id", Long.class).setParameter("id", lieferung).getSingleResult());
    }

    long zaehle(String entity) {
        return tx.execute(s -> em.createQuery("SELECT COUNT(x) FROM " + entity + " x", Long.class).getSingleResult());
    }

    Eingabe allesPasst(Long lieferung) {
        return eingabe(lieferung);
    }

    /** Wie das Handy: mit dem Prüfwert der Positionen, die der Mitarbeiter gerade sieht. */
    Eingabe eingabe(Long lieferung, PositionEingabe... positionen) {
        return new Eingabe(UUID.randomUUID(), stand(lieferung), List.of(positionen));
    }

    /** Ohne Rechte und Einstellung, damit auch deren Fehler einen gültigen Prüfwert mitschicken. */
    String stand(Long lieferung) {
        lieferungsPositionen.stelleBereit(lieferung);
        return PositionenStand.von(tx.execute(s -> lieferungsPositionen.vergleiche(lieferung)).positionen());
    }

    static PositionEingabe mangel(Position zu, WareneingangMangel mangel, String angekommen, String bemerkung) {
        return new PositionEingabe(zu.schluessel(), null, null, null,
                angekommen == null ? null : new BigDecimal(angekommen), mangel, bemerkung);
    }

    Position position(Long lieferung, String bezeichnung) {
        return abfrage.detail(max, lieferung).positionen().stream().filter(p -> p.bezeichnung().equals(bezeichnung))
                .findFirst().orElseThrow();
    }

    static void erwarte(HttpStatus status, String meldung, ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getReason()).contains(meldung);
        });
    }

    /** @param meldung der ganze Satz, wie ihn das Handy zeigt */
    static void erwarteKonflikt(WareneingangKonflikt.Code code, String meldung, ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(WareneingangKonflikt.class, e -> {
            assertThat(e.code()).isEqualTo(code);
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
    }
}
