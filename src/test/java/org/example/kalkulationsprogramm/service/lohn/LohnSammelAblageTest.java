package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LohnabrechnungFassungRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungKeinLohnRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

/**
 * Sammel-PDF ablegen: jede Zuordnung bekommt ihre eigene zugeschnittene PDF, alles oder nichts. „Heute“
 * ist der 20.11.2026. Dummy-Daten: Max Mustermann, Erika Musterfrau.
 */
class LohnSammelAblageTest {

    @TempDir Path ordner;

    private MitarbeiterRepository mitarbeiterRepository;
    private LohnabrechnungRepository lohnabrechnungRepository;
    private LohnabrechnungKeinLohnRepository keinLohnRepository;
    private LohnSammelAblage ablage;
    private final List<Lohnabrechnung> gespeichert = new ArrayList<>();

    private static Mitarbeiter person(long id, String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname(nachname);
        return m;
    }

    @BeforeEach
    void setUp() {
        mitarbeiterRepository = mock(MitarbeiterRepository.class);
        lohnabrechnungRepository = mock(LohnabrechnungRepository.class);
        keinLohnRepository = mock(LohnabrechnungKeinLohnRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-20T08:00:00Z"), ZoneId.of("Europe/Berlin"));
        LohnabrechnungDateiablage dateiablage = new LohnabrechnungDateiablage(ordner.toString(), ordner.toString());
        LohnabrechnungAnzeige anzeige = new LohnabrechnungAnzeige(mock(LohnabrechnungFassungRepository.class));
        LohnabrechnungNachtrag nachtrag = new LohnabrechnungNachtrag(mitarbeiterRepository, lohnabrechnungRepository,
                keinLohnRepository, dateiablage, anzeige, clock);
        ablage = new LohnSammelAblage(mitarbeiterRepository, lohnabrechnungRepository, nachtrag, dateiablage, anzeige,
                JsonMapper.builderWithJackson2Defaults().build(), clock);

        when(mitarbeiterRepository.findAllById(any())).thenAnswer(a -> {
            Mitarbeiter system = person(9L, "Max", "Mustermann");
            system.setArt(MitarbeiterArt.SYSTEM);
            Mitarbeiter ausgeschieden = person(10L, "Erika", "Musterfrau");
            ausgeschieden.setAktiv(false);
            List<Mitarbeiter> alle = List.of(person(7L, "Max", "Mustermann"), person(8L, "Erika", "Musterfrau"),
                    system, ausgeschieden);
            Collection<Long> ids = a.getArgument(0);
            return alle.stream().filter(m -> ids.contains(m.getId())).toList();
        });
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(any(), any(), any()))
                .thenReturn(List.of());
        when(lohnabrechnungRepository.mitarbeiterIdsMitBrutto(any(), any(), anyCollection())).thenReturn(List.of());
        AtomicLong naechsteId = new AtomicLong(100);
        when(lohnabrechnungRepository.save(any(Lohnabrechnung.class))).thenAnswer(a -> {
            Lohnabrechnung l = a.getArgument(0);
            l.setId(naechsteId.getAndIncrement());
            gespeichert.add(l);
            return l;
        });
    }

    private static MockMultipartFile sammelPdf(int seiten) {
        return new MockMultipartFile("datei", "Sammel November.pdf", "application/pdf", TestPdfs.mitSeiten(seiten));
    }

    private static final String ZWEI = """
            [{"mitarbeiterId": 7, "seiten": "1", "bruttolohn": 2879.80},
             {"mitarbeiterId": 8, "seiten": "2-3", "bruttolohn": "603"}]""";

    private long dateienImOrdner() throws Exception {
        try (var dateien = Files.list(ordner)) {
            return dateien.count();
        }
    }

    @Test
    void jedeZuordnungBekommtIhreEigenenSeiten() throws Exception {
        List<LohnabrechnungDto> dtos = ablage.ablegen(sammelPdf(4), 2026, 11, ZWEI);

        assertThat(dtos).extracting(LohnabrechnungDto::getMitarbeiterId).containsExactly(7L, 8L);
        assertThat(dtos).extracting(LohnabrechnungDto::getStatus).containsOnly("VON_HAND");
        assertThat(dtos.get(0).getBruttolohn()).isEqualByComparingTo("2879.80");
        assertThat(dtos.get(1).getBruttolohn()).isEqualByComparingTo("603.00");
        assertThat(gespeichert).allSatisfy(l -> {
            assertThat(l.getStatus()).isEqualTo(LohnabrechnungStatus.VON_HAND);
            assertThat(l.getJahr()).isEqualTo(2026);
            assertThat(l.getMonat()).isEqualTo(11);
            assertThat(l.getOriginalDateiname()).isEqualTo("Sammel November.pdf");
        });
        assertThat(TestPdfs.seitenNummern(Files.readAllBytes(ordner.resolve(gespeichert.get(0).getGespeicherterDateiname()))))
                .containsExactly(1);
        assertThat(TestPdfs.seitenNummern(Files.readAllBytes(ordner.resolve(gespeichert.get(1).getGespeicherterDateiname()))))
                .containsExactly(2, 3);
        verify(keinLohnRepository).deleteByMitarbeiterIdAndJahrAndMonat(7L, 2026, 11);
        verify(keinLohnRepository).deleteByMitarbeiterIdAndJahrAndMonat(8L, 2026, 11);
    }

    @Test
    void vorhandeneAbrechnungenMitBruttoGeben409MitAllenNamenUndNichtsWirdAbgelegt() throws Exception {
        when(lohnabrechnungRepository.mitarbeiterIdsMitBrutto(eq(2026), eq(11), anyCollection()))
                .thenReturn(List.of(8L, 7L));

        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11, ZWEI))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason()).isEqualTo(
                            "Für Max Mustermann und Erika Musterfrau gibt es im November 2026 schon eine Lohnabrechnung.");
                });
        verify(lohnabrechnungRepository, never()).save(any());
        assertThat(dateienImOrdner()).isZero();
    }

    @Test
    void scheitertEineWirdNichtsGespeichertUndAlleNeuenDateienVerschwinden() throws Exception {
        when(lohnabrechnungRepository.save(any(Lohnabrechnung.class)))
                .thenAnswer(a -> a.getArgument(0))
                .thenThrow(new IllegalStateException("DB weg"));

        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11, ZWEI)).isInstanceOf(IllegalStateException.class);

        assertThat(dateienImOrdner()).isZero();
    }

    @Test
    void beiRollbackVerschwindenAlleNeuenDateien() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            ablage.ablegen(sammelPdf(4), 2026, 11, ZWEI);
            assertThat(dateienImOrdner()).isEqualTo(2);
            for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
                s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
            assertThat(dateienImOrdner()).isZero();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void leereSeitenDoppelteMitarbeiterUndUeberschneidungGeben400() throws Exception {
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 7, \"seiten\": \" \", \"bruttolohn\": 100}]"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte für Max Mustermann die Seiten angeben.");
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 7, \"seiten\": \"1\", \"bruttolohn\": 100},"
                        + " {\"mitarbeiterId\": 7, \"seiten\": \"2\", \"bruttolohn\": 100}]"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Max Mustermann ist zweimal in der Liste.");
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 7, \"seiten\": \"1-3\", \"bruttolohn\": 100},"
                        + " {\"mitarbeiterId\": 8, \"seiten\": \"3-4\", \"bruttolohn\": 100}]"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Seite 3 ist zwei Mitarbeitern zugeordnet.");
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 7, \"seiten\": \"5\", \"bruttolohn\": 100}]"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Seite 5 gibt es in der PDF nicht. Sie hat 4 Seiten.");
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 7, \"seiten\": \"1\", \"bruttolohn\": 0}]"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte einen Bruttolohn größer als 0 eintragen.");
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 7, \"seiten\": \"1\", \"bruttolohn\": \"viel\"}]"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte einen Bruttolohn größer als 0 eintragen.");
        verify(lohnabrechnungRepository, never()).save(any());
        assertThat(dateienImOrdner()).isZero();
    }

    @Test
    void monatJahrDateiUndZukunft400() {
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, null, ZWEI))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte einen Monat von 1 bis 12 wählen.");
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), null, 11, ZWEI))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte ein gültiges Jahr wählen.");
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 12, ZWEI))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Der Monat liegt in der Zukunft.");
        assertThatThrownBy(() -> ablage.ablegen(null, 2026, 11, ZWEI))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte eine PDF-Datei auswählen.");
        assertThatThrownBy(() -> ablage.ablegen(new MockMultipartFile("datei", "x.pdf", "application/pdf",
                TestPdfs.mitPasswort()), 2026, 11, ZWEI))
                .hasMessage("Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.");
        verify(lohnabrechnungRepository, never()).save(any());
    }

    @Test
    void unbekannterMitarbeiter404() {
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 99, \"seiten\": \"1\", \"bruttolohn\": 100}]"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Mitarbeiter nicht gefunden.");
                });
    }

    @Test
    void systemMitarbeiter404AusgeschiedenerMenschErlaubt() {
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 7, \"seiten\": \"1\", \"bruttolohn\": 100},"
                        + " {\"mitarbeiterId\": 9, \"seiten\": \"2\", \"bruttolohn\": 100}]"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Mitarbeiter nicht gefunden.");
                });
        verify(lohnabrechnungRepository, never()).save(any());

        assertThat(ablage.ablegen(sammelPdf(4), 2026, 11,
                "[{\"mitarbeiterId\": 10, \"seiten\": \"1\", \"bruttolohn\": 100}]")).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "[]"})
    void ohneZuordnung400(String zuordnungen) {
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(2), 2026, 11, zuordnungen))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte mindestens einen Mitarbeiter zuordnen.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"kein json", "{\"mitarbeiterId\": 7}", "[1, 2]", "[{\"mitarbeiterId\": 7",
            "'; DROP TABLE lohnabrechnung; --", "<script>alert(1)</script>"})
    void kaputteZuordnung400(String zuordnungen) {
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(2), 2026, 11, zuordnungen))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die Zuordnung konnte nicht gelesen werden. Bitte die Seite neu laden.");
        verify(lohnabrechnungRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"[{\"seiten\": \"1\", \"bruttolohn\": 100}]", "[{\"mitarbeiterId\": -1}]",
            "[{\"mitarbeiterId\": \"sieben\"}]", "[{\"mitarbeiterId\": 0}]"})
    void ohneGueltigenMitarbeiter400(String zuordnungen) {
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(2), 2026, 11, zuordnungen))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte einen Mitarbeiter wählen.");
    }

    @Test
    void hoechstens200Zuordnungen() {
        StringBuilder json = new StringBuilder("[");
        for (int i = 1; i <= 201; i++) {
            json.append(i == 1 ? "" : ",").append("{\"mitarbeiterId\": ").append(i).append(", \"seiten\": \"1\"}");
        }
        assertThatThrownBy(() -> ablage.ablegen(sammelPdf(2), 2026, 11, json.append("]").toString()))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Höchstens 200 Mitarbeiter auf einmal zuordnen.");
        verify(mitarbeiterRepository, never()).findAllById(any());
    }

    @Test
    void vorhandeneAbrechnungOhneBruttoWirdErgaenzt() {
        Lohnabrechnung alt = new Lohnabrechnung();
        alt.setId(55L);
        alt.setMitarbeiter(person(7L, "Max", "Mustermann"));
        alt.setJahr(2026);
        alt.setMonat(11);
        alt.setStatus(LohnabrechnungStatus.IMPORTIERT);
        alt.setGespeicherterDateiname("vom-steuerberater.pdf");
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(7L, 2026, 11))
                .thenReturn(List.of(alt));

        ablage.ablegen(sammelPdf(4), 2026, 11, "[{\"mitarbeiterId\": 7, \"seiten\": \"1\", \"bruttolohn\": 100}]");

        verify(lohnabrechnungRepository, times(1)).save(alt);
        assertThat(alt.getBruttolohn()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(alt.getStatus()).isEqualTo(LohnabrechnungStatus.IMPORTIERT);
        assertThat(alt.getGespeicherterDateiname()).isEqualTo("vom-steuerberater.pdf");
    }
}
