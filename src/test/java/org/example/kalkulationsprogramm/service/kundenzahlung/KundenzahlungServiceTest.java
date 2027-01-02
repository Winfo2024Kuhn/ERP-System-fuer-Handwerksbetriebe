package org.example.kalkulationsprogramm.service.kundenzahlung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentAuditAktion;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.KundenzahlungProtokoll;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.Projekt.KundenzahlungRequest;
import org.example.kalkulationsprogramm.mapper.ProjektDokumentMapper;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.KundenzahlungProtokollRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class KundenzahlungServiceTest {

    private static final Long ID = 7L;
    private static final String NUMMER = "RE-2026/12/00001";
    /** Liegt fest in der Vergangenheit, damit kein Test vom heutigen Tag abhängt. */
    private static final LocalDate RECHNUNGSDATUM = LocalDate.of(2026, 6, 1);
    private static final LocalDate IN_DER_FRIST = RECHNUNGSDATUM.plusDays(9);
    private static final LocalDate NACH_DER_FRIST = RECHNUNGSDATUM.plusDays(11);

    @Mock private ProjektDokumentRepository posten;
    @Mock private AusgangsGeschaeftsDokumentRepository dokumente;
    @Mock private FrontendUserProfileRepository profile;
    @Mock private KundenzahlungProtokollRepository protokoll;
    @Mock private AusgangsGeschaeftsDokumentAuditService audit;
    @Mock private ProjektpreisService projektpreise;
    @Mock private ProjektDokumentMapper mapper;

    private final ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
    private final AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
    private final FrontendUserProfile max = new FrontendUserProfile();
    private final Mitarbeiter mitarbeiter = new Mitarbeiter();
    private KundenzahlungService service;

    private KundenzahlungService dienst(Clock clock) {
        return new KundenzahlungService(posten, profile, new Postenstatus(posten, projektpreise),
                new Nettoanteile(dokumente, TestSteuer.ermittlung(Steuerart.REGEL)),
                new Zahlungsprotokoll(dokumente, audit, protokoll), mapper, clock);
    }

    @BeforeEach
    void setUp() {
        service = dienst(Clock.system(TelefonKonfiguration.ZEITZONE));
        rechnung.setId(ID);
        rechnung.setDokumentid(NUMMER);
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setRechnungsdatum(RECHNUNGSDATUM);
        rechnung.setBruttoBetrag(new BigDecimal("1190.00"));
        rechnung.setSkontoProzent(new BigDecimal("2.00"));
        rechnung.setSkontoTage(10);
        dokument.setBetragNetto(new BigDecimal("1000.00"));
        dokument.setBetragBrutto(new BigDecimal("1190.00"));
        max.setId(42L);
        mitarbeiter.setId(5L);
        lenient().when(posten.findGeschaeftsdokumentByIdForUpdate(ID)).thenReturn(Optional.of(rechnung));
        lenient().when(dokumente.findByDokumentNummer(NUMMER)).thenReturn(Optional.of(dokument));
        lenient().when(profile.findById(42L)).thenReturn(Optional.of(max));
        lenient().when(profile.findByMitarbeiterIdAndActiveTrue(5L)).thenReturn(Optional.of(max));
    }

    private static KundenzahlungRequest zahlung(LocalDate am, String betrag, boolean restErlassen) {
        return new KundenzahlungRequest(true, am, betrag == null ? null : new BigDecimal(betrag), restErlassen);
    }

    private static KundenzahlungRequest zurueck() {
        return new KundenzahlungRequest(false, null, null, false);
    }

    private void setze(KundenzahlungRequest anfrage) {
        service.setze(ID, anfrage, 42L, "127.0.0.1");
    }

    private void wirdAbgelehnt(KundenzahlungRequest anfrage, String meldung) {
        assertThatThrownBy(() -> setze(anfrage)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
        verify(posten, never()).saveAndFlush(any());
        verifyNoInteractions(audit, protokoll);
    }

    private String imProtokoll(AusgangsGeschaeftsDokumentAuditAktion aktion) {
        ArgumentCaptor<String> grund = ArgumentCaptor.forClass(String.class);
        verify(audit).protokolliereZahlung(eq(dokument), eq(aktion), eq(max), grund.capture(), any());
        return grund.getValue();
    }

    private void istOffenOhneZahlung() {
        assertThat(rechnung.isBezahlt()).isFalse();
        ohneZahlung();
    }

    private void ohneZahlung() {
        assertThat(rechnung.getBezahltAm()).isNull();
        assertThat(rechnung.getGezahltBrutto()).isNull();
        assertThat(rechnung.getAbzugBrutto()).isNull();
        assertThat(rechnung.getAbzugNetto()).isNull();
        assertThat(rechnung.getAbzugSteuer()).isNull();
        assertThat(rechnung.getAbzugArt()).isNull();
    }

    @Nested
    class Erfassen {

        @Test
        void mitSkontoInDerFrist() {
            setze(zahlung(IN_DER_FRIST, "1166.20", false));

            assertThat(rechnung.isBezahlt()).isTrue();
            assertThat(rechnung.getBezahltAm()).isEqualTo(IN_DER_FRIST);
            assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1166.20");
            assertThat(rechnung.getAbzugBrutto()).isEqualByComparingTo("23.80");
            assertThat(rechnung.getAbzugNetto()).isEqualByComparingTo("20.00");
            assertThat(rechnung.getAbzugSteuer()).isEqualByComparingTo("3.80");
            assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.SKONTO);
            assertThat(rechnung.getBruttoBetrag()).isEqualByComparingTo("1190.00");
            assertThat(imProtokoll(AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_ERFASST))
                    .isEqualTo("Zahlung: 1.166,20 € am 10.06.2026, Skonto 23,80 €");
        }

        @Test
        void nachDerFristNurMitErlassenemRest() {
            wirdAbgelehnt(zahlung(NACH_DER_FRIST, "1166.20", false), "Es fehlen noch 23,80 €. Lass die Rechnung offen "
                    + "oder bestätige, dass du den Rest nicht mehr verlangst.");
            istOffenOhneZahlung();

            setze(zahlung(NACH_DER_FRIST, "1166.20", true));

            assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.NACHLASS);
        }

        @Test
        void mehrAlsOffenIstErlaubtUndKeinAbzug() {
            setze(zahlung(IN_DER_FRIST, "1195", false));

            assertThat(rechnung.isBezahlt()).isTrue();
            assertThat(rechnung.getAbzugBrutto()).isNull();
            assertThat(rechnung.getAbzugArt()).isNull();
        }

        @Test
        void datumUndBetragWerdenGeprueft() {
            wirdAbgelehnt(zahlung(null, "10", false), KundenzahlungService.DATUM_FEHLT);
            wirdAbgelehnt(zahlung(LocalDate.now(TelefonKonfiguration.ZEITZONE).plusDays(1), "10", false), KundenzahlungService.DATUM_ZUKUNFT);
            wirdAbgelehnt(zahlung(RECHNUNGSDATUM.minusDays(1), "10", false), KundenzahlungService.DATUM_ZU_FRUEH);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = { "0", "-1", "0.001", "10000000000000", "1E+999999", "1E-999999" })
        void ungueltigerBetrag(String betrag) {
            wirdAbgelehnt(zahlung(IN_DER_FRIST, betrag, true), KundenzahlungService.BETRAG_UNGUELTIG);
        }

        @Test
        void stornierteRechnungBleibtErledigt() {
            when(posten.istStorniert(NUMMER)).thenReturn(true);

            wirdAbgelehnt(zahlung(IN_DER_FRIST, "1190", false), KundenzahlungService.STORNIERT);
            wirdAbgelehnt(zurueck(), KundenzahlungService.STORNIERT);
        }

        @Test
        void hochgeladeneRechnungStehtImEigenenProtokoll() {
            when(dokumente.findByDokumentNummer(NUMMER)).thenReturn(Optional.empty());

            setze(zahlung(IN_DER_FRIST, "1166.20", false));

            ArgumentCaptor<KundenzahlungProtokoll> eintrag = ArgumentCaptor.forClass(KundenzahlungProtokoll.class);
            verify(protokoll).save(eintrag.capture());
            assertThat(eintrag.getValue().getRechnungId()).isEqualTo(ID);
            assertThat(eintrag.getValue().getRechnungsnummer()).isEqualTo(NUMMER);
            assertThat(eintrag.getValue().getBearbeiterId()).isEqualTo(42L);
            assertThat(eintrag.getValue().getGrund()).contains("1.166,20 €", "Skonto 23,80 €");
            verifyNoInteractions(audit);
            // Ohne eigenes Dokument gilt die Umsatzsteuer der Firmeneinstellung
            assertThat(rechnung.getAbzugNetto()).isEqualByComparingTo("20.00");
        }
    }

    @Nested
    class AendernUndZuruecknehmen {

        @Test
        void aendernRechnetDenAbzugNeuUndNenntBeideStaende() {
            setze(zahlung(IN_DER_FRIST, "1166.20", false));
            setze(zahlung(IN_DER_FRIST, "1190.00", false));

            assertThat(rechnung.getAbzugBrutto()).isNull();
            assertThat(imProtokoll(AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_GEAENDERT)).isEqualTo("Zahlung geändert: "
                    + "vorher 1.166,20 € am 10.06.2026, Skonto 23,80 €; jetzt 1.190,00 € am 10.06.2026");
        }

        @Test
        void gleicheZahlungNocheinmalStehtNichtDoppeltImProtokoll() {
            setze(zahlung(IN_DER_FRIST, "1166.20", false));
            setze(zahlung(IN_DER_FRIST, "1166.2", false));

            verify(audit, never()).protokolliereZahlung(any(),
                    eq(AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_GEAENDERT), any(), any(), any());
        }

        @Test
        void altbestandBekommtDatumUndBetragNachgetragen() {
            rechnung.setBezahlt(true);

            setze(zahlung(IN_DER_FRIST, "1190.00", false));

            assertThat(imProtokoll(AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_ERFASST)).contains("1.190,00 €");
        }

        @Test
        void zuruecknehmenLeertAlles() {
            setze(zahlung(IN_DER_FRIST, "1166.20", false));
            setze(zurueck());

            istOffenOhneZahlung();
            assertThat(imProtokoll(AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_ZURUECK))
                    .isEqualTo("Zahlung zurückgenommen: vorher 1.166,20 € am 10.06.2026, Skonto 23,80 €");
        }

        @Test
        void offeneRechnungZuruecknehmenAendertNichts() {
            setze(zurueck());

            verify(posten, never()).saveAndFlush(any());
            verifyNoInteractions(audit);
        }

        @Test
        void ganzGutgeschriebeneRechnungBleibtErledigt() {
            rechnung.setGutgeschrieben(new BigDecimal("1190.00"));
            rechnung.setBezahlt(true);
            wirdAbgelehnt(zurueck(), KundenzahlungService.GUTGESCHRIEBEN);

            setze(zahlung(IN_DER_FRIST, "100.00", false));
            setze(zurueck());

            assertThat(rechnung.isBezahlt()).isTrue();
            ohneZahlung();
        }
    }

    @Nested
    class Kasse {

        @Test
        void barzahlungMitRestIstNachlass() {
            service.bucheBar(rechnung, beleg(13L, NACH_DER_FRIST), true, mitarbeiter);

            assertThat(rechnung.isBezahlt()).isTrue();
            assertThat(rechnung.getAbzugArt()).isEqualTo(KundenabzugArt.NACHLASS);
            assertThat(imProtokoll(AusgangsGeschaeftsDokumentAuditAktion.ZAHLUNG_ERFASST))
                    .startsWith("Barzahlung über die Kasse: 1.166,20 €");
        }

        /** Dieselben Regeln wie im Büro; die Kasse prüft vor dem Buchen, damit nichts liegen bleibt. */
        @Test
        void restOhneSkontoBrauchtDieBestaetigung() {
            BigDecimal betrag = new BigDecimal("1166.20");
            service.pruefeBarzahlung(rechnung, IN_DER_FRIST, betrag, false);
            service.pruefeBarzahlung(rechnung, NACH_DER_FRIST, betrag, true);
            service.pruefeBarzahlung(rechnung, NACH_DER_FRIST, new BigDecimal("1200"), false);

            String meldung = "Es fehlen noch 23,80 €. Lass die Rechnung offen oder bestätige, dass du den Rest nicht "
                    + "mehr verlangst.";
            erwarte400(() -> service.pruefeBarzahlung(rechnung, NACH_DER_FRIST, betrag, false), meldung);
            erwarte400(() -> service.bucheBar(rechnung, beleg(13L, NACH_DER_FRIST), false, mitarbeiter), meldung);

            istOffenOhneZahlung();
            verifyNoInteractions(audit, protokoll);
        }

        /** Das Geld kam vor der Rechnung in die Kasse; beim Bearbeiten steht das Datum schon so da. */
        @Test
        void gespeichertesDatumVorDerRechnungDarfBleiben() {
            LocalDate vorher = RECHNUNGSDATUM.minusDays(3);
            service.bucheBar(rechnung, beleg(13L, vorher), false, mitarbeiter);

            setze(zahlung(vorher, "1190.00", false));
            assertThat(rechnung.getBezahltAm()).isEqualTo(vorher);
            assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo("1190.00");

            erwarte400(() -> setze(zahlung(vorher.plusDays(1), "1190.00", false)), KundenzahlungService.DATUM_ZU_FRUEH);
            setze(zurueck());
            erwarte400(() -> setze(zahlung(vorher, "1190.00", false)), KundenzahlungService.DATUM_ZU_FRUEH);
        }

        private void erwarte400(ThrowingCallable aufruf, String meldung) {
            assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getReason()).isEqualTo(meldung);
            });
        }

        @Test
        void barstornoOeffnetDieRechnungWieder() {
            service.bucheBar(rechnung, beleg(13L, IN_DER_FRIST), false, mitarbeiter);

            barstornoErgibt(13L, Barstorno.Art.WIEDER_OFFEN);

            istOffenOhneZahlung();
            assertThat(rechnung.getKassenbelegId()).isNull();
        }

        /** Nur der Tag ist anders, das Geld ist dasselbe aus der Kasse. */
        @Test
        void imBueroGeaendertesDatumBehaeltDenBeleg() {
            service.bucheBar(rechnung, beleg(13L, IN_DER_FRIST), false, mitarbeiter);
            setze(zahlung(NACH_DER_FRIST, "1166.2", true));

            barstornoErgibt(13L, Barstorno.Art.WIEDER_OFFEN);

            istOffenOhneZahlung();
        }

        @Test
        void zuruecknehmenUndNeuErfassenLoestDenBeleg() {
            service.bucheBar(rechnung, beleg(13L, IN_DER_FRIST), false, mitarbeiter);
            setze(zurueck());
            setze(zahlung(IN_DER_FRIST, "1166.20", false));

            bleibtStehen("1166.20");
        }

        @Test
        void andererBetragImBueroLoestDenBeleg() {
            service.bucheBar(rechnung, beleg(13L, IN_DER_FRIST), false, mitarbeiter);
            setze(zahlung(IN_DER_FRIST, "1190.00", false));

            bleibtStehen("1190.00");
        }

        private void bleibtStehen(String betrag) {
            Barstorno storno = barstornoErgibt(13L, Barstorno.Art.ANDERE_ZAHLUNG);

            assertThat(storno.hinweis()).isEqualTo("Die Rechnung " + NUMMER + " bleibt bezahlt, weil dort eine andere "
                    + "Zahlung steht. Prüf sie in den Offenen Posten.");
            assertThat(rechnung.isBezahlt()).isTrue();
            assertThat(rechnung.getGezahltBrutto()).isEqualByComparingTo(betrag);
        }

        /** Barzahlungen von vor V495 tragen weder Datum noch Betrag. */
        @Test
        void barstornoOeffnetAuchAlteBarzahlungen() {
            rechnung.setBezahlt(true);

            barstornoErgibt(13L, Barstorno.Art.WIEDER_OFFEN);

            istOffenOhneZahlung();
        }

        @Test
        void barstornoLaesstStornierteRechnungErledigt() {
            service.bucheBar(rechnung, beleg(13L, IN_DER_FRIST), false, mitarbeiter);
            when(posten.istStorniert(NUMMER)).thenReturn(true);

            assertThat(barstornoErgibt(13L, Barstorno.Art.UNVERAENDERT).hinweis()).isNull();

            assertThat(rechnung.isBezahlt()).isTrue();
            ohneZahlung();
        }

        @Test
        void barstornoOhneRechnungOderSchonOffenTutNichts() {
            barstornoErgibt(13L, Barstorno.Art.UNVERAENDERT);
            when(posten.findGeschaeftsdokumentByIdForUpdate(ID)).thenReturn(Optional.empty());
            barstornoErgibt(13L, Barstorno.Art.UNVERAENDERT);

            verify(posten, never()).saveAndFlush(any());
        }

        private Barstorno barstornoErgibt(Long belegId, Barstorno.Art erwartet) {
            Barstorno storno = service.nimmBarzahlungZurueck(beleg(belegId, IN_DER_FRIST), mitarbeiter, null);
            assertThat(storno.art()).isEqualTo(erwartet);
            return storno;
        }

        private Beleg beleg(Long id, LocalDate am) {
            Beleg beleg = new Beleg();
            beleg.setId(id);
            beleg.setAusgangsrechnungId(ID);
            beleg.setBelegDatum(am);
            beleg.setBetragBrutto(new BigDecimal("1166.20"));
            return beleg;
        }
    }

    /** In Berlin ist schon der 11., in UTC noch der 10. */
    @Test
    void zukunftZaehltNachDerBetriebszeit() {
        service = dienst(Clock.fixed(Instant.parse("2026-06-10T22:30:00Z"), TelefonKonfiguration.ZEITZONE));

        wirdAbgelehnt(zahlung(LocalDate.of(2026, 6, 12), "10", true), KundenzahlungService.DATUM_ZUKUNFT);
        service.setze(ID, zahlung(LocalDate.of(2026, 6, 11), "10", true), null, null);
        assertThat(rechnung.getBezahltAm()).isEqualTo(LocalDate.of(2026, 6, 11));
    }

    @Test
    void mahnungLaesstSichNichtAlsBezahltMarkieren() {
        rechnung.setGeschaeftsdokumentart("Mahnung");
        wirdAbgelehnt(zahlung(IN_DER_FRIST, "1190.00", false), KundenzahlungService.MAHNUNG);

        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setMahnstufe(Mahnstufe.ERSTE_MAHNUNG);
        rechnung.setBezahlt(true);
        wirdAbgelehnt(zurueck(), "Eine Mahnung lässt sich nicht als bezahlt markieren. "
                + "Markier die Rechnung als bezahlt.");
    }

    @Test
    void unbekanntIst404UndKeineRechnung400() {
        when(posten.findGeschaeftsdokumentByIdForUpdate(anyLong())).thenReturn(Optional.empty());
        when(posten.findById(Long.MAX_VALUE)).thenReturn(Optional.empty());
        when(posten.findById(8L)).thenReturn(Optional.of(new ProjektDokument()));

        assertThatThrownBy(() -> service.setze(Long.MAX_VALUE, zurueck(), null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service.setze(8L, zurueck(), null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getReason()).isEqualTo(KundenzahlungService.KEINE_RECHNUNG));
    }
}
