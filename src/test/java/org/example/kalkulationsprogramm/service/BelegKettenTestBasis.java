package org.example.kalkulationsprogramm.service;


import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;
import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.KostenstellenTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.JahresSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sicht;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AnalyseBausteine;
import org.example.kalkulationsprogramm.service.dokumentanalyse.BelegVerknuepfung;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentKiAufruf;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau;
import org.example.kalkulationsprogramm.service.dokumentanalyse.PositionenNachlese;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.ObjectMapper;

/**
 * Gemeinsamer Aufbau für Tests des Belegscanners gegen eine echte (H2-)Datenbank. Das Einordnen in
 * die Kette läuft erst nach dem Commit in eigener Transaktion, deshalb ohne Test-Transaktion;
 * die Datenbank wird nach jedem Test geleert.
 *
 * <p>Nur der KI-Aufruf ist ersetzt. Nur Dummy-Daten, alle Nummern erfunden.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ org.example.kalkulationsprogramm.service.beleg.BelegBearbeitung.class,
        org.example.kalkulationsprogramm.service.beleg.BelegKette.class,
        org.example.kalkulationsprogramm.service.beleg.ScanDokumentAnlage.class,
        org.example.kalkulationsprogramm.service.beleg.ScanDokumentEntfernung.class,
        org.example.kalkulationsprogramm.service.beleg.ScanDokumentSperren.class,
        org.example.kalkulationsprogramm.service.beleg.DoppelSuche.class,
        org.example.kalkulationsprogramm.service.beleg.DoppelZahlung.class,
        org.example.kalkulationsprogramm.service.beleg.BelegKostenUmzug.class,
        org.example.kalkulationsprogramm.service.beleg.BelegKettenNachlauf.class,
        org.example.kalkulationsprogramm.service.beleg.ScanZahlstand.class,
        org.example.kalkulationsprogramm.service.beleg.BarausgabeKosten.class,
        org.example.kalkulationsprogramm.service.beleg.Rechnungszahlung.class,
        org.example.kalkulationsprogramm.service.beleg.BelegDokumente.class,
        org.example.kalkulationsprogramm.service.beleg.BelegKostenAnzeige.class,
        org.example.kalkulationsprogramm.service.beleg.BelegZusatzLader.class,
        LieferantDokumentZuordnungService.class,
        LieferantVorauskasseAutoAssigner.class,
        BelegPositionenLeser.class, org.example.kalkulationsprogramm.service.scan.ScanAnnahme.class,
        org.example.kalkulationsprogramm.service.scan.LieferantVorschlaege.class,
        org.example.kalkulationsprogramm.service.beleg.BelegAbfrage.class,
        org.example.kalkulationsprogramm.service.beleg.BelegZugriff.class,
        org.example.kalkulationsprogramm.mapper.BelegMapper.class, BelegKiAnalyseService.class, BelegZuordnungService.class,
        AnalyseBausteine.class, LieferantDokumentAbgleich.class, GespeichertePositionen.class,
        org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich.class,
        org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern.class, SystemSettingsService.class,
        LieferantDokumentPositionService.class, AufteilungsUebernahme.class, LieferantDokumentPositionLeser.class,
        LieferantDokumentDateiService.class, LieferantDokumentPositionNachtrag.class,
        org.example.kalkulationsprogramm.service.wareneingang.WareneingangEinstellung.class,
        org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz.class,
        org.example.kalkulationsprogramm.service.wareneingang.WareneingangVerlaufBuch.class,
        org.example.kalkulationsprogramm.service.wareneingang.LieferscheinPositionen.class,
        org.example.kalkulationsprogramm.service.wareneingang.LieferscheinNachlesen.class,
        org.example.kalkulationsprogramm.service.wareneingang.LaufendesNachlesen.class,
        BelegKettenTestBasis.Konfiguration.class })
abstract class BelegKettenTestBasis {

    @TestConfiguration
    static class Konfiguration {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults()
                    .findAndAddModules()
                    .build();
        }

        @Bean(name = "taskExecutor")
        TaskExecutor taskExecutor() {
            return new SyncTaskExecutor();
        }

        @Bean(name = "textbezugExecutor")
        TaskExecutor textbezugExecutor() {
            return new SyncTaskExecutor();
        }

        /** Für den Bankverbindungs-Abgleich beim Einlesen (echte Bean, echte Repositories). */
        @Bean
        java.time.Clock clock() {
            return java.time.Clock.systemDefaultZone();
        }
    }

    @Autowired protected org.example.kalkulationsprogramm.service.beleg.BelegBearbeitung bearbeitung;
    @Autowired protected BelegKiAnalyseService belegKiAnalyseService;
    @Autowired protected BelegRepository belegRepository;
    @Autowired protected LieferantDokumentRepository dokumentRepository;
    @Autowired protected LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Autowired protected LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    @Autowired protected LieferantenRepository lieferantenRepository;
    @Autowired protected PlatformTransactionManager transactionManager;
    @Autowired protected EntityManager em;
    @Autowired protected org.example.kalkulationsprogramm.repository.KostenstelleRepository kostenstellenRepository;

    // Externes (KI über Spy) und Nachbardienste ohne Bezug zur Zuordnung
    @MockitoSpyBean protected DokumentVorschau vorschauSpy;
    @MockitoSpyBean protected DokumentKiAufruf kiAufrufSpy;
    @MockitoSpyBean protected PositionenNachlese nachleseSpy;
    @MockitoSpyBean protected BelegVerknuepfung verknuepfungSpy;
    @MockitoBean protected ZugferdExtractorService zugferdExtractorService;
    @MockitoBean protected org.example.kalkulationsprogramm.service.ki.KiDienst kiDienst;
    @MockitoBean protected BelegKiKostenkontoService kostenkontoService;
    @MockitoBean protected BelegSplitService belegSplitService;
    @MockitoBean protected KasseSaldoService kasseSaldoService;
    @MockitoBean protected org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean protected BelegAuditService auditService;
    // Zahlung auf die Kundenrechnung ist hier nicht Thema, das Kassenbuch braucht den Dienst nur zum Start
    @MockitoBean protected org.example.kalkulationsprogramm.service.kundenzahlung.KundenzahlungService kundenzahlungen;
    @MockitoBean protected KassenbuchSchreibschutz schreibschutz;
    @MockitoBean protected org.example.kalkulationsprogramm.service.beleg.ErzeugteQuittung quittung;
    @MockitoBean protected BelegVorschlagService vorschlagService;
    // Belege hier haben keinen Hochlader, dann gilt die Art laut KI
    @MockitoBean protected org.example.kalkulationsprogramm.service.scan.ScanZugriff scanZugriff;

    protected TransactionTemplate tx;

    @BeforeEach
    void vorbereiten() {
        tx = new TransactionTemplate(transactionManager);
    }

    @AfterEach
    void raeumeAuf() {
        tx.executeWithoutResult(status -> {
            em.createQuery("DELETE FROM WareneingangVerlauf").executeUpdate();
            em.createQuery("DELETE FROM WareneingangKontrolle").executeUpdate();
            em.createQuery("DELETE FROM LieferantDokumentPosition").executeUpdate();
            em.createQuery("DELETE FROM BelegKostenstellenAnteil").executeUpdate();
            em.createQuery("DELETE FROM LieferantDokumentProjektAnteil").executeUpdate();
            sperreRepository.deleteAll();
            dokumentRepository.findAll().forEach(d -> {
                d.getVerknuepfteDokumente().clear();
                dokumentRepository.save(d);
            });
            dokumentRepository.flush();
            dokumentRepository.deleteAll();
            dokumentRepository.flush();
            em.createQuery("DELETE FROM LieferantBankverbindung").executeUpdate();
            em.createQuery("DELETE FROM BelegAnhang").executeUpdate();
            em.createQuery("DELETE FROM EhegattengehaltZahlung").executeUpdate();
            belegRepository.deleteAll();
            lieferantenRepository.deleteAll();
            kostenstellenRepository.deleteAll();
        });
    }

    /** Lieferant „Muster GmbH“ mit Lieferschein LS-31000555; liefert [lieferantId, lieferscheinId]. */
    protected Long[] lieferantMitLieferschein() {
        return tx.execute(status -> {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Muster GmbH");
            lieferant = lieferantenRepository.saveAndFlush(lieferant);
            LieferantDokument ls = new LieferantDokument();
            ls.setLieferant(lieferant);
            ls.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            ls.setUploadDatum(LocalDateTime.of(2026, 6, 2, 8, 0));
            ls = dokumentRepository.saveAndFlush(ls);
            LieferantGeschaeftsdokument lsDaten = new LieferantGeschaeftsdokument();
            lsDaten.setDokument(ls);
            lsDaten.setDokumentNummer("LS-31000555");
            lsDaten.setDokumentDatum(LocalDate.of(2026, 6, 2));
            geschaeftsdokumentRepository.saveAndFlush(lsDaten);
            return new Long[] { lieferant.getId(), ls.getId() };
        });
    }

    protected Long beleg(Long lieferantId) {
        return tx.execute(status -> {
            Beleg b = new Beleg();
            if (lieferantId != null) {
                b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            }
            b.setOriginalDateiname("scan.jpg");
            b.setGespeicherterDateiname("muster-scan.jpg");
            b.setMimeType("image/jpeg");
            b.setUploadDatum(LocalDateTime.of(2026, 6, 12, 9, 0));
            return belegRepository.saveAndFlush(b).getId();
        });
    }

    protected LieferantDokumentDto.AnalyzeResponse kiRechnung() {
        return LieferantDokumentDto.AnalyzeResponse.builder()
                .dokumentTyp(LieferantDokumentTyp.RECHNUNG)
                .dokumentNummer("RE-33000777")
                .dokumentDatum(LocalDate.of(2026, 6, 10))
                .betragNetto(new BigDecimal("100.00"))
                .betragBrutto(new BigDecimal("119.00"))
                .referenzNummer("LS-31000555")
                .build();
    }

    protected List<String> offenePosten() {
        return tx.execute(s -> geschaeftsdokumentRepository.findAllOffeneEingangsrechnungen().stream()
                .map(LieferantGeschaeftsdokument::getDokumentNummer).toList());
    }

    /** Speichert wie „Geprüft“ im Prüf-Fenster: Erst danach steht eine Rechnung in der Kette. */
    protected BelegDto.Response aendern(Long belegId, Consumer<BelegDto.UpdateRequest> felder) {
        return speichern(belegId, r -> {
            r.setStatus("VALIDIERT");
            felder.accept(r);
        });
    }

    /** Altbestand: Früher stand eine Rechnung schon vor dem Prüfen in der Kette. */
    protected void nochUngeprueft(Long belegId) {
        tx.executeWithoutResult(s -> belegRepository.findById(belegId).orElseThrow().setStatus(BelegStatus.NEU));
    }

    /** Speichert nur die gesendeten Felder, ohne den Beleg zu prüfen. */
    protected BelegDto.Response speichern(Long belegId, Consumer<BelegDto.UpdateRequest> felder) {
        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        felder.accept(req);
        return bearbeitung.aendern(belegId, req, null);
    }

    protected Long rechnungsBeleg(Consumer<Beleg> anpassen) {
        Long id = beleg(null);
        tx.executeWithoutResult(s -> {
            Beleg b = belegRepository.findById(id).orElseThrow();
            b.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
            b.setBelegNummer("RE-1");
            b.setBelegDatum(LocalDate.of(2026, 6, 10));
            b.setBetragNetto(new BigDecimal("100.00"));
            b.setBetragBrutto(new BigDecimal("119.00"));
            b.setMwstSatz(new BigDecimal("19"));
            anpassen.accept(b);
            if (b.getBelegKategorie() == BelegKategorie.KASSE_AUSGABE && b.getSachkonto() == null) {
                b.setSachkonto(konto());
            }
        });
        return id;
    }

    /** Konto, das eine Barausgabe zum Prüfen braucht. Läuft in der Transaktion des Aufrufers. */
    protected Sachkonto konto() {
        return em.createQuery("SELECT s FROM Sachkonto s WHERE s.nummer = '4980'", Sachkonto.class).getResultStream()
                .findFirst().orElseGet(() -> {
                    Sachkonto neu = new Sachkonto();
                    neu.setNummer("4980");
                    neu.setBezeichnung("Werkzeug und Kleinmaterial");
                    neu.setKontoTyp(SachkontoTyp.AUFWAND);
                    em.persist(neu);
                    return neu;
                });
    }

    protected Long lieferant(String name) {
        return tx.execute(s -> {
            Lieferanten l = new Lieferanten();
            l.setLieferantenname(name);
            return lieferantenRepository.save(l).getId();
        });
    }

    protected Long kostenstelle(String name) {
        return tx.execute(s -> {
            Kostenstelle k = new Kostenstelle();
            k.setBezeichnung(name);
            k.setTyp(KostenstellenTyp.GEMEINKOSTEN);
            k.setIstFixkosten(true);
            em.persist(k);
            return k.getId();
        });
    }

    protected BelegKostenstellenAnteil anteil(Beleg b, Long ks, Integer prozent, String absolut, int jahre) {
        BelegKostenstellenAnteil a = new BelegKostenstellenAnteil();
        a.setBeleg(b);
        a.setKostenstelle(em.find(Kostenstelle.class, ks));
        a.setProzent(prozent);
        a.setAbsoluterBetrag(absolut == null ? null : new BigDecimal(absolut));
        a.setBeschreibung("Prüfplakette");
        a.setStreckungJahre(jahre);
        a.setStreckungStartJahr(2026);
        a.berechneAnteil(b.getBuchungsbetragNetto(), b.getBuchungsbetragBrutto());
        return a;
    }

    /** Ein Dokument, das ohne den Scan schon da ist (z. B. aus einer E-Mail). */
    protected Long dokument(Long lieferantId, LieferantDokumentTyp typ, String nummer, LocalDate datum,
                            String netto, String brutto) {
        return tx.execute(s -> {
            LieferantDokument d = new LieferantDokument();
            d.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            d.setTyp(typ);
            d.setUploadDatum(LocalDateTime.of(2026, 6, 11, 8, 0));
            d = dokumentRepository.saveAndFlush(d);
            LieferantGeschaeftsdokument g = new LieferantGeschaeftsdokument();
            g.setDokument(d);
            g.setDokumentNummer(nummer);
            g.setDokumentDatum(datum);
            g.setBetragNetto(netto == null ? null : new BigDecimal(netto));
            g.setBetragBrutto(brutto == null ? null : new BigDecimal(brutto));
            geschaeftsdokumentRepository.saveAndFlush(g);
            return d.getId();
        });
    }

    /** Ordnet ein Lieferanten-Dokument einer Kostenstelle zu, wie es die Seite „Bestellungen“ tut. */
    protected void ordneDokumentZu(Long dokumentId, Long kostenstelleId, Integer prozent, String absolut) {
        tx.executeWithoutResult(s -> {
            LieferantDokument d = dokumentRepository.findById(dokumentId).orElseThrow();
            LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
            a.setDokument(d);
            a.setKostenstelle(em.find(Kostenstelle.class, kostenstelleId));
            a.setProzent(prozent);
            a.setAbsoluterBetrag(absolut == null ? null : new BigDecimal(absolut));
            a.setStreckungStartJahr(2026);
            a.berechneAnteil(d.getGeschaeftsdaten().getBetragNetto(), d.getGeschaeftsdaten().getBetragBrutto());
            d.getProjektAnteile().add(a);
        });
    }

    /** Das Lieferanten-Dokument des Belegs mit geladenen Geschäftsdaten. */
    protected LieferantGeschaeftsdokument datenZu(Long belegId) {
        return tx.execute(s -> {
            LieferantGeschaeftsdokument g = dokumentRepository.findByBelegId(belegId).orElseThrow().getGeschaeftsdaten();
            org.hibernate.Hibernate.initialize(g.getDokument());
            return g;
        });
    }

    /** Jahressumme einer Kostenstelle aus der echten Auswertungsabfrage. */
    protected BigDecimal summe(Long kostenstelleId, int jahr) {
        return zeilen(kostenstelleId, jahr).stream().map(JahresSumme::summe).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    protected long anzahl(Long kostenstelleId) {
        return zeilen(kostenstelleId, 2026).stream().mapToLong(JahresSumme::anzahl).sum();
    }

    private List<JahresSumme> zeilen(Long kostenstelleId, int jahr) {
        Sicht alles = new Sicht(EnumSet.allOf(LieferantDokumentTyp.class), true);
        return tx.execute(s -> kostenstellenRepository.jahresSummenJeKostenstelle(alles, jahr, null).stream()
                .filter(z -> z.kostenstelleId() == kostenstelleId).toList());
    }
}
