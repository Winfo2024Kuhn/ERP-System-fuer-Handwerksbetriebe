package org.example.kalkulationsprogramm.service.zeitbuchung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Tagesgrenze am PC: Ohne Admin-Recht nur der heutige Tag, geprüft an altem und neuem Stand der Buchung.
 * Bei Ablehnung wird nichts gespeichert und nichts protokolliert. Dummy-Daten: Max Mustermann.
 */
@ExtendWith(MockitoExtension.class)
class ZeitbuchungTagesgrenzeTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 28);
    private static final ZeitkorrekturRecht NUR_HEUTE = new ZeitkorrekturRecht(HEUTE, true);
    private static final ZeitkorrekturRecht FREI = new ZeitkorrekturRecht(HEUTE, false);

    @Mock private ZeitbuchungRepository buchungen;
    @Mock private MitarbeiterRepository mitarbeiter;
    @Mock private ProjektRepository projekte;
    @Mock private ArbeitsgangStundensatzRepository stundensaetze;
    @Mock private ArbeitsgangRepository arbeitsgaenge;
    @Mock private ZeitbuchungAuditService audit;
    @Mock private MonatsSaldoService monatsSaldo;
    @InjectMocks private ZeitbuchungBearbeitung bearbeitung;

    private final Mitarbeiter max = new Mitarbeiter();

    @BeforeEach
    void setUp() {
        max.setId(3L);
        lenient().when(mitarbeiter.findById(3L)).thenReturn(Optional.of(max));
        lenient().when(buchungen.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Zeitbuchung vorhanden(String beginn, String ende) {
        Zeitbuchung b = new Zeitbuchung();
        b.setId(100L);
        b.setMitarbeiter(max);
        b.setStartZeit(LocalDateTime.parse(beginn));
        b.setEndeZeit(ende == null ? null : LocalDateTime.parse(ende));
        b.setVersion(1);
        given(buchungen.findById(100L)).willReturn(Optional.of(b));
        return b;
    }

    private static Map<String, Object> pause(String beginn, String ende) {
        Map<String, Object> data = new HashMap<>(Map.of("mitarbeiterId", 3, "projektId", -1, "typ", "PAUSE"));
        if (beginn != null) {
            data.put("startZeit", beginn);
        }
        if (ende != null) {
            data.put("endeZeit", ende);
        }
        return data;
    }

    private void abgelehnt(ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(e.getReason()).isEqualTo(ZeitkorrekturRecht.NUR_ADMIN);
        });
        verify(buchungen, never()).save(any());
        verify(buchungen, never()).deleteById(anyLong());
        verifyNoInteractions(audit);
        verify(monatsSaldo, never()).invalidiereFuerDateTime(any(), any());
    }

    // ==================== Anlegen ====================

    @ParameterizedTest
    @CsvSource({ "2026-12-27T08:00:00,2026-12-27T09:00:00", "2026-12-29T08:00:00,2026-12-29T09:00:00",
            "2026-12-27T08:00:00,", "2026-12-28T22:00:00,2026-12-29T00:00:00", "," })
    void nachtragenFuerAndereTageAbgelehnt(String beginn, String ende) {
        abgelehnt(() -> bearbeitung.nachtragen(pause(beginn, ende), max, NUR_HEUTE));
    }

    @Test
    void nachtragenFuerHeuteErlaubt() {
        bearbeitung.nachtragen(pause("2026-12-28T08:00:00", "2026-12-28T09:00:00"), max, NUR_HEUTE);
        verify(buchungen).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = { "2026-12-27T08:00:00", "2026-12-29T08:00:00" })
    void ohneTagesgrenzeSindAndereTageWieBisherErlaubt(String beginn) {
        bearbeitung.nachtragen(pause(beginn, null), max, FREI);
        verify(buchungen).save(any());
    }

    // ==================== Ändern ====================

    @Test
    void notizAnHeutigerBuchungErlaubt() {
        Zeitbuchung b = vorhanden("2026-12-28T08:00:00", "2026-12-28T09:00:00");
        bearbeitung.aendern(100L, Map.of("notiz", "neu"), "Tippfehler", max, NUR_HEUTE);
        assertThat(b.getNotiz()).isEqualTo("neu");
    }

    @Test
    void notizAnGestrigerBuchungAbgelehntUndUnveraendert() {
        Zeitbuchung b = vorhanden("2026-12-27T08:00:00", "2026-12-27T09:00:00");
        abgelehnt(() -> bearbeitung.aendern(100L, Map.of("notiz", "neu"), "Tippfehler", max, NUR_HEUTE));
        assertThat(b.getNotiz()).isNull();
    }

    @Test
    void gestrigeBuchungNichtAufHeuteVerschiebbar() {
        vorhanden("2026-12-27T08:00:00", "2026-12-27T09:00:00");
        abgelehnt(() -> bearbeitung.aendern(100L,
                Map.of("startZeit", "2026-12-28T08:00:00", "endeZeit", "2026-12-28T09:00:00"), "Grund", max, NUR_HEUTE));
    }

    @ParameterizedTest
    @CsvSource({ "2026-12-27T08:00:00,2026-12-27T09:00:00", "2026-12-29T08:00:00,2026-12-29T09:00:00",
            "2026-12-27T23:00:00,2026-12-28T09:00:00", "2026-12-28T08:00:00,2026-12-29T01:00:00" })
    void heutigeBuchungNichtWegschiebbar(String beginn, String ende) {
        vorhanden("2026-12-28T08:00:00", "2026-12-28T09:00:00");
        abgelehnt(() -> bearbeitung.aendern(100L, Map.of("startZeit", beginn, "endeZeit", ende), "Grund", max, NUR_HEUTE));
    }

    @Test
    void altesEndeAnAnderemTagAbgelehnt() {
        vorhanden("2026-12-28T20:00:00", "2026-12-29T02:00:00");
        abgelehnt(() -> bearbeitung.aendern(100L, Map.of("endeZeit", "2026-12-28T22:00:00"), "Grund", max, NUR_HEUTE));
    }

    @Test
    void gesternBegonneneOffeneBuchungNichtAbschliessbar() {
        vorhanden("2026-12-27T08:00:00", null);
        abgelehnt(() -> bearbeitung.aendern(100L, Map.of("endeZeit", "2026-12-28T09:00:00"), "Grund", max, NUR_HEUTE));
    }

    @Test
    void ohneTagesgrenzeVerschiebenInBeideRichtungenErlaubt() {
        Zeitbuchung b = vorhanden("2026-12-27T08:00:00", null);
        bearbeitung.aendern(100L, Map.of("startZeit", "2026-12-28T08:00:00"), "Grund", max, FREI);
        bearbeitung.aendern(100L, Map.of("startZeit", "2026-12-26T08:00:00"), "Grund", max, FREI);
        assertThat(b.getStartZeit()).isEqualTo(LocalDateTime.of(2026, 12, 26, 8, 0));
    }

    // ==================== Stornieren ====================

    @ParameterizedTest
    @ValueSource(strings = { "2026-12-27T08:00:00", "2026-12-29T08:00:00" })
    void stornierenAndererTageAbgelehnt(String beginn) {
        vorhanden(beginn, null);
        abgelehnt(() -> bearbeitung.stornieren(100L, "weg", max, NUR_HEUTE));
    }

    @Test
    void stornierenZaehltNurDerBeginn() {
        vorhanden("2026-12-28T20:00:00", "2026-12-29T02:00:00");
        bearbeitung.stornieren(100L, "weg", max, NUR_HEUTE);
        verify(buchungen).deleteById(100L);
    }

    @Test
    void stornierenUnbekannterIdWieBisher() {
        given(buchungen.findById(404L)).willReturn(Optional.empty());
        bearbeitung.stornieren(404L, null, max, NUR_HEUTE);
        verify(buchungen).deleteById(404L);
        verifyNoInteractions(audit);
    }

    // ==================== Abgeschlossener Monat geht vor ====================

    @Test
    void festgeschriebenerMonatHatVorrangVorDerTagesgrenze() {
        vorhanden("2026-11-10T08:00:00", null);
        given(monatsSaldo.isMonatFestgeschrieben(3L, 2026, 11)).willReturn(true);
        assertThatThrownBy(() -> bearbeitung.nachtragen(pause("2026-11-10T08:00:00", null), max, NUR_HEUTE))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);
        assertThatThrownBy(() -> bearbeitung.aendern(100L, Map.of("notiz", "x"), "Grund", max, NUR_HEUTE))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);
        assertThatThrownBy(() -> bearbeitung.stornieren(100L, null, max, NUR_HEUTE))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);
        verifyNoInteractions(audit);
    }

    @Test
    void festgeschriebenerMonatBleibtAuchOhneTagesgrenzeGesperrt() {
        vorhanden("2026-11-10T08:00:00", null);
        given(monatsSaldo.isMonatFestgeschrieben(3L, 2026, 11)).willReturn(true);
        assertThatThrownBy(() -> bearbeitung.stornieren(100L, null, max, FREI))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);
        verify(buchungen, never()).deleteById(anyLong());
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void verschiebenInEinenFestgeschriebenenMonatGesperrt(boolean nurHeute) {
        Zeitbuchung b = vorhanden("2026-12-28T08:00:00", "2026-12-28T09:00:00");
        lenient().when(monatsSaldo.isMonatFestgeschrieben(3L, 2026, 11)).thenReturn(true);

        assertThatThrownBy(() -> bearbeitung.aendern(100L,
                Map.of("startZeit", "2026-11-30T08:00:00", "endeZeit", "2026-11-30T09:00:00"), "Grund", max,
                new ZeitkorrekturRecht(HEUTE, nurHeute)))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);

        // Geprüft wird vor dem Setzen: Die Buchung trägt noch den alten Stand.
        assertThat(b.getStartZeit()).isEqualTo(LocalDateTime.of(2026, 12, 28, 8, 0));
        assertThat(b.getEndeZeit()).isEqualTo(LocalDateTime.of(2026, 12, 28, 9, 0));
        verify(buchungen, never()).save(any());
        verifyNoInteractions(audit);
        verify(monatsSaldo, never()).invalidiereFuerDateTime(any(), any());
    }

    // ==================== Monatssaldo nach dem Ändern ====================

    @ParameterizedTest
    @ValueSource(strings = { "2026-11-30T08:00:00", "2025-12-28T08:00:00" })
    void monatswechselVerwirftBeideMonate(String neuerBeginn) {
        vorhanden("2026-12-28T08:00:00", null);
        bearbeitung.aendern(100L, Map.of("startZeit", neuerBeginn), "Grund", max, FREI);
        verify(monatsSaldo).invalidiereFuerDateTime(3L, LocalDateTime.of(2026, 12, 28, 8, 0));
        verify(monatsSaldo).invalidiereFuerDateTime(3L, LocalDateTime.parse(neuerBeginn));
    }

    @Test
    void gleicherMonatWirdNurEinmalVerworfen() {
        vorhanden("2026-12-28T08:00:00", null);
        bearbeitung.aendern(100L, Map.of("startZeit", "2026-12-01T08:00:00"), "Grund", max, FREI);
        verify(monatsSaldo).invalidiereFuerDateTime(any(), any());
    }
}
