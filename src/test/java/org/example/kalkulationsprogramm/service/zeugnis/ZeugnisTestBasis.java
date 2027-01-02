package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.PositionsZielanteil;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.AufteilungEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnis;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Teil;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.TeilEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeugnis;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.service.AufteilungsUebernahme;
import org.example.kalkulationsprogramm.service.BildVorschauService;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentKiAufruf;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.example.kalkulationsprogramm.service.wareneingang.BelegeZuZeugnissen;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Werkstoffzeugnisse gegen eine echte (H2-)Datenbank, ohne Test-Transaktion: Sonst liefen Sperren und die Arbeit nach
 * dem Commit nicht wie im Betrieb. Nur die KI und die Dateiablage sind nachgestellt. Nur Dummy-Daten.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ComponentScan(basePackages = "org.example.kalkulationsprogramm.service.zeugnis", excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE, classes = ZeugnisZugriff.class))
@Import({LieferantDokumentPositionService.class, AufteilungsUebernahme.class, BildVorschauService.class, BelegeZuZeugnissen.class, ZeugnisTestBasis.Konfiguration.class})
abstract class ZeugnisTestBasis {

    static final ZeugnisSicht ALLES = new ZeugnisSicht(EnumSet.allOf(LieferantDokumentTyp.class), true);
    static final Pageable SEITE = SeitenAnfrage.von(0, 50, 100, null);

    @TestConfiguration
    @ComponentScan(basePackageClasses = BelegeZuZeugnissen.class, useDefaultFilters = false,
            includeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = ".*\\.BelegnetzLader"))
    static class Konfiguration {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults().findAndAddModules().build();
        }

        @Bean
        Clock uhr() {
            return Clock.systemDefaultZone();
        }

        /** Eigener Thread wie im Betrieb, der Test wartet aber darauf. */
        @Bean({"zeugnisExecutor", "taskExecutor"})
        TaskExecutor zeugnisExecutor() {
            return aufgabe -> {
                Thread t = new Thread(aufgabe);
                t.start();
                try {
                    t.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };
        }
    }

    @Autowired EntityManager em;
    @Autowired PlatformTransactionManager transaktionen;
    @Autowired LieferantDokumentPositionService positionen;
    @Autowired ZeugnisAnsicht ansicht;
    @Autowired ZeugnisAufteilen aufteilen;
    @Autowired ZeugnisEntscheiden entscheiden;
    @Autowired ZeugnisZeilenVonHand material;
    @Autowired ZeugnisLesen lesen;
    @Autowired ZeugnisListener listener;
    @Autowired ZeugnisAufteilungRepository aufteilungen;
    @Autowired ZeugnisPdf pdf;
    @Autowired ProjektZeugnisOrdner projektZeugnisse;
    @Autowired LagerZeugnisse lager;
    @MockitoBean KiDienst ki;
    @MockitoBean DokumentKiAufruf kiAufruf;
    @MockitoBean LieferantDokumentDateiService dateien;

    private final List<Long> projekte = new ArrayList<>();
    final Map<Long, Path> ablage = new HashMap<>();
    TransactionTemplate tx;
    Lieferanten lieferant;
    Mitarbeiter max;

    @BeforeEach
    void anlegen() {
        tx = new TransactionTemplate(transaktionen);
        lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster Stahl GmbH");
        speichere(lieferant);
        max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        max.setAktiv(true);
        speichere(max);
        Function<LieferantDokument, Optional<Path>> datei = d -> Optional.ofNullable(ablage.get(d.getId()));
        lenient().when(dateien.findeDatei(any())).thenAnswer(a -> datei.apply(a.getArgument(0)));
        lenient().when(dateien.findePdf(any())).thenAnswer(a -> datei.apply(a.<LieferantDokument>getArgument(0))
                .filter(p -> p.toString().endsWith(".pdf")));
    }

    /** Nur eigene Zeilen: Auf PostgreSQL teilen sich alle Kompat-Tests eine Datenbank. */
    @AfterEach
    void raeumeAuf() {
        tx.executeWithoutResult(s -> {
            List<Long> belege = em.createQuery("SELECT d.id FROM LieferantDokument d WHERE d.lieferant.id = :id",
                    Long.class).setParameter("id", lieferant.getId()).getResultList();
            if (!belege.isEmpty()) {
                em.createNativeQuery("DELETE FROM lieferant_dokument_verknuepfung WHERE dokument_id IN :ids "
                        + "OR verknuepft_id IN :ids").setParameter("ids", belege).executeUpdate();
                loesche("ZeugnisAufteilung e WHERE e.dokumentId", belege);
                loesche("LieferantDokumentPosition e WHERE e.geschaeftsdokument.id", belege);
                loesche("LieferantDokumentProjektAnteil e WHERE e.dokument.id", belege);
                loesche("LieferantGeschaeftsdokument e WHERE e.id", belege);
                loesche("LieferantDokument e WHERE e.id", belege);
            }
            loesche("Projekt e WHERE e.id", projekte);
            loesche("Lieferanten e WHERE e.id", List.of(lieferant.getId()));
            loesche("Mitarbeiter e WHERE e.id", List.of(max.getId()));
        });
        projekte.clear();
        ablage.values().forEach(p -> p.toFile().delete());
        ablage.clear();
    }

    private void loesche(String auswahl, List<Long> ids) {
        em.createQuery("DELETE FROM " + auswahl + " IN :ids").setParameter("ids", ids).executeUpdate();
    }

    // ------------------------------------------------------------ Bestand

    <T> T speichere(T neu) {
        tx.executeWithoutResult(s -> em.persist(neu));
        return neu;
    }

    Long projekt(String auftragsnummer) {
        Projekt p = new Projekt();
        p.setBauvorhaben("Bauvorhaben " + auftragsnummer);
        p.setAuftragsnummer(auftragsnummer);
        p.setAnlegedatum(LocalDate.of(2026, 1, 1));
        p.setBruttoPreis(BigDecimal.ZERO);
        projekte.add(speichere(p).getId());
        return projekte.getLast();
    }

    static AusgelesenePosition ware(String nummer, String text, String menge, String werkstoff, String charge,
            String abmessung) {
        return new AusgelesenePosition(PositionsArt.WARE, nummer, text, menge == null ? null : new BigDecimal(menge),
                "Stk", new BigDecimal("88.88"), null, new BigDecimal("888.88"), werkstoff, charge, abmessung);
    }

    static AusgelesenePosition flachstahl() {
        return ware(null, "Flachstahl 50x5 S235JR", "10", "S235JR", null, "50x5");
    }

    static AusgelesenePosition rundstahl() {
        return ware(null, "Rundstahl 20 S355J2", "6", "S355J2", null, "20");
    }

    static AusgelesenePosition edelstahl() {
        return ware(null, "Edelstahl Rundrohr 42,4x2 1.4301", "4", "1.4301", null, "42,4x2");
    }

    static AusgelesenePosition mitCharge(AusgelesenePosition p, String charge) {
        return ware(p.externeArtikelnummer(), p.bezeichnung(), p.menge().toPlainString(), p.werkstoff(), charge,
                p.abmessung());
    }

    Long dokument(LieferantDokumentTyp typ, String nummer, AusgelesenePosition... zeilen) {
        Long id = tx.execute(s -> {
            LieferantDokument d = new LieferantDokument();
            d.setLieferant(em.find(Lieferanten.class, lieferant.getId()));
            d.setTyp(typ);
            d.setUploadDatum(LocalDateTime.of(2026, 9, 2, 8, 0));
            LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
            daten.setDokument(d);
            daten.setDokumentNummer(nummer);
            daten.setDokumentDatum(LocalDate.of(2026, 9, 1));
            daten.setBetragNetto(new BigDecimal("777.77"));
            d.setGeschaeftsdaten(daten);
            em.persist(d);
            return d.getId();
        });
        liesNeuAus(id, zeilen);
        return id;
    }

    /** Wie das Auslesen: löscht die Positionen und legt sie neu an. */
    void liesNeuAus(Long id, AusgelesenePosition... zeilen) {
        tx.executeWithoutResult(s -> {
            LieferantDokument d = em.find(LieferantDokument.class, id);
            positionen.ersetzePositionen(d.getGeschaeftsdaten(), d.getTyp(), List.of(zeilen));
        });
    }

    Long rechnung(String nummer, AusgelesenePosition... zeilen) {
        return dokument(LieferantDokumentTyp.RECHNUNG, nummer, zeilen);
    }

    Long lieferschein(String nummer, AusgelesenePosition... zeilen) {
        return dokument(LieferantDokumentTyp.LIEFERSCHEIN, nummer, zeilen);
    }

    /** Zeugnis mit PDF; die Seite {@code i} ist an ihrer Breite zu erkennen. */
    Long zeugnis(int seiten, AusgelesenePosition... zeilen) {
        Long id = tx.execute(s -> {
            LieferantDokument d = new LieferantDokument();
            d.setLieferant(em.find(Lieferanten.class, lieferant.getId()));
            d.setTyp(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
            d.setUploadDatum(LocalDateTime.of(2026, 9, 3, 8, 0));
            LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
            daten.setDokument(d);
            d.setGeschaeftsdaten(daten);
            em.persist(d);
            return d.getId();
        });
        legeAb(id, ".pdf", TestPdfs.mitSeiten(seiten));
        liesNeuAus(id, zeilen);
        return id;
    }

    void legeAb(Long id, String endung, byte[] inhalt) {
        try {
            Path datei = Files.createTempFile("test-zeugnis-", endung);
            Files.write(datei, inhalt);
            ablage.put(id, datei);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    void verknuepfe(Long von, Long nach) {
        tx.executeWithoutResult(s -> em.find(LieferantDokument.class, von).getVerknuepfteDokumente()
                .add(em.find(LieferantDokument.class, nach)));
    }

    /** Vor der Aufteilung hochgeladen. Die Spalte ist nicht änderbar, nur die Migration setzt sie. */
    void istAlt(Long id) {
        tx.executeWithoutResult(s -> em.createNativeQuery(
                "UPDATE lieferant_dokument SET zeugnis_aufteilen = false WHERE id = :id").setParameter("id", id)
                .executeUpdate());
    }

    void aendere(Long dokument, Consumer<LieferantDokument> aenderung) {
        tx.executeWithoutResult(s -> aenderung.accept(em.find(LieferantDokument.class, dokument)));
    }

    // ------------------------------------------------------------ Projekte

    /** Bucht die Positionen in Belegreihenfolge; {@code null} = kein Ziel. Wie „Projekt zuordnen“ nach Positionen. */
    void bucheNachPositionen(Long rechnung, Long... projekte) {
        tx.executeWithoutResult(s -> {
            List<LieferantDokumentPosition> alle = positionenVon(rechnung);
            for (int i = 0; i < projekte.length; i++) {
                LieferantDokumentPosition p = alle.get(i);
                p.setzeZiele(projekte[i] == null ? List.of() : List.of(new PositionsZielanteil(
                        em.find(Projekt.class, projekte[i]), null, p.getMenge())));
            }
        });
        setzeAnteile(rechnung, Stream.of(projekte).filter(java.util.Objects::nonNull).distinct().toArray(Long[]::new));
    }

    void teile(Long rechnung, int position, Map<Long, String> mengen) {
        tx.executeWithoutResult(s -> positionenVon(rechnung).get(position).setzeZiele(mengen.entrySet().stream()
                .map(e -> new PositionsZielanteil(em.find(Projekt.class, e.getKey()), null,
                        new BigDecimal(e.getValue()))).toList()));
        setzeAnteile(rechnung, mengen.keySet().toArray(Long[]::new));
    }

    /** Anteile wie bei Prozent oder Betrag. */
    void setzeAnteile(Long rechnung, Long... projekte) {
        tx.executeWithoutResult(s -> {
            em.createQuery("DELETE FROM LieferantDokumentProjektAnteil a WHERE a.dokument.id = :id")
                    .setParameter("id", rechnung).executeUpdate();
            for (Long projekt : projekte) {
                LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
                a.setDokument(em.find(LieferantDokument.class, rechnung));
                a.setProjekt(em.find(Projekt.class, projekt));
                a.setProzent(100 / projekte.length);
                em.persist(a);
            }
        });
    }

    List<LieferantDokumentPosition> positionenVon(Long dokument) {
        return new ArrayList<>(em.createQuery("SELECT p FROM LieferantDokumentPosition p "
                + "WHERE p.geschaeftsdokument.id = :id ORDER BY p.positionNr", LieferantDokumentPosition.class)
                .setParameter("id", dokument).getResultList());
    }

    Long positionId(Long dokument, int index) {
        return tx.execute(s -> positionenVon(dokument).get(index).getId());
    }

    static void warte(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------ KI

    /** Die KI ist an und antwortet damit; {@code null} = Aufruf fehlgeschlagen. */
    void kiAntwortet(String json) {
        lenient().when(ki.verfuegbar(any())).thenReturn(true);
        lenient().when(kiAufruf.rufKiMitPrompt(any(), anyString(), anyString())).thenReturn(json);
    }

    static String kiTeil(String seiten, String name, String zeilen) {
        return "{\"seiten\":\"" + seiten + "\",\"bezeichnung\":\"" + name + "\",\"art\":\"3.1\",\"zeilen\":[" + zeilen
                + "],\"unsicher\":false}";
    }

    static String ki(String... teile) {
        return "{\"zeugnisse\":[" + String.join(",", teile) + "]}";
    }

    // ------------------------------------------------------------ Ergebnis

    Zeugnis zeige(Long dokument) {
        return ansicht.zeugnis(dokument, ALLES);
    }

    Zeile ersteZeile(Long dokument) {
        return zeige(dokument).teile().getFirst().zeilen().getFirst();
    }

    List<String> materialien(Long projekt) {
        return projektZeugnisse.liste(projekt, SEITE, ALLES).zeugnisse().eintraege().stream()
                .map(ProjektZeugnis::material).toList();
    }

    static TeilEingabe eingabe(Teil t, String seiten) {
        return new TeilEingabe(t.id(), seiten, t.bezeichnung(), t.art(), t.zeilen().stream().map(Zeile::id).toList());
    }

    /** Teilt von Hand: je Zeile ein Teil mit den genannten Seiten. */
    Zeugnis teileVonHand(Long dokument, String... seiten) {
        Zeugnis vorher = zeige(dokument);
        List<Zeile> zeilen = vorher.teile().stream().flatMap(t -> t.zeilen().stream()).toList();
        List<TeilEingabe> teile = new ArrayList<>();
        for (int i = 0; i < seiten.length; i++) {
            Zeile z = zeilen.get(i);
            teile.add(new TeilEingabe(i == 0 ? vorher.teile().getFirst().id() : null, seiten[i], z.bezeichnung(),
                    "3.1", List.of(z.id())));
        }
        aufteilen.speichere(dokument, new AufteilungEingabe(vorher.version(), teile), max);
        return zeige(dokument);
    }

    static void erwarte(HttpStatus status, String meldung, ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getReason()).contains(meldung);
        });
    }

    static ZeugnisSicht nur(LieferantDokumentTyp... typen) {
        return new ZeugnisSicht(Set.of(typen), true);
    }
}
