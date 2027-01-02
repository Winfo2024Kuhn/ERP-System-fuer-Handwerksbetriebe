package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.*;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BelegZahlungsstatusTest {
    @Mock private BelegRepository belegRepository;
    @Mock private LieferantDokumentRepository dokumentRepository;
    @Mock private BelegAuditService auditService;
    @Mock private SachkontoRepository sachkontoRepository;
    private BelegBearbeitung bearbeitung;
    private BelegMapper mapper;
    private Beleg beleg;
    private LieferantGeschaeftsdokument rechnung;
    private final Mitarbeiter pruefer = new Mitarbeiter();

    @BeforeEach
    void setUp() {
        mapper = BelegTestBau.mapper(dokumentRepository, sachkontoRepository,
                mock(BelegPositionRepository.class), new BelegVorschlagService(belegRepository, sachkontoRepository));
        BelegKette kette = new BelegKette(dokumentRepository, mock(DoppelSuche.class),
                mock(ScanDokumentAnlage.class), BelegTestBau.zahlstand(), mock(ScanDokumentEntfernung.class), mock(ScanDokumentSperren.class), mock(BelegKostenUmzug.class), mock(DoppelZahlung.class),
                mock(BelegZuordnungService.class), auditService);
        bearbeitung = new BelegBearbeitung(belegRepository, mock(LieferantenRepository.class), sachkontoRepository,
                mock(BelegSplitService.class), mock(KasseSaldoService.class), auditService,
                mock(KassenbuchSchreibschutz.class), kette, mock(BarausgabeKosten.class),
                mock(Rechnungszahlung.class, i -> ""), mock(ErzeugteQuittung.class),
                mock(BelegAbfrage.class), mapper);
        beleg = new Beleg();
        beleg.setId(1L);
        beleg.setDokumentTyp(LieferantDokumentTyp.RECHNUNG);
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(7L);
        lieferant.setLieferantenname("Musterbaustoffe GmbH");
        beleg.setLieferant(lieferant);
        rechnung = new LieferantGeschaeftsdokument();
        rechnung.setId(90L);
        pruefer.setId(7L);
    }

    @Test
    void bezahltSetztStatusDatumUndProtokoll() {
        verknuepfteRechnung();
        var req = zahlung("BEZAHLT", LocalDate.of(2026, 9, 12));

        var dto = bearbeitung.aendern(1L, req, pruefer);

        assertThat(rechnung.getBezahlt()).isTrue();
        assertThat(rechnung.getBezahltAm()).isEqualTo(LocalDate.of(2026, 9, 12));
        assertThat(dto.getEingangsrechnungBezahlt()).isTrue();
        assertThat(dto.getEingangsrechnungBezahltAm()).isEqualTo(LocalDate.of(2026, 9, 12));
        verify(auditService).protokolliereAenderung(eq(beleg), eq(pruefer),
                contains("Bezahlt: false → true"), isNull());
    }

    @Test
    void bezahltOhneDatumNimmtHeute() {
        verknuepfteRechnung();
        LocalDate vorher = LocalDate.now();
        bearbeitung.aendern(1L, zahlung("BEZAHLT", null), pruefer);
        assertThat(rechnung.getBezahlt()).isTrue();
        assertThat(rechnung.getBezahltAm()).isBetween(vorher, LocalDate.now());
    }

    @Test
    void offenUeberschreibtVorauskasseUndEntferntDatum() {
        verknuepfteRechnung();
        rechnung.setBezahlt(true);
        rechnung.setBereitsGezahlt(true);
        rechnung.setZahlungsart("VORAUSKASSE");
        rechnung.setBezahltAm(LocalDate.of(2026, 9, 10));
        bearbeitung.aendern(1L, zahlung("OFFEN", LocalDate.of(2026, 9, 12)), pruefer);
        assertThat(rechnung.getBezahlt()).isFalse();
        assertThat(rechnung.getBereitsGezahlt()).isFalse();
        assertThat(rechnung.getBezahltAm()).isNull();
        verify(auditService).protokolliereAenderung(eq(beleg), eq(pruefer),
                contains("Bezahlt: true → false"), isNull());
    }

    @Test
    void datumskorrekturWirdAuchBeiBereitsBezahlterRechnungProtokolliert() {
        verknuepfteRechnung();
        rechnung.setBezahlt(true);
        rechnung.setBezahltAm(LocalDate.of(2026, 9, 10));
        bearbeitung.aendern(1L, zahlung("BEZAHLT", LocalDate.of(2026, 9, 12)), pruefer);
        assertThat(rechnung.getBezahltAm()).isEqualTo(LocalDate.of(2026, 9, 12));
        verify(auditService).protokolliereAenderung(eq(beleg), eq(pruefer),
                contains("Bezahlt am: 2026-09-10 → 2026-09-12"), isNull());
    }

    @Test
    void kiErkannteBarzahlungIstImPruefDialogBereitsBezahlt() {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setGeschaeftsdaten(rechnung);
        when(dokumentRepository.findByBelegId(1L)).thenReturn(Optional.of(dokument));
        rechnung.markiereAutomatischBezahlt(LocalDate.of(2026, 9, 12));
        assertThat(mapper.toDto(beleg).getEingangsrechnungBezahlt()).isTrue();
    }

    @Test
    void nurBezahltZaehltImPruefDialog() {
        // Altbestand vor V456: nur der KI-Hinweis, kein Haken -> gilt als offen.
        LieferantDokument dokument = new LieferantDokument();
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setGeschaeftsdaten(rechnung);
        when(dokumentRepository.findByBelegId(1L)).thenReturn(Optional.of(dokument));
        rechnung.setBereitsGezahlt(true);
        rechnung.setBezahlt(false);
        assertThat(mapper.toDto(beleg).getEingangsrechnungBezahlt()).isFalse();
    }

    @Test
    void bezahltImPruefDialogLaesstKiHinweisStehen() {
        verknuepfteRechnung();
        rechnung.markiereAutomatischBezahlt(LocalDate.of(2026, 9, 10));
        bearbeitung.aendern(1L, zahlung("BEZAHLT", LocalDate.of(2026, 9, 12)), pruefer);
        assertThat(rechnung.getBezahlt()).isTrue();
        assertThat(rechnung.getBereitsGezahlt()).isTrue();
        assertThat(rechnung.getBezahltAm()).isEqualTo(LocalDate.of(2026, 9, 12));
    }

    /** Ohne Rechnung beim Lieferanten steht die Wahl nur am Beleg (V492). */
    @Test
    void ohneLieferantBleibtBezahltOhneFolgen() {
        beleg.setLieferant(null);
        when(belegRepository.findByIdZumAendern(1L)).thenReturn(Optional.of(beleg));
        var dto = bearbeitung.aendern(1L, zahlung("BEZAHLT", null), pruefer);
        assertThat(dto.getEingangsrechnungId()).isNull();
        assertThat(dto.getEingangsrechnungBezahlt()).isTrue();
        verifyNoInteractions(auditService);
    }

    @Test
    void ohneGeschaeftsdatenPassiertNichts() {
        when(belegRepository.findByIdZumAendern(1L)).thenReturn(Optional.of(beleg));
        when(dokumentRepository.findByBelegId(1L)).thenReturn(Optional.of(new LieferantDokument()));
        assertThatCode(() -> bearbeitung.aendern(1L, zahlung("OFFEN", null), pruefer))
                .doesNotThrowAnyException();
        verifyNoInteractions(auditService);
    }

    @Test
    void ungueltigerZahlungsstatusWirdVorAenderungenAbgewiesen() {
        when(belegRepository.findByIdZumAendern(1L)).thenReturn(Optional.of(beleg));
        var req = zahlung("UNBEKANNT", null);
        req.setBeschreibung("Geändert");
        assertThatThrownBy(() -> bearbeitung.aendern(1L, req, pruefer))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Zahlungsstatus");
        assertThat(beleg.getBeschreibung()).isNull();
        verifyNoInteractions(dokumentRepository, auditService);
    }

    @Test
    void festschreibungBlockiertKernaenderungenVorZahlung() {
        when(belegRepository.findByIdZumAendern(1L)).thenReturn(Optional.of(beleg));
        beleg.setFestgeschrieben(true);
        beleg.setBetragBrutto(new BigDecimal("25.00"));
        var req = zahlung("BEZAHLT", null);
        req.setBetragBrutto(new BigDecimal("30.00"));
        assertThatThrownBy(() -> bearbeitung.aendern(1L, req, pruefer))
                .isInstanceOf(KassenbuchGesperrtException.class);
        verifyNoInteractions(dokumentRepository, auditService);
        assertThat(beleg.getBetragBrutto()).isEqualByComparingTo("25.00");
    }

    @Test
    void einzelsichtNutztBestehendenRechnungsLookupAuchFuerZahlungsdaten() {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setGeschaeftsdaten(rechnung);
        rechnung.setBezahlt(true);
        rechnung.setBezahltAm(LocalDate.of(2026, 9, 12));
        when(dokumentRepository.findByBelegId(1L)).thenReturn(Optional.of(dokument));
        var dto = mapper.toDto(beleg);
        assertThat(dto.getEingangsrechnungId()).isEqualTo(90L);
        assertThat(dto.getEingangsrechnungBezahlt()).isTrue();
        assertThat(dto.getEingangsrechnungBezahltAm()).isEqualTo(LocalDate.of(2026, 9, 12));
        verify(dokumentRepository, times(1)).findByBelegId(1L);
    }

    @Test
    void listeLaedtKeineVorschlaegeNach() {
        var dto = mapper.toListenDto(beleg, new BelegListenZusatz(Map.of(), Map.of(),
                Map.of(1L, BelegPlatz.RECHNUNGEN), Map.of(), Map.of(), Map.of()));
        assertThat(dto.getVorschlagSachkonto()).isNull();
        verifyNoInteractions(belegRepository, sachkontoRepository);
    }

    @Test
    void vergleichsdatenSindAuchInDerListeVerfuegbar() {
        beleg.setLieferant(null);
        beleg.setQuelle(BelegQuelle.QUITTUNG);
        beleg.setGegenpartei("Max Mustermann");
        beleg.setAusgangsrechnungId(15L);
        beleg.setKiZahlungsart("SEPA");
        beleg.setKiBelegdatum(LocalDate.of(2026, 9, 12));
        beleg.setKiBetragBrutto(new BigDecimal("24.99"));
        beleg.setKiKostenkontoHinweis("Bitte prüfen");
        var dto = mapper.toListenDto(beleg, new BelegListenZusatz(Map.of(), Map.of(),
                Map.of(1L, BelegPlatz.RECHNUNGEN), Map.of(), Map.of(), Map.of()));
        assertThat(dto.getQuelle()).isEqualTo("QUITTUNG");
        assertThat(dto.getGegenpartei()).isEqualTo("Max Mustermann");
        assertThat(dto.getAusgangsrechnungId()).isEqualTo(15L);
        assertThat(dto.getKiZahlungsart()).isEqualTo("SEPA");
        assertThat(dto.getKiBelegdatum()).isEqualTo(LocalDate.of(2026, 9, 12));
        assertThat(dto.getKiBetragBrutto()).isEqualByComparingTo("24.99");
        assertThat(dto.getKiKostenkontoHinweis()).isEqualTo("Bitte prüfen");
        verifyNoInteractions(belegRepository, sachkontoRepository, dokumentRepository);
    }

    private void verknuepfteRechnung() {
        when(belegRepository.findByIdZumAendern(1L)).thenReturn(Optional.of(beleg));
        LieferantDokument dokument = new LieferantDokument();
        dokument.setBeleg(beleg);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setGeschaeftsdaten(rechnung);
        rechnung.setDokument(dokument);
        when(dokumentRepository.findByBelegId(1L)).thenReturn(Optional.of(dokument));
    }

    private BelegDto.UpdateRequest zahlung(String status, LocalDate datum) {
        var req = new BelegDto.UpdateRequest();
        req.setZahlungsstatus(status);
        req.setBezahltAm(datum);
        return req;
    }
}
