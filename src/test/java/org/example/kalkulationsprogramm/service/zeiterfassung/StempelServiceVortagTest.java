package org.example.kalkulationsprogramm.service.zeiterfassung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.example.kalkulationsprogramm.service.ZeitbuchungUeberschneidungService;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Die Tagesgrenze am PC ({@code ZeitkorrekturRegel}) gilt nicht für das Handy: Was gestern ohne Netz gestempelt
 * wurde, kommt heute mit der echten Uhrzeit an. Der Nachtrag nach einem Auto-Stop steht in
 * {@link StempelServiceVerspaeteterStopTest}. Dummy-Daten: Max Mustermann.
 */
@ExtendWith(MockitoExtension.class)
class StempelServiceVortagTest {

    private static final String TOKEN = "test-token-max-mustermann";
    private static final LocalDateTime GESTERN_SIEBEN = LocalDate.now().minusDays(1).atTime(7, 0);

    @Mock private ProjektRepository projekte;
    @Mock private AnmeldeCodes anmeldeCodes;
    @Mock private ArbeitsgangRepository arbeitsgaenge;
    @Mock private ZeitbuchungRepository buchungen;
    @Mock private ArbeitsgangStundensatzRepository stundensaetze;
    @Mock private ZeitbuchungAuditService audit;
    @Mock private MonatsSaldoService monatsSaldo;
    @Mock private ZeitkontoService zeitkonto;
    @Mock private ZeitbuchungUeberschneidungService ueberschneidung;

    private StempelService service;
    private final Mitarbeiter max = new Mitarbeiter();

    @BeforeEach
    void setUp() {
        service = ZeiterfassungDienste.stempel(anmeldeCodes, projekte, arbeitsgaenge, stundensaetze, buchungen, audit,
                monatsSaldo, ueberschneidung, zeitkonto);
        max.setId(42L);
        max.setFuehrtZeitkonto(true);
        when(anmeldeCodes.findeAktivenZumSperren(TOKEN)).thenReturn(Optional.of(max));
        lenient().when(zeitkonto.versionAm(eq(42L), any())).thenReturn(Optional.of(new ZeitkontoVersion()));
        lenient().when(buchungen.findByMitarbeiterIdAndEndeZeitIsNull(42L)).thenReturn(List.of());
        lenient().when(buchungen.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Zeitbuchung gespeichert() {
        ArgumentCaptor<Zeitbuchung> buchung = ArgumentCaptor.forClass(Zeitbuchung.class);
        verify(buchungen).save(buchung.capture());
        return buchung.getValue();
    }

    @Test
    void anstechenVomVortagWirdMitDerGestempeltenZeitGebucht() {
        when(projekte.findById(100L)).thenReturn(Optional.of(new Projekt()));
        when(arbeitsgaenge.findById(200L)).thenReturn(Optional.of(new Arbeitsgang()));
        lenient().when(stundensaetze.findTopByArbeitsgangIdAndJahrOrderByIdDesc(eq(200L), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(Optional.of(new ArbeitsgangStundensatz()));

        service.startZeiterfassung(TOKEN, 100L, 200L, null, GESTERN_SIEBEN, "start-1");

        assertThat(gespeichert().getStartZeit()).isEqualTo(GESTERN_SIEBEN);
    }

    @Test
    void pauseVomVortagWirdMitDerGestempeltenZeitGebucht() {
        service.startPause(TOKEN, GESTERN_SIEBEN, "pause-1");

        assertThat(gespeichert().getStartZeit()).isEqualTo(GESTERN_SIEBEN);
    }

    @Test
    void feierabendVomVortagBeendetDieNochOffeneBuchungVonGestern() {
        Zeitbuchung offen = new Zeitbuchung();
        offen.setId(1L);
        offen.setMitarbeiter(max);
        offen.setStartZeit(GESTERN_SIEBEN);
        offen.setVersion(1);
        when(buchungen.findFirstByMitarbeiterIdAndEndeZeitIsNullOrderByStartZeitDesc(42L)).thenReturn(Optional.of(offen));

        service.stopZeiterfassung(TOKEN, GESTERN_SIEBEN.plusHours(9), "stop-1");

        assertThat(offen.getEndeZeit()).isEqualTo(GESTERN_SIEBEN.plusHours(9));
        verify(buchungen).save(offen);
    }
}
