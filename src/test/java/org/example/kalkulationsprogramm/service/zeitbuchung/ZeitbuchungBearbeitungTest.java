package org.example.kalkulationsprogramm.service.zeitbuchung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.ErfassungsQuelle;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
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
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Nachtragen, Ändern und Stornieren von Zeitbuchungen am PC (Issue #451). Dummy-Daten: Max Mustermann. */
@ExtendWith(MockitoExtension.class)
class ZeitbuchungBearbeitungTest {

    /** Admin oder Einstellung „andere Tage erlaubt“; die Tagesgrenze selbst prüft {@link ZeitbuchungTagesgrenzeTest}. */
    private static final ZeitkorrekturRecht OHNE_TAGESGRENZE =
            new ZeitkorrekturRecht(LocalDate.of(2026, 9, 1), false);

    @Mock private ZeitbuchungRepository zeitbuchungRepository;
    @Mock private MitarbeiterRepository mitarbeiterRepository;
    @Mock private ProjektRepository projektRepository;
    @Mock private ArbeitsgangStundensatzRepository stundensatzRepository;
    @Mock private ArbeitsgangRepository arbeitsgangRepository;
    @Mock private ZeitbuchungAuditService auditService;
    @Mock private MonatsSaldoService monatsSaldoService;

    @InjectMocks private ZeitbuchungBearbeitung bearbeitung;

    private Mitarbeiter bearbeiter;
    private Mitarbeiter max;

    @BeforeEach
    void setUp() {
        bearbeiter = mitarbeiter(7L);
        max = mitarbeiter(3L);
    }

    private static Mitarbeiter mitarbeiter(long id) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        return m;
    }

    private Zeitbuchung vorhandeneBuchung(long id) {
        Zeitbuchung b = new Zeitbuchung();
        b.setId(id);
        b.setMitarbeiter(max);
        b.setStartZeit(LocalDateTime.of(2026, 9, 1, 7, 0));
        b.setEndeZeit(LocalDateTime.of(2026, 9, 1, 15, 0));
        b.setVersion(1);
        return b;
    }

    private Map<String, Object> pause(String start, String ende) {
        Map<String, Object> data = new HashMap<>();
        data.put("mitarbeiterId", 3);
        data.put("projektId", -1);
        data.put("typ", "PAUSE");
        data.put("startZeit", start);
        if (ende != null) {
            data.put("endeZeit", ende);
        }
        return data;
    }

    private void speichernGibtZurueck() {
        given(zeitbuchungRepository.save(any(Zeitbuchung.class))).willAnswer(inv -> inv.getArgument(0));
    }

    // ==================== Monatssperre ====================

    @Test
    void aendernImFestgeschriebenenMonatWirftUndAendertNichts() {
        Zeitbuchung buchung = vorhandeneBuchung(100L);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(buchung));
        given(monatsSaldoService.isMonatFestgeschrieben(3L, 2026, 9)).willReturn(true);

        assertThatThrownBy(() -> bearbeitung.aendern(100L, Map.of("notiz", "neu"), "Tippfehler", bearbeiter, OHNE_TAGESGRENZE))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class)
                .hasMessage(ZeitbuchungBearbeitung.MONAT_FESTGESCHRIEBEN);

        assertThat(buchung.getNotiz()).isNull();
        verify(zeitbuchungRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void stornierenImFestgeschriebenenMonatWirftUndLoeschtNichts() {
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(vorhandeneBuchung(100L)));
        given(monatsSaldoService.isMonatFestgeschrieben(3L, 2026, 9)).willReturn(true);

        assertThatThrownBy(() -> bearbeitung.stornieren(100L, "weg", bearbeiter, OHNE_TAGESGRENZE))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);

        verify(zeitbuchungRepository, never()).deleteById(anyLong());
        verifyNoInteractions(auditService);
    }

    @Test
    void nachtragenImFestgeschriebenenMonatWirftUndSpeichertNichts() {
        given(mitarbeiterRepository.findById(3L)).willReturn(Optional.of(max));
        given(monatsSaldoService.isMonatFestgeschrieben(3L, 2025, 1)).willReturn(true);

        assertThatThrownBy(() -> bearbeitung.nachtragen(pause("2025-01-15T12:00:00", null), bearbeiter, OHNE_TAGESGRENZE))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);

        verify(zeitbuchungRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void aendernUnbekannterBuchungGibt404() {
        given(zeitbuchungRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> bearbeitung.aendern(999L, Map.of(), "Grund", bearbeiter, OHNE_TAGESGRENZE))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Diese Zeitbuchung gibt es nicht mehr.");
                });
    }

    // ==================== Stundensatz ====================

    private Map<String, Object> arbeitMitArbeitsgang() {
        Projekt projekt = new Projekt();
        projekt.setId(5L);
        given(projektRepository.findById(5L)).willReturn(Optional.of(projekt));
        given(mitarbeiterRepository.findById(3L)).willReturn(Optional.of(max));
        speichernGibtZurueck();
        Map<String, Object> data = new HashMap<>();
        data.put("mitarbeiterId", 3);
        data.put("projektId", 5);
        data.put("arbeitsgangId", 11);
        data.put("startZeit", "2026-09-01T07:00:00");
        data.put("endeZeit", "2026-09-01T08:00:00");
        return data;
    }

    private static ArbeitsgangStundensatz satz(int jahr) {
        ArbeitsgangStundensatz s = new ArbeitsgangStundensatz();
        s.setJahr(jahr);
        return s;
    }

    @Test
    void stundensatzDesBuchungsjahresHatVorrang() {
        Map<String, Object> data = arbeitMitArbeitsgang();
        ArbeitsgangStundensatz satz2026 = satz(2026);
        given(stundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(11L, 2026)).willReturn(Optional.of(satz2026));

        Zeitbuchung b = bearbeitung.nachtragen(data, bearbeiter, OHNE_TAGESGRENZE);

        assertThat(b.getArbeitsgangStundensatz()).isSameAs(satz2026);
        verify(stundensatzRepository, never()).findTopByArbeitsgangIdAndJahrGreaterThanEqualOrderByJahrAsc(anyLong(), anyInt());
        verify(stundensatzRepository, never()).findTopByArbeitsgangIdOrderByJahrDesc(anyLong());
    }

    @Test
    void ohneSatzDesJahresGiltDerNaechsteSpaetere() {
        Map<String, Object> data = arbeitMitArbeitsgang();
        ArbeitsgangStundensatz satz2027 = satz(2027);
        given(stundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(11L, 2026)).willReturn(Optional.empty());
        given(stundensatzRepository.findTopByArbeitsgangIdAndJahrGreaterThanEqualOrderByJahrAsc(11L, 2026))
                .willReturn(Optional.of(satz2027));

        Zeitbuchung b = bearbeitung.nachtragen(data, bearbeiter, OHNE_TAGESGRENZE);

        assertThat(b.getArbeitsgangStundensatz()).isSameAs(satz2027);
        verify(stundensatzRepository, never()).findTopByArbeitsgangIdOrderByJahrDesc(anyLong());
    }

    @Test
    void sonstGiltDerNeuesteSatzUeberhaupt() {
        Map<String, Object> data = arbeitMitArbeitsgang();
        ArbeitsgangStundensatz satz2020 = satz(2020);
        given(stundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(11L, 2026)).willReturn(Optional.empty());
        given(stundensatzRepository.findTopByArbeitsgangIdAndJahrGreaterThanEqualOrderByJahrAsc(11L, 2026))
                .willReturn(Optional.empty());
        given(stundensatzRepository.findTopByArbeitsgangIdOrderByJahrDesc(11L)).willReturn(Optional.of(satz2020));

        Zeitbuchung b = bearbeitung.nachtragen(data, bearbeiter, OHNE_TAGESGRENZE);

        assertThat(b.getArbeitsgangStundensatz()).isSameAs(satz2020);
        verify(arbeitsgangRepository).findById(11L);
    }

    // ==================== Stundenrechnung, Ende vor Beginn ====================

    @Test
    void stundenWerdenAufZweiStellenKaufmaennischGerundet() {
        given(mitarbeiterRepository.findById(3L)).willReturn(Optional.of(max));
        speichernGibtZurueck();

        // 10 Minuten = 0,1666… h → 0,17 (HALF_UP, nicht abgeschnitten)
        Zeitbuchung b = bearbeitung.nachtragen(pause("2026-09-01T12:00:00", "2026-09-01T12:10:00"), bearbeiter, OHNE_TAGESGRENZE);

        assertThat(b.getAnzahlInStunden()).isEqualByComparingTo(new BigDecimal("0.17"));
        assertThat(b.getAnzahlInStunden().scale()).isEqualTo(2);
    }

    @Test
    void aendernRechnetStundenNeu() {
        Zeitbuchung buchung = vorhandeneBuchung(100L);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(buchung));
        speichernGibtZurueck();

        bearbeitung.aendern(100L, Map.of("endeZeit", "2026-09-01T07:50:00"), "Korrektur", bearbeiter, OHNE_TAGESGRENZE);

        assertThat(buchung.getAnzahlInStunden()).isEqualByComparingTo(new BigDecimal("0.83"));
    }

    @Test
    void endeVorBeginnGibt400UndSpeichertNichts() {
        given(mitarbeiterRepository.findById(3L)).willReturn(Optional.of(max));

        assertThatThrownBy(() -> bearbeitung.nachtragen(
                pause("2026-09-01T22:00:00", "2026-09-01T06:00:00"), bearbeiter, OHNE_TAGESGRENZE))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo(ZeitbuchungBearbeitung.ENDE_VOR_BEGINN);
                });
        verify(zeitbuchungRepository, never()).save(any());
    }

    @Test
    void arbeitOhneProjektWirdAbgelehnt() {
        Map<String, Object> data = new HashMap<>();
        data.put("typ", "ARBEIT");

        assertThatThrownBy(() -> bearbeitung.nachtragen(data, bearbeiter, OHNE_TAGESGRENZE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("projektId ist erforderlich für Arbeitsbuchungen");
    }

    // ==================== Mini-Überlappungen, Sekunden ====================

    private Zeitbuchung nachbar(LocalDateTime start, LocalDateTime ende) {
        Zeitbuchung b = vorhandeneBuchung(99L);
        b.setStartZeit(start);
        b.setEndeZeit(ende);
        return b;
    }

    @Test
    void ohneZeitfelderImRequestBleibenDieGespeichertenSekunden() {
        Zeitbuchung buchung = vorhandeneBuchung(100L);
        buchung.setStartZeit(LocalDateTime.of(2026, 9, 1, 7, 0, 12));
        buchung.setEndeZeit(LocalDateTime.of(2026, 9, 1, 15, 0, 55));
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(buchung));
        speichernGibtZurueck();

        bearbeitung.aendern(100L, Map.of("notiz", "neu"), "Korrektur", bearbeiter, OHNE_TAGESGRENZE);

        assertThat(buchung.getStartZeit()).isEqualTo(LocalDateTime.of(2026, 9, 1, 7, 0, 12));
        assertThat(buchung.getEndeZeit()).isEqualTo(LocalDateTime.of(2026, 9, 1, 15, 0, 55));
        verify(zeitbuchungRepository, never()).findUeberlappende(any(), any(), any());
    }

    @Test
    void endeNullLeertDasEndeUndLaesstDenBeginnMitSekunden() {
        Zeitbuchung buchung = vorhandeneBuchung(100L);
        buchung.setStartZeit(LocalDateTime.of(2026, 9, 1, 7, 0, 12));
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(buchung));
        speichernGibtZurueck();
        Map<String, Object> data = new HashMap<>();
        data.put("endeZeit", null);

        bearbeitung.aendern(100L, data, "Korrektur", bearbeiter, OHNE_TAGESGRENZE);

        assertThat(buchung.getEndeZeit()).isNull();
        assertThat(buchung.getStartZeit()).isEqualTo(LocalDateTime.of(2026, 9, 1, 7, 0, 12));
    }

    @Test
    void aendernPasstNurDasGeschickteFeldAnUndProtokolliertDieEchtenWerte() {
        LocalDateTime beginn = LocalDateTime.of(2026, 9, 1, 7, 0);
        LocalDateTime naechsterBeginn = LocalDateTime.of(2026, 9, 1, 11, 59, 20);
        Zeitbuchung buchung = vorhandeneBuchung(100L);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(buchung));
        given(zeitbuchungRepository.findUeberlappende(eq(3L), any(), any())).willReturn(List.of(
                // liegt auch 30 Sekunden über dem Beginn, der aber nicht im Request steht
                nachbar(beginn.minusHours(1), beginn.plusSeconds(30)),
                nachbar(naechsterBeginn, null)));
        speichernGibtZurueck();
        org.mockito.Mockito.doAnswer(inv -> {
            Zeitbuchung protokolliert = inv.getArgument(0);
            assertThat(protokolliert.getEndeZeit()).isEqualTo(naechsterBeginn);
            assertThat(protokolliert.getAnzahlInStunden()).isEqualByComparingTo(new BigDecimal("4.98"));
            return null;
        }).when(auditService).protokolliereAenderung(any(), any(), any(), any());

        bearbeitung.aendern(100L, Map.of("endeZeit", "2026-09-01T12:00:00"), "Korrektur", bearbeiter, OHNE_TAGESGRENZE);

        assertThat(buchung.getStartZeit()).isEqualTo(beginn);
        assertThat(buchung.getEndeZeit()).isEqualTo(naechsterBeginn);
        verify(auditService).protokolliereAenderung(any(), any(), any(), any());
    }

    // ==================== Kein Projekt (-1) ====================

    @Test
    void pauseMitProjektMinusEinsLaesstSichAendern() {
        Zeitbuchung pause = vorhandeneBuchung(100L);
        pause.setTyp(BuchungsTyp.PAUSE);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(pause));
        speichernGibtZurueck();

        bearbeitung.aendern(100L, Map.of("projektId", -1, "endeZeit", "2026-09-01T07:30:00"), "Korrektur", bearbeiter, OHNE_TAGESGRENZE);

        assertThat(pause.getProjekt()).isNull();
        assertThat(pause.getEndeZeit()).isEqualTo(LocalDateTime.of(2026, 9, 1, 7, 30));
        verifyNoInteractions(projektRepository);
    }

    /** Eine Arbeitszeit darf ihr Projekt nicht still verlieren. */
    @Test
    void arbeitBehaeltIhrProjektBeiProjektMinusEins() {
        Projekt projekt = new Projekt();
        projekt.setId(5L);
        Zeitbuchung arbeit = vorhandeneBuchung(100L);
        arbeit.setProjekt(projekt);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(arbeit));

        assertThatThrownBy(() -> bearbeitung.aendern(100L, Map.of("projektId", -1), "Korrektur", bearbeiter, OHNE_TAGESGRENZE))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(arbeit.getProjekt()).isSameAs(projekt);
        verify(zeitbuchungRepository, never()).save(any());
    }

    // ==================== Produktkategorie ====================

    @Test
    void aendernMitUnbekannterKategorieSetztSieZurueck() {
        Produktkategorie gelaender = new Produktkategorie();
        gelaender.setId(9L);
        ProjektProduktkategorie ppk = new ProjektProduktkategorie();
        ppk.setProduktkategorie(gelaender);
        Projekt projekt = new Projekt();
        projekt.setProjektProduktkategorien(new java.util.ArrayList<>(List.of(ppk)));
        Zeitbuchung buchung = vorhandeneBuchung(100L);
        buchung.setProjekt(projekt);
        buchung.setProjektProduktkategorie(ppk);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(buchung));
        speichernGibtZurueck();

        bearbeitung.aendern(100L, Map.of("produktkategorieId", 999), "Korrektur", bearbeiter, OHNE_TAGESGRENZE);
        assertThat(buchung.getProjektProduktkategorie()).isNull();

        bearbeitung.aendern(100L, Map.of("produktkategorieId", 9), "Korrektur", bearbeiter, OHNE_TAGESGRENZE);
        assertThat(buchung.getProjektProduktkategorie()).isSameAs(ppk);
    }

    // ==================== GoBD-Protokoll ====================

    @Test
    void aendernErhoehtErstDieVersionDannProtokollDannSpeichern() {
        Zeitbuchung buchung = vorhandeneBuchung(100L);
        buchung.setAutomatischBeendet(true);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(buchung));
        speichernGibtZurueck();
        AtomicInteger versionBeimProtokoll = new AtomicInteger();
        org.mockito.Mockito.doAnswer(inv -> {
            versionBeimProtokoll.set(((Zeitbuchung) inv.getArgument(0)).getVersion());
            return null;
        }).when(auditService).protokolliereAenderung(any(), any(), any(), any());

        bearbeitung.aendern(100L, Map.of("notiz", "<script>alert(1)</script>"), "Tippfehler", bearbeiter, OHNE_TAGESGRENZE);

        assertThat(versionBeimProtokoll.get()).isEqualTo(2);
        assertThat(buchung.getZuletztGeaendertVon()).isSameAs(bearbeiter);
        assertThat(buchung.isAutomatischBeendet()).isFalse();
        InOrder reihenfolge = inOrder(auditService, zeitbuchungRepository, monatsSaldoService);
        reihenfolge.verify(auditService).protokolliereAenderung(buchung, bearbeiter, ErfassungsQuelle.DESKTOP, "Tippfehler");
        reihenfolge.verify(zeitbuchungRepository).save(buchung);
        reihenfolge.verify(monatsSaldoService).invalidiereFuerDateTime(3L, buchung.getStartZeit());
    }

    @Test
    void stornierenProtokolliertMitNeuerVersionUndLoescht() {
        Zeitbuchung buchung = vorhandeneBuchung(501L);
        given(zeitbuchungRepository.findById(501L)).willReturn(Optional.of(buchung));

        bearbeitung.stornieren(501L, "'; DROP TABLE zeitbuchung; --", bearbeiter, OHNE_TAGESGRENZE);

        assertThat(buchung.getVersion()).isEqualTo(2);
        InOrder reihenfolge = inOrder(zeitbuchungRepository, auditService, monatsSaldoService);
        reihenfolge.verify(zeitbuchungRepository).save(buchung);
        reihenfolge.verify(auditService).protokolliereStorno(buchung, bearbeiter, ErfassungsQuelle.DESKTOP,
                "'; DROP TABLE zeitbuchung; --");
        reihenfolge.verify(zeitbuchungRepository).deleteById(501L);
        reihenfolge.verify(monatsSaldoService).invalidiereFuerDateTime(3L, buchung.getStartZeit());
    }

    @Test
    void stornierenOhneGrundNimmtStandardtext() {
        Zeitbuchung buchung = vorhandeneBuchung(501L);
        given(zeitbuchungRepository.findById(501L)).willReturn(Optional.of(buchung));

        bearbeitung.stornieren(501L, "  ", bearbeiter, OHNE_TAGESGRENZE);

        verify(auditService).protokolliereStorno(buchung, bearbeiter, ErfassungsQuelle.DESKTOP, "Manuelle Löschung im Büro");
    }

    @Test
    void stornierenUnbekannterBuchungLoeschtOhneProtokoll() {
        given(zeitbuchungRepository.findById(404L)).willReturn(Optional.empty());

        bearbeitung.stornieren(404L, null, bearbeiter, OHNE_TAGESGRENZE);

        verify(zeitbuchungRepository).deleteById(404L);
        verifyNoInteractions(auditService);
        verify(monatsSaldoService, never()).invalidiereFuerDateTime(anyLong(), any());
    }

    @Test
    void nachtragenSetztErfassungsfelderUndProtokolliertVersionEins() {
        given(mitarbeiterRepository.findById(3L)).willReturn(Optional.of(max));
        speichernGibtZurueck();

        Zeitbuchung b = bearbeitung.nachtragen(pause("2026-09-01T12:00:00", "2026-09-01T12:30:00"), bearbeiter, OHNE_TAGESGRENZE);

        assertThat(b.getErfasstVon()).isSameAs(bearbeiter);
        assertThat(b.getErfasstVia()).isEqualTo(ErfassungsQuelle.DESKTOP);
        assertThat(b.getVersion()).isEqualTo(1);
        verify(auditService).protokolliereErstellung(b, bearbeiter, ErfassungsQuelle.DESKTOP);
        verify(monatsSaldoService).invalidiereFuerDateTime(eq(3L), eq(LocalDateTime.of(2026, 9, 1, 12, 0)));
    }
}
