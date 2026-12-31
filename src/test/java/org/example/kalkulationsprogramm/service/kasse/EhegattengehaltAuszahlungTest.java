package org.example.kalkulationsprogramm.service.kasse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlung;
import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlweg;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.KassenbuchMonatsabschluss;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto.FehlbetragQuelle;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto.Uebergabe;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto.Uebergeben;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto.Ueberweisung;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.EhegattengehaltZahlungRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegPdfService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.example.kalkulationsprogramm.service.KassenbuchungService;
import org.example.kalkulationsprogramm.service.beleg.BarausgabeKosten;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

/**
 * Ehegattengehalt gegen eine echte Datenbank: welche Monate offen sind, das Übergeben mit echtem Datum, fehlendes
 * Bargeld und die Sperre gegen doppeltes Buchen. Heute ist der 30.12.2026, Stichtag der 28. Dummy-Person: Erika
 * Musterfrau, 603 € im Monat.
 */
@DataJpaTest
@Import({EhegattengehaltAuszahlung.class, EhegattengehaltFaelligkeit.class, EhegattengehaltKonfiguration.class,
        KassenbuchungService.class, KasseSaldoService.class, KassenbuchSchreibschutz.class,
        EhegattengehaltAuszahlungTest.Uhr.class})
class EhegattengehaltAuszahlungTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 30);
    private static final YearMonth DEZEMBER = YearMonth.of(2026, 12);

    @TestConfiguration
    static class Uhr {
        @Bean
        Clock clock() {
            ZoneId zone = ZoneId.of("Europe/Berlin");
            return Clock.fixed(HEUTE.atTime(9, 0).atZone(zone).toInstant(), zone);
        }
    }

    @Autowired private EhegattengehaltAuszahlung auszahlung;
    @Autowired private EhegattengehaltFaelligkeit faelligkeit;
    @Autowired private EhegattengehaltZahlungRepository zahlungen;
    @Autowired private BelegRepository belege;
    @Autowired private KasseSaldoService saldo;
    @Autowired private EntityManager em;
    @MockitoBean private MitarbeiterMonatslohn monatslohn;
    @MockitoBean private LohnquittungAnhang lohnquittung;
    @MockitoBean private BelegAuditService auditService;
    @MockitoBean private BelegPdfService belegPdfService;
    @MockitoBean private BelegMapper mapper;
    @MockitoBean private BarausgabeKosten barausgabeKosten;
    @MockitoBean private AusgangsGeschaeftsDokumentService ausgangsrechnungen;

    private KasseEinstellung einstellung;
    private Sachkonto lohnkonto;

    @BeforeEach
    void einrichten() {
        lohnkonto = konto("4120", "Löhne und Gehälter", SachkontoTyp.AUFWAND);
        konto("1810", "Privateinlage", SachkontoTyp.PRIVAT);
        konto("1200", "Bank", SachkontoTyp.NEUTRAL);
        Mitarbeiter erika = new Mitarbeiter();
        erika.setVorname("Erika");
        erika.setNachname("Musterfrau");
        em.persist(erika);
        einstellung = new KasseEinstellung();
        einstellung.setMindestbestand(new BigDecimal("50.00"));
        einstellung.setEhegattengehaltAktiv(true);
        einstellung.setEhegattengehaltTag(28);
        einstellung.setEhegattengehaltMitarbeiter(erika);
        einstellung.setEhegattengehaltErinnerungAb("2026-12");
        em.persist(einstellung);
        when(monatslohn.fuer(any(), any())).thenReturn(Optional.of(new BigDecimal("603.00")));
        when(belegPdfService.erzeugeEigenbeleg(any())).thenReturn(new BelegPdfService.ErzeugtesPdf(
                "eigenbeleg-muster.pdf", "eigenbeleg.pdf", "application/pdf", "0".repeat(64)));
    }

    // ---------- Welche Monate sind offen? ----------

    @Test
    void offenAbDemEinschalten_aeltesterZuerst_hoechstensZwoelfZurueck() {
        assertThat(faelligkeit.offeneMonate(einstellung)).containsExactly(DEZEMBER);

        einstellung.setEhegattengehaltErinnerungAb("2026-10");
        assertThat(faelligkeit.offeneMonate(einstellung))
                .containsExactly(YearMonth.of(2026, 10), YearMonth.of(2026, 11), DEZEMBER);

        einstellung.setEhegattengehaltErinnerungAb("2020-01");
        assertThat(faelligkeit.offeneMonate(einstellung)).hasSize(13).startsWith(YearMonth.of(2025, 12));

        einstellung.setEhegattengehaltAktiv(false);
        assertThat(faelligkeit.offeneMonate(einstellung)).isEmpty();
    }

    @Test
    void vorDemStichtagIstDerMonatNochNichtFaellig() {
        einstellung.setEhegattengehaltErinnerungAb("2027-01");

        assertThat(faelligkeit.offeneMonate(einstellung)).isEmpty();
        assertThatThrownBy(() -> auszahlung.uebergib(new Uebergabe("2027-01", HEUTE, null), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Das Ehegattengehalt für Januar 2027 ist nicht fällig.");
    }

    /** Buchungen der alten Automatik haben keinen Eintrag, dort zählt der Monat des Belegdatums. */
    @Test
    void alteLohnbuchungErledigtIhrenMonat_eineStornierteNicht() {
        einstellung.setEhegattengehaltErinnerungAb("2026-11");
        Beleg alt = kasse(BelegKategorie.KASSE_AUSGABE, "603.00", LocalDate.of(2026, 11, 28));
        alt.setSachkonto(lohnkonto);
        alt.setIstUmbuchung(true);
        em.flush();
        assertThat(faelligkeit.offeneMonate(einstellung)).containsExactly(DEZEMBER);

        alt.setStorniertDurchBelegId(99L);
        em.flush();
        assertThat(faelligkeit.offeneMonate(einstellung)).containsExactly(YearMonth.of(2026, 11), DEZEMBER);
    }

    /** Barlohn für jemand anderen steht auf demselben Konto; auch ein alter Ersatzbeleg galt als Umbuchung. */
    @ParameterizedTest
    @CsvSource({"false, SCAN", "false, QUITTUNG", "true, EIGENBELEG"})
    void andererBarlohnErledigtDenMonatNicht(boolean umbuchung, BelegQuelle quelle) {
        Beleg fremd = kasse(BelegKategorie.KASSE_AUSGABE, "450.00", LocalDate.of(2026, 12, 15));
        fremd.setSachkonto(lohnkonto);
        fremd.setIstUmbuchung(umbuchung);
        fremd.setQuelle(quelle);
        em.flush();

        assertThat(faelligkeit.offeneMonate(einstellung)).containsExactly(DEZEMBER);
    }

    // ---------- Übergeben ----------

    @Test
    void uebergeben_buchtDenLohnMitDemEchtenDatum() {
        kasse(BelegKategorie.KASSE_EINNAHME, "1000.00", LocalDate.of(2026, 12, 1));

        Uebergeben ergebnis = auszahlung.uebergib(new Uebergabe("2026-12", LocalDate.of(2026, 12, 29), null), null);

        assertThat(ergebnis.neuerBestand()).isEqualByComparingTo("397.00");
        assertThat(ergebnis.ausgleichBeleg()).isNull();
        EhegattengehaltZahlung zahlung = zahlungen.findByMonat("2026-12").orElseThrow();
        assertThat(zahlung.getZahlweg()).isEqualTo(EhegattengehaltZahlweg.BAR);
        assertThat(zahlung.getBeleg()).returns(LocalDate.of(2026, 12, 29), Beleg::getBelegDatum)
                .returns(BelegKategorie.KASSE_AUSGABE, Beleg::getBelegKategorie)
                .returns(BelegStatus.VALIDIERT, Beleg::getStatus).returns(lohnkonto, Beleg::getSachkonto)
                .returns("Lohn Dezember 2026 Erika Musterfrau", Beleg::getBeschreibung)
                .satisfies(b -> assertThat(b.getBetragBrutto()).isEqualByComparingTo("603.00"));
        verify(lohnquittung).haengeAn(any(), eq(DEZEMBER), eq("Erika Musterfrau"), any());
        verify(auditService).protokolliereErfassung(eq(zahlung.getBeleg()), any(), any());
        assertThat(faelligkeit.offeneMonate(einstellung)).isEmpty();
    }

    @Test
    void zweimalUebergeben_buchtNurEinmal() {
        kasse(BelegKategorie.KASSE_EINNAHME, "5000.00", LocalDate.of(2026, 12, 1));
        auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null);
        long vorher = belege.count();

        konflikt(() -> auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null));
        konflikt(() -> auszahlung.ueberwiesen(new Ueberweisung("2026-12", HEUTE), null));

        assertThat(belege.count()).isEqualTo(vorher);
    }

    /** Übergeben im Folgemonat: Der Lohn zählt für den Monat, für den er ist, nicht für den des Datums. */
    @Test
    void nachtraeglichUebergeben_erledigtNurDenGemeintenMonat() {
        einstellung.setEhegattengehaltErinnerungAb("2026-11");
        kasse(BelegKategorie.KASSE_EINNAHME, "5000.00", LocalDate.of(2026, 12, 1));

        auszahlung.uebergib(new Uebergabe("2026-11", LocalDate.of(2026, 12, 5), null), null);

        assertThat(faelligkeit.offeneMonate(einstellung)).containsExactly(DEZEMBER);
    }

    @Test
    void nachDemStornoIstDerMonatWiederOffen_undLaesstSichNeuBuchen() {
        kasse(BelegKategorie.KASSE_EINNAHME, "5000.00", LocalDate.of(2026, 12, 1));
        auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null);
        Beleg falsch = zahlungen.findByMonat("2026-12").orElseThrow().getBeleg();
        falsch.setStorniertDurchBelegId(99L);
        em.flush();
        assertThat(faelligkeit.offeneMonate(einstellung)).containsExactly(DEZEMBER);

        auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null);

        assertThat(zahlungen.count()).isEqualTo(1);
        assertThat(zahlungen.findByMonat("2026-12").orElseThrow().getBeleg()).isNotSameAs(falsch);
        assertThat(faelligkeit.offeneMonate(einstellung)).isEmpty();
    }

    // ---------- Geld reicht nicht ----------

    @Test
    void geldFehlt_ohneQuelleWirdNichtsGebucht() {
        kasse(BelegKategorie.KASSE_EINNAHME, "527.30", LocalDate.of(2026, 12, 1));

        assertThatThrownBy(() -> auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null))
                .isInstanceOfSatisfying(KassengeldFehltException.class,
                        e -> assertThat(e.getFehlbetrag()).isEqualByComparingTo("125.70"));

        assertThat(belege.count()).isEqualTo(1);
        assertThat(zahlungen.count()).isZero();
        verify(auditService, never()).protokolliereErfassung(any(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({"EIGENES_GELD, PRIVATEINLAGE, 1810", "VON_DER_BANK, KASSE_EINNAHME, 1200"})
    void geldFehlt_ausgleichIstGenauDerFehlbetrag(FehlbetragQuelle quelle, BelegKategorie kategorie, String konto) {
        kasse(BelegKategorie.KASSE_EINNAHME, "527.30", LocalDate.of(2026, 12, 1));

        Uebergeben ergebnis = auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, quelle), null);

        assertThat(ergebnis.neuerBestand()).isEqualByComparingTo("50.00");
        assertThat(belege.findAll()).hasSize(3).filteredOn(b -> b.getBetragBrutto().compareTo(
                new BigDecimal("125.70")) == 0).singleElement()
                .returns(kategorie, Beleg::getBelegKategorie).returns(HEUTE, Beleg::getBelegDatum)
                .returns(konto, b -> b.getSachkonto().getNummer());
    }

    // ---------- Überweisung ----------

    @Test
    void ueberwiesen_haktDenMonatAb_ohneBuchung() {
        Ueberweisung ergebnis = auszahlung.ueberwiesen(new Ueberweisung("2026-12", HEUTE), null);

        assertThat(ergebnis).isEqualTo(new Ueberweisung("2026-12", HEUTE));
        assertThat(belege.count()).isZero();
        assertThat(saldo.berechneAktuellenSaldo()).isEqualByComparingTo("0");
        assertThat(faelligkeit.offeneMonate(einstellung)).isEmpty();
        assertThat(zahlungen.findByMonat("2026-12").orElseThrow().getZahlweg())
                .isEqualTo(EhegattengehaltZahlweg.UEBERWEISUNG);
    }

    // ---------- Ungültige Eingaben und Sperren ----------

    @Test
    void datumInDerZukunftOderFehlend_400() {
        assertThatThrownBy(() -> auszahlung.uebergib(new Uebergabe("2026-12", HEUTE.plusDays(1), null), null))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("liegt in der Zukunft");
        assertThatThrownBy(() -> auszahlung.ueberwiesen(new Ueberweisung("2026-12", null), null))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Trag ein, wann das Geld geflossen ist.");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "Dezember", "2026-13", "'; DROP TABLE beleg; --", "<script>alert(1)</script>"})
    void ungueltigerMonat_400(String monat) {
        assertThatThrownBy(() -> auszahlung.uebergib(new Uebergabe(monat, HEUTE, null), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Wähl den Monat aus, für den das Gehalt ist.");
    }

    @Test
    void ausgeschaltetOderOhneMonatslohn_400() {
        when(monatslohn.fuer(any(), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("kein fester Monatslohn");

        einstellung.setEhegattengehaltAktiv(false);
        em.flush();
        assertThatThrownBy(() -> auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("ausgeschaltet");
    }

    @Test
    void abgeschlossenerMonat_nichtsGebucht() {
        kasse(BelegKategorie.KASSE_EINNAHME, "5000.00", LocalDate.of(2026, 12, 1));
        KassenbuchMonatsabschluss abschluss = new KassenbuchMonatsabschluss();
        abschluss.setJahr(2026);
        abschluss.setMonat(12);
        abschluss.setAbgeschlossenAm(LocalDateTime.of(2026, 12, 30, 8, 0));
        abschluss.setAnfangsbestand(BigDecimal.ZERO);
        abschluss.setEndbestand(BigDecimal.ZERO);
        abschluss.setSummeEinnahmen(BigDecimal.ZERO);
        abschluss.setSummeAusgaben(BigDecimal.ZERO);
        abschluss.setAnzahlBelege(0);
        abschluss.setChainIndex(1L);
        abschluss.setEntryHash("0".repeat(64));
        em.persist(abschluss);
        em.flush();

        assertThatThrownBy(() -> auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null))
                .isInstanceOf(KassenbuchGesperrtException.class);
        assertThat(belege.count()).isEqualTo(1);
    }

    private static void konflikt(Runnable aufruf) {
        assertThatThrownBy(aufruf::run).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.getReason()).isEqualTo("Das Ehegattengehalt für Dezember 2026 ist schon erledigt.");
        });
    }

    private Beleg kasse(BelegKategorie kategorie, String betrag, LocalDate datum) {
        Beleg b = new Beleg();
        b.setBelegKategorie(kategorie);
        b.setStatus(BelegStatus.VALIDIERT);
        b.setBetragBrutto(new BigDecimal(betrag));
        b.setBelegDatum(datum);
        b.setUploadDatum(datum.atTime(8, 0));
        return belege.saveAndFlush(b);
    }

    private Sachkonto konto(String nummer, String bezeichnung, SachkontoTyp typ) {
        Sachkonto konto = new Sachkonto();
        konto.setNummer(nummer);
        konto.setBezeichnung(bezeichnung);
        konto.setKontoTyp(typ);
        em.persist(konto);
        return konto;
    }
}
