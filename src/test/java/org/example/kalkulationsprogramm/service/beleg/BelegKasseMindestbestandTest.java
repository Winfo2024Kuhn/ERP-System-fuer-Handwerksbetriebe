package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.*;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Tests fuer die Bar-Saldo-Validierung in {@code BelegBearbeitung.aendern} und
 * {@code BelegUmbuchung.anlegen}: wenn der Beleg validiert wird und eine
 * Bar-Kategorie hat, darf der projizierte Saldo nicht unter den Mindestbestand
 * fallen — sonst HTTP 409.
 *
 * DSGVO-Dummy: nur "Max Mustermann".
 */
@ExtendWith(MockitoExtension.class)
class BelegKasseMindestbestandTest {

    @Mock private BelegRepository belegRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private SachkontoRepository sachkontoRepository;
    @Mock private BelegKette kette;
    @Mock private LieferantDokumentRepository lieferantDokumentRepository;
    @Mock private BelegSplitService belegSplitService;
    @Mock private BelegPositionRepository belegPositionRepository;
    @Mock private KasseSaldoService kasseSaldoService;
    // Seit der Festschreibung schreibt jeder Vorgang einen Protokolleintrag und
    // prueft, ob der Monat schon abgeschlossen ist. Beides wird hier gemockt --
    // getestet wird es in KassenbuchFestschreibungTest.
    @Mock private BelegAuditService auditService;
    @Mock private KassenbuchSchreibschutz schreibschutz;

    private BelegBearbeitung bearbeitung;
    private BelegUmbuchung umbuchung;

    @BeforeEach
    void setUp() {
        BelegMapper mapper = BelegTestBau.mapper(lieferantDokumentRepository, sachkontoRepository,
                belegPositionRepository, new BelegVorschlagService(belegRepository, sachkontoRepository));
        bearbeitung = new BelegBearbeitung(belegRepository, lieferantenRepository, sachkontoRepository,
                belegSplitService, kasseSaldoService, auditService, schreibschutz, kette, null,
                org.mockito.Mockito.mock(Rechnungszahlung.class, i -> ""),
                org.mockito.Mockito.mock(ErzeugteQuittung.class), null, mapper);
        umbuchung = new BelegUmbuchung(belegRepository, sachkontoRepository, kasseSaldoService, auditService, schreibschutz);

        org.mockito.Mockito.lenient()
                .when(belegRepository.save(any(Beleg.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("updateBeleg: Validierung einer KASSE_AUSGABE unter Mindestbestand -> KasseUnterdeckungException")
    void updateBeleg_kasseAusgabeUnterdeckung_wirftException() {
        Beleg vorher = bar(BelegStatus.NEU, BelegKategorie.KASSE_AUSGABE, "1000.00");
        vorher.setSachkonto(new org.example.kalkulationsprogramm.domain.Sachkonto());
        given(belegRepository.findByIdZumAendern(1L)).willReturn(Optional.of(vorher));
        given(kasseSaldoService.projiziereSaldo(any(), any(), any(), any()))
                .willReturn(new BigDecimal("-500.00"));
        org.mockito.Mockito.doThrow(new KasseUnterdeckungException(
                        new BigDecimal("-500.00"), new BigDecimal("0.00")))
                .when(kasseSaldoService).assertSaldoMindestensMindestbestand(any());

        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setStatus("VALIDIERT");

        assertThatThrownBy(() -> bearbeitung.aendern(1L, req, mitarbeiter()))
                .isInstanceOf(KasseUnterdeckungException.class);
        verify(belegRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateBeleg: Unkritische Aenderung (Status bleibt NEU) -> keine Saldo-Pruefung")
    void updateBeleg_statusBleibtNeu_keinePruefung() {
        Beleg vorher = bar(BelegStatus.NEU, BelegKategorie.KASSE_AUSGABE, "1000.00");
        given(belegRepository.findByIdZumAendern(1L)).willReturn(Optional.of(vorher));

        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setBeschreibung("neuer Text");
        // Status NICHT auf VALIDIERT setzen -> keine Pruefung

        bearbeitung.aendern(1L, req, mitarbeiter());

        verify(kasseSaldoService, never()).assertSaldoMindestensMindestbestand(any());
        verify(belegRepository).save(any(Beleg.class));
    }

    @Test
    @DisplayName("updateBeleg: Wechsel auf Nicht-Bar-Kategorie -> keine Unterdeckung moeglich")
    void updateBeleg_wechselAufNichtBar_keinePruefung() {
        Beleg vorher = bar(BelegStatus.NEU, BelegKategorie.KASSE_AUSGABE, "1000.00");
        given(belegRepository.findByIdZumAendern(1L)).willReturn(Optional.of(vorher));

        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setStatus("VALIDIERT");
        req.setBelegKategorie("BANK");

        bearbeitung.aendern(1L, req, mitarbeiter());

        verify(kasseSaldoService, never()).assertSaldoMindestensMindestbestand(any());
    }

    @Test
    @DisplayName("updateBeleg: validierte KASSE_EINNAHME mit ausreichend Saldo -> ok")
    void updateBeleg_kasseEinnahmeImLimit_speichert() {
        Beleg vorher = bar(BelegStatus.NEU, BelegKategorie.KASSE_EINNAHME, "300.00");
        given(belegRepository.findByIdZumAendern(1L)).willReturn(Optional.of(vorher));
        given(kasseSaldoService.projiziereSaldo(any(), any(), any(), any()))
                .willReturn(new BigDecimal("300.00"));
        // assertSaldoMindestens... wirft nicht — Default-Verhalten

        BelegDto.UpdateRequest req = new BelegDto.UpdateRequest();
        req.setStatus("VALIDIERT");

        BelegDto.Response result = bearbeitung.aendern(1L, req, mitarbeiter());

        assertThat(result).isNotNull();
        verify(belegRepository).save(any(Beleg.class));
    }

    @Test
    @DisplayName("createUmbuchung Bar-Kategorie: ueber Mindestbestand -> Beleg gespeichert")
    void createUmbuchung_barOk_speichert() {
        given(kasseSaldoService.projiziereSaldo(any(), any(), any(), any()))
                .willReturn(new BigDecimal("100.00"));

        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("PRIVATEINLAGE");
        req.setBelegDatum(LocalDate.of(2026, 5, 13));
        req.setBetragBrutto(new BigDecimal("100.00"));

        umbuchung.anlegen(req, mitarbeiter());

        verify(belegRepository).save(any(Beleg.class));
    }

    @Test
    @DisplayName("createUmbuchung Bank-Kategorie: keine Saldo-Pruefung")
    void createUmbuchung_bank_keinePruefung() {
        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("BANK");
        req.setBelegDatum(LocalDate.of(2026, 5, 13));
        req.setBetragBrutto(new BigDecimal("100.00"));

        umbuchung.anlegen(req, mitarbeiter());

        verify(kasseSaldoService, never()).assertSaldoMindestensMindestbestand(any());
        verify(belegRepository).save(any(Beleg.class));
    }

    @Test
    @DisplayName("createUmbuchung Privatentnahme mit Unterdeckung -> Exception, kein Save")
    void createUmbuchung_privatentnahme_unterdeckung_wirft() {
        given(kasseSaldoService.projiziereSaldo(any(), any(), any(), any()))
                .willReturn(new BigDecimal("-50.00"));
        org.mockito.Mockito.doThrow(new KasseUnterdeckungException(
                        new BigDecimal("-50.00"), new BigDecimal("0.00")))
                .when(kasseSaldoService).assertSaldoMindestensMindestbestand(any());

        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("PRIVATENTNAHME");
        req.setBelegDatum(LocalDate.of(2026, 5, 13));
        req.setBetragBrutto(new BigDecimal("500.00"));

        assertThatThrownBy(() -> umbuchung.anlegen(req, mitarbeiter()))
                .isInstanceOf(KasseUnterdeckungException.class);
        verify(belegRepository, never()).save(any());
    }

    @Test
    @DisplayName("createUmbuchung: UNZUGEORDNET wird abgelehnt")
    void createUmbuchung_unzugeordnet_wirftFehler() {
        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("UNZUGEORDNET");
        req.setBelegDatum(LocalDate.of(2026, 5, 13));
        req.setBetragBrutto(new BigDecimal("100.00"));

        assertThatThrownBy(() -> umbuchung.anlegen(req, mitarbeiter()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ===================== Helpers =====================

    private static Beleg bar(BelegStatus status, BelegKategorie kategorie, String brutto) {
        Beleg b = new Beleg();
        b.setId(1L);
        b.setStatus(status);
        b.setBelegKategorie(kategorie);
        b.setBetragBrutto(new BigDecimal(brutto));
        return b;
    }

    private static Mitarbeiter mitarbeiter() {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(1L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        return m;
    }
}
