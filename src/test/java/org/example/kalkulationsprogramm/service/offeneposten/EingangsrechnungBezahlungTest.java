package org.example.kalkulationsprogramm.service.offeneposten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsRueckstellung;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.offeneposten.BezahltAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelBezahltAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelBezahltErgebnis;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungenJeLieferant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class EingangsrechnungBezahlungTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 20);

    private LieferantGeschaeftsdokumentRepository repository;
    private AnmeldeCodes anmeldeCodes;
    private LieferantDokumentZugriffService zugriff;
    private EingangsrechnungBezahlung bezahlung;
    private RechnungsRueckstellung rueckstellung;
    private LieferantGeschaeftsdokument gd;
    private final Map<Long, LieferantGeschaeftsdokument> bestand = new HashMap<>();
    private LieferantBankverbindung konto;

    @BeforeEach
    void setUp() {
        repository = mock(LieferantGeschaeftsdokumentRepository.class);
        zugriff = mock(LieferantDokumentZugriffService.class);
        anmeldeCodes = mock(AnmeldeCodes.class);
        var recht = new RechnungsGenehmigungRecht(anmeldeCodes, mock(FrontendUserProfileService.class));
        Clock clock = Clock.fixed(HEUTE.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        BankverbindungenJeLieferant verbindungen = mock(BankverbindungenJeLieferant.class);
        rueckstellung = mock(RechnungsRueckstellung.class);
        bezahlung = new EingangsrechnungBezahlung(repository, zugriff, recht, mock(EingangsrechnungAnzeige.class),
                verbindungen, rueckstellung, clock);
        rechte(true, true);
        konto = new LieferantBankverbindung();
        konto.setId(9L);
        konto.setIban("DE02120300000000202051");
        konto.setAktiv(true);
        konto.setBestaetigt(true);
        konto.setStandard(true);
        konto.setQuelle(BankverbindungQuelle.HAND);
        when(verbindungen.fuer(any())).thenReturn(Map.of(7L, List.of(konto)));
        when(repository.findAllById(any())).thenAnswer(a -> {
            Collection<Long> ids = a.getArgument(0);
            return ids.stream().map(bestand::get).filter(java.util.Objects::nonNull).toList();
        });
        when(zugriff.sichtbareTypen(any(), any())).thenReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.RECHNUNG)));
        gd = new LieferantGeschaeftsdokument();
        gd.setId(1L);
        var dokument = new LieferantDokument();
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        var lieferant = new Lieferanten();
        lieferant.setId(7L);
        dokument.setLieferant(lieferant);
        gd.setDokument(dokument);
        gd.setGenehmigt(true);
        gd.setBetragBrutto(new BigDecimal("1190.00"));
        gd.setDokumentDatum(HEUTE.minusDays(2));
        gd.setSkontoProzent(new BigDecimal("2"));
        gd.setSkontoTage(10);
        when(repository.findById(1L)).thenReturn(Optional.of(gd));
        bestand.put(1L, gd);
    }

    /** Der Aufrufer (Token „t“) mit den Haken seiner Abteilung; das Recht selbst ist echt. */
    private void rechte(boolean genehmigen, boolean sehen) {
        var abteilung = new Abteilung();
        abteilung.setDarfRechnungenGenehmigen(genehmigen);
        abteilung.setDarfRechnungenSehen(sehen);
        var mitarbeiter = new Mitarbeiter();
        mitarbeiter.setVorname("Max");
        mitarbeiter.setNachname("Mustermann");
        mitarbeiter.getAbteilungen().add(abteilung);
        when(anmeldeCodes.findeAktiven("t")).thenReturn(Optional.of(mitarbeiter));
    }

    @Test
    void mitBetragSpeichertDenBetragUndSkontoMarke() {
        gd.setGezahltBestaetigen(true);

        bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, new BigDecimal("1100")), "t", null);

        assertThat(gd.getBezahlt()).isTrue();
        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1100.00");
        assertThat(gd.getMitSkonto()).isTrue();
        assertThat(gd.getBezahltAm()).isEqualTo(HEUTE);
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void ohneBetragGiltDerVorschlag() {
        bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, null), "t", null);

        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1166.20");
    }

    @Test
    void hakenRausSetztAllesZurueck() {
        gd.bezahleVonHand(new BigDecimal("1166.20"), HEUTE);

        bezahlung.setzeBezahlt(1L, new BezahltAnfrage(false, null), "t", null);

        assertThat(gd.getBezahlt()).isFalse();
        assertThat(gd.getTatsaechlichGezahlt()).isNull();
        assertThat(gd.getBezahltAm()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-5", "100000000.00", "1.001" })
    void ungueltigerBetrag400(String betrag) {
        assertThatThrownBy(() -> bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, new BigDecimal(betrag)), "t",
                null)).hasMessageContaining(GezahltBetrag.MELDUNG);
        verify(repository, never()).save(any());
    }

    @Test
    void hoechstbetragIstErlaubt() {
        bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, new BigDecimal("99999999.99")), "t", null);

        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("99999999.99");
    }

    @Test
    void unbekannteOderNichtSichtbareRechnung404() {
        gd.getDokument().setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        assertThatThrownBy(() -> bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, null), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> bezahlung.aendereGezahlt(Long.MAX_VALUE, BigDecimal.TEN, "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void betragAendernNurBeiBezahlten() {
        assertThatThrownBy(() -> bezahlung.aendereGezahlt(1L, BigDecimal.TEN, "t", null))
                .hasMessageContaining(EingangsrechnungBezahlung.NICHT_BEZAHLT);

        gd.markiereAutomatischBezahlt(HEUTE);
        assertThat(gd.getGezahltBestaetigen()).isTrue();
        bezahlung.aendereGezahlt(1L, new BigDecimal("1190"), "t", null);

        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1190.00");
        assertThat(gd.getMitSkonto()).isFalse();
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void sammelBezahltUeberspringtBezahlteUnbekannteUndGesperrte() {
        var zwei = rechnung(2L);
        zwei.bezahleVonHand(BigDecimal.ONE, HEUTE.minusDays(3));
        var vier = rechnung(4L);
        vier.setGenehmigt(false);

        SammelBezahltErgebnis ergebnis = bezahlung.bezahltSammel(new SammelBezahltAnfrage(HEUTE, List.of(
                new SammelBezahltAnfrage.Posten(1L, new BigDecimal("1166.20")),
                new SammelBezahltAnfrage.Posten(2L, BigDecimal.TEN),
                new SammelBezahltAnfrage.Posten(3L, BigDecimal.TEN),
                new SammelBezahltAnfrage.Posten(4L, BigDecimal.TEN))), "t", null);

        assertThat(ergebnis.anzahl()).isEqualTo(1);
        assertThat(ergebnis.uebersprungen()).isEqualTo(3);
        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1166.20");
        assertThat(zwei.getTatsaechlichGezahlt()).isEqualByComparingTo("1");
        assertThat(vier.getBezahlt()).isFalse();
        verify(repository, never()).findById(2L);
    }

    @Test
    void sammelBezahltUeberspringtUnbestaetigteBankverbindung() {
        konto.setBestaetigt(false);

        SammelBezahltErgebnis ergebnis = bezahlung.bezahltSammel(new SammelBezahltAnfrage(HEUTE,
                List.of(new SammelBezahltAnfrage.Posten(1L, BigDecimal.TEN))), "t", null);

        assertThat(ergebnis.anzahl()).isZero();
        assertThat(ergebnis.uebersprungen()).isEqualTo(1);
        assertThat(gd.getBezahlt()).isFalse();
    }

    /** Gesammelt nie, einzeln schon: Sonst verfiele womöglich der Skonto. */
    @Test
    void zurueckgestellteWerdenGesammeltUebersprungenEinzelnAberBezahlt() {
        rechnung(2);
        when(rueckstellung.fuer(any())).thenReturn(Map.of(2L, new ZurueckgestelltDto(
                ZurueckgestelltDto.Grund.WARE_FEHLT, "2 Stk Rohr 60,3 fehlen (Lieferschein 4711).", 5L)));

        SammelBezahltErgebnis ergebnis = bezahlung.bezahltSammel(new SammelBezahltAnfrage(HEUTE, List.of(
                new SammelBezahltAnfrage.Posten(1L, BigDecimal.TEN),
                new SammelBezahltAnfrage.Posten(2L, BigDecimal.TEN))), "t", null);

        assertThat(ergebnis.anzahl()).isEqualTo(1);
        assertThat(ergebnis.uebersprungen()).isEqualTo(1);
        assertThat(bestand.get(2L).getBezahlt()).isNotEqualTo(Boolean.TRUE);

        when(repository.findById(2L)).thenReturn(Optional.of(bestand.get(2L)));
        bezahlung.setzeBezahlt(2L, new BezahltAnfrage(true, null), "t", null);
        assertThat(bestand.get(2L).getBezahlt()).isTrue();
    }

    private LieferantGeschaeftsdokument rechnung(long id) {
        var r = new LieferantGeschaeftsdokument();
        r.setId(id);
        r.setDokument(gd.getDokument());
        r.setGenehmigt(true);
        r.setBetragBrutto(new BigDecimal("100.00"));
        bestand.put(id, r);
        return r;
    }

    @Test
    void gutschriftMitBetrag400OhneBetragNurHaken() {
        gd.getDokument().setTyp(LieferantDokumentTyp.GUTSCHRIFT);
        gd.setBetragBrutto(new BigDecimal("-119.00"));
        when(zugriff.sichtbareTypen(any(), any())).thenReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.GUTSCHRIFT)));

        assertThatThrownBy(() -> bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, new BigDecimal("10")), "t",
                null)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo("Bei Gutschriften wird kein Betrag erfasst.");
                });
        verify(repository, never()).save(any());

        bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, null), "t", null);
        assertThat(gd.getBezahlt()).isTrue();
        assertThat(gd.getTatsaechlichGezahlt()).isNull();

        assertThatThrownBy(() -> bezahlung.aendereGezahlt(1L, BigDecimal.TEN, "t", null))
                .hasMessageContaining(EingangsrechnungBezahlung.GUTSCHRIFT_OHNE_BETRAG);
    }

    @Test
    void nurSehenDarfNurGenehmigteBezahltSetzen() {
        rechte(false, true);
        gd.setGenehmigt(false);
        assertThatThrownBy(() -> bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, null), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> bezahlung.aendereGezahlt(1L, BigDecimal.TEN, "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        gd.setGenehmigt(true);
        bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, null), "t", null);
        assertThat(gd.getBezahlt()).isTrue();
    }

    @Test
    void ohneLeserechtGibtEsDieRechnungNicht() {
        rechte(false, false);

        assertThatThrownBy(() -> bezahlung.setzeBezahlt(1L, new BezahltAnfrage(true, null), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(repository, never()).save(any());
    }

    @Test
    void sammelBezahltPrueftAllesVorDemSchreiben() {
        var anfrage = new SammelBezahltAnfrage(HEUTE, List.of(
                new SammelBezahltAnfrage.Posten(1L, new BigDecimal("10")),
                new SammelBezahltAnfrage.Posten(2L, BigDecimal.ZERO)));

        assertThatThrownBy(() -> bezahlung.bezahltSammel(anfrage, "t", null))
                .hasMessageContaining(GezahltBetrag.MELDUNG_JE_RECHNUNG);
        assertThat(gd.getBezahlt()).isNotEqualTo(Boolean.TRUE);
        assertThatThrownBy(() -> bezahlung.bezahltSammel(new SammelBezahltAnfrage(HEUTE.plusYears(1),
                List.of(new SammelBezahltAnfrage.Posten(1L, BigDecimal.TEN))), "t", null))
                .hasMessageContaining(EingangsrechnungBezahlung.BEZAHLT_AM_UNGUELTIG);
        assertThatThrownBy(() -> bezahlung.bezahltSammel(new SammelBezahltAnfrage(HEUTE,
                List.of(new SammelBezahltAnfrage.Posten(-1L, BigDecimal.TEN))), "t", null))
                .hasMessageContaining("Ungültige ID.");
    }

    @Test
    void sammelBezahltOhneSehenUndGenehmigen403() {
        rechte(false, false);

        assertThatThrownBy(() -> bezahlung.bezahltSammel(new SammelBezahltAnfrage(HEUTE,
                List.of(new SammelBezahltAnfrage.Posten(1L, BigDecimal.TEN))), "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getReason()).isEqualTo(
                            "Das dürfen nur Mitarbeiter, die Eingangsrechnungen sehen oder genehmigen dürfen.");
                });
        verify(repository, never()).save(any());
    }

    /** Buchhaltung: genehmigte markieren geht, nicht genehmigte zählen als übersprungen. */
    @Test
    void sammelBezahltMitNurSehenUeberspringtNichtGenehmigte() {
        rechte(false, true);
        var anfrage = new SammelBezahltAnfrage(HEUTE, List.of(new SammelBezahltAnfrage.Posten(1L, BigDecimal.TEN)));
        gd.setGenehmigt(false);

        assertThat(bezahlung.bezahltSammel(anfrage, "t", null)).isEqualTo(new SammelBezahltErgebnis(0, 1));
        assertThat(gd.getBezahlt()).isNotEqualTo(Boolean.TRUE);

        gd.setGenehmigt(true);
        assertThat(bezahlung.bezahltSammel(anfrage, "t", null)).isEqualTo(new SammelBezahltErgebnis(1, 0));
        assertThat(gd.getBezahlt()).isTrue();
        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("10.00");
    }

    @Test
    void sammelBezahltOhneDokumenttypRechtRechnungUeberspringtAlles() {
        rechte(false, true);
        when(zugriff.sichtbareTypen(any(), any())).thenReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN)));

        var ergebnis = bezahlung.bezahltSammel(new SammelBezahltAnfrage(HEUTE,
                List.of(new SammelBezahltAnfrage.Posten(1L, BigDecimal.TEN))), "t", null);

        assertThat(ergebnis).isEqualTo(new SammelBezahltErgebnis(0, 1));
        verify(repository, never()).save(any());
    }

    @Test
    void sammelBezahltOhneGenehmigungsrechtHoechstensRechnungsbetrag() {
        rechte(false, true);
        var zweite = new LieferantGeschaeftsdokument();
        zweite.setId(2L);
        zweite.setDokument(gd.getDokument());
        zweite.setGenehmigt(true);
        zweite.setBetragBrutto(new BigDecimal("50.00"));
        bestand.put(2L, zweite);
        var zuHoch = new SammelBezahltAnfrage(HEUTE, List.of(
                new SammelBezahltAnfrage.Posten(1L, new BigDecimal("1190")),
                new SammelBezahltAnfrage.Posten(2L, new BigDecimal("50.01"))));

        assertThatThrownBy(() -> bezahlung.bezahltSammel(zuHoch, "t", null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo("Der Betrag darf nicht höher sein als der Rechnungsbetrag.");
                });
        assertThat(gd.getBezahlt()).isFalse();
        verify(repository, never()).save(any());

        // Nicht sichtbare Rechnung: still übersprungen, die Meldung verriete sonst ihren Betrag.
        zweite.setGenehmigt(false);
        assertThat(bezahlung.bezahltSammel(zuHoch, "t", null)).isEqualTo(new SammelBezahltErgebnis(1, 1));
    }

    @Test
    void sammelBezahltMitGenehmigungsrechtAuchMehrAlsRechnungsbetrag() {
        rechte(true, false);

        assertThat(bezahlung.bezahltSammel(new SammelBezahltAnfrage(HEUTE,
                List.of(new SammelBezahltAnfrage.Posten(1L, new BigDecimal("1200")))), "t", null))
                .isEqualTo(new SammelBezahltErgebnis(1, 0));
    }
}
