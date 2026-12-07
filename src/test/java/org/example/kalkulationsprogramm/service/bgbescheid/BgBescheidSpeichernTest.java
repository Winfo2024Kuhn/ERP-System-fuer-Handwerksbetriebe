package org.example.kalkulationsprogramm.service.bgbescheid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BgBeitragsbescheid;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidFassungRepository;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.example.kalkulationsprogramm.service.lohn.TestPdfs;
import org.example.kalkulationsprogramm.service.pdf.HochgeladenePdf;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Eintragen und Korrigieren eines Bescheids: Prüfung, Fassung vorher, PDF-Ablage. */
class BgBescheidSpeichernTest {

    private static final Clock UHR = Clock.fixed(Instant.parse("2026-04-12T07:30:00Z"), ZoneId.of("Europe/Berlin"));
    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 4, 12, 9, 30);

    @TempDir Path ordner;

    private BgBeitragsbescheidRepository repository;
    private BgBescheidFassungen fassungen;
    private BgBescheidDateiablage ablage;
    private BgBescheidSpeichern speichern;

    @BeforeEach
    void setUp() {
        repository = mock(BgBeitragsbescheidRepository.class);
        fassungen = mock(BgBescheidFassungen.class);
        BgBeitragsbescheidFassungRepository fassungRepository = mock(BgBeitragsbescheidFassungRepository.class);
        when(fassungRepository.anzahlJeBescheid(anyList())).thenReturn(List.of());
        ablage = new BgBescheidDateiablage(ordner.toString());
        speichern = new BgBescheidSpeichern(repository, fassungen, ablage,
                new BgBescheidAnzeige(repository, fassungRepository, ablage), UHR);
        when(repository.saveAndFlush(any(BgBeitragsbescheid.class))).thenAnswer(inv -> {
            BgBeitragsbescheid b = inv.getArgument(0);
            if (b.getId() == null) {
                b.setId(7L);
            }
            return b;
        });
    }

    private static MockMultipartFile pdf(String name) {
        return new MockMultipartFile("datei", name, "application/pdf", TestPdfs.mitSeiten(1));
    }

    private static BgBeitragsbescheid vorhanden(long id, int jahr, String beitrag) {
        BgBeitragsbescheid b = new BgBeitragsbescheid();
        b.setId(id);
        b.setJahr(jahr);
        b.setBeitrag(new BigDecimal(beitrag));
        b.setLohnsumme(new BigDecimal("176900.00"));
        b.setPdfDateiname("alt.pdf");
        b.setPdfOriginalname("alt.pdf");
        b.setEingetragenAm(JETZT.minusMonths(2));
        b.setGeaendertAm(JETZT.minusMonths(2));
        return b;
    }

    // ==================== Eintragen ====================

    @Test
    void neuerBescheidWirdMitPdfGespeichert() {
        when(repository.findByJahr(2025)).thenReturn(Optional.empty());

        BgBescheidDto dto = speichern.eintragen("2025", "3786.00", "176900.00", pdf("../BGHM-Bescheid-2025.pdf"), "Max Mustermann");

        assertThat(dto.id()).isEqualTo(7L);
        assertThat(dto.jahr()).isEqualTo(2025);
        assertThat(dto.beitrag()).isEqualByComparingTo("3786.00");
        assertThat(dto.lohnsumme()).isEqualByComparingTo("176900.00");
        assertThat(dto.satzProzent()).isEqualByComparingTo("2.1402");
        assertThat(dto.pdfName()).isEqualTo("BGHM-Bescheid-2025.pdf");
        assertThat(dto.eingetragenAm()).isEqualTo(JETZT);
        assertThat(dto.geaendertAm()).isEqualTo(JETZT);
        assertThat(dto.anzahlFassungen()).isZero();
        ArgumentCaptor<BgBeitragsbescheid> gespeichert = ArgumentCaptor.forClass(BgBeitragsbescheid.class);
        verify(repository).saveAndFlush(gespeichert.capture());
        assertThat(ablage.finde(gespeichert.getValue().getPdfDateiname())).isPresent();
        verify(fassungen, never()).sichere(any(), any());
    }

    @Test
    void werEingetragenHatStehtAmBescheid() {
        when(repository.findByJahr(2025)).thenReturn(Optional.empty());

        BgBescheidDto dto = speichern.eintragen("2025", "3786.00", "176900.00", pdf("a.pdf"), "Max\tMustermann");

        assertThat(dto.geaendertVon()).isEqualTo("Max Mustermann");
    }

    @Test
    void gleichzeitigEingetragenesJahrGibtDieVertragsmeldung() {
        when(repository.findByJahr(2025)).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(BgBeitragsbescheid.class)))
                .thenThrow(new DataIntegrityViolationException("uk_bg_beitragsbescheid_jahr"));

        assertThatThrownBy(() -> speichern.eintragen("2025", "3786.00", "176900.00", pdf("a.pdf"), "Max Mustermann"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Für 2025 ist schon ein Bescheid eingetragen. Bitte dort korrigieren.");
    }

    @Test
    void ohnePdfKeinEintrag() {
        assertThatThrownBy(() -> speichern.eintragen("2025", "3786.00", "176900.00", null, "Max Mustermann"))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte den Bescheid als PDF anhängen.");
        assertThatThrownBy(() -> speichern.eintragen("2025", "3786.00", "176900.00",
                new MockMultipartFile("datei", "a.pdf", "application/pdf", new byte[0]), "Max Mustermann"))
                .hasMessage("Bitte den Bescheid als PDF anhängen.");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void keinePdfWieBeiLohnabrechnungen() {
        MockMultipartFile html = new MockMultipartFile("datei", "a.pdf", "application/pdf",
                "<script>alert(1)</script>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThatThrownBy(() -> speichern.eintragen("2025", "3786.00", "176900.00", html, "Max Mustermann"))
                .hasMessage(HochgeladenePdf.KEINE_PDF);
        MockMultipartFile passwort = new MockMultipartFile("datei", "a.pdf", "application/pdf", TestPdfs.mitPasswort());
        assertThatThrownBy(() -> speichern.eintragen("2025", "3786.00", "176900.00", passwort, "Max Mustermann"))
                .hasMessage(HochgeladenePdf.PASSWORT);
    }

    @Test
    void werteWerdenVorDerPdfGeprueft() {
        assertThatThrownBy(() -> speichern.eintragen("2028", "3786.00", "176900.00", null, "Max Mustermann"))
                .hasMessage("Bitte ein Jahr zwischen 2000 und 2027 angeben.");
        assertThatThrownBy(() -> speichern.eintragen("2025", "0", "176900.00", pdf("a.pdf"), "Max Mustermann"))
                .hasMessage("Bitte den Beitrag laut Bescheid eintragen (größer als 0 €).");
        assertThatThrownBy(() -> speichern.eintragen("2025", "1", "", pdf("a.pdf"), "Max Mustermann"))
                .hasMessage("Bitte die Lohnsumme laut Bescheid eintragen (größer als 0 €).");
    }

    @Test
    void korrekturbescheidSichertDenAltenStandUndErsetzt() {
        BgBeitragsbescheid alt = vorhanden(3L, 2025, "3650.00");
        when(repository.findByJahr(2025)).thenReturn(Optional.of(alt));

        BgBescheidDto dto = speichern.eintragen("2025", "3786.00", "176900.00", pdf("neu.pdf"), "Max Mustermann");

        verify(fassungen).sichere(alt, "Max Mustermann");
        assertThat(dto.id()).isEqualTo(3L);
        assertThat(dto.beitrag()).isEqualByComparingTo("3786.00");
        assertThat(dto.pdfName()).isEqualTo("neu.pdf");
        assertThat(dto.eingetragenAm()).isEqualTo(JETZT.minusMonths(2));
        assertThat(dto.geaendertAm()).isEqualTo(JETZT);
        assertThat(alt.getPdfDateiname()).isNotEqualTo("alt.pdf");
    }

    // ==================== Ändern ====================

    @Test
    void aendernOhneNeuePdfBehaeltDiePdfUndSichertVorher() {
        BgBeitragsbescheid alt = vorhanden(3L, 2025, "3650.00");
        when(repository.findById(3L)).thenReturn(Optional.of(alt));

        BgBescheidDto dto = speichern.aendern(3L, "2025", "3786.00", "176900.00", null, "Max Mustermann");

        verify(fassungen).sichere(alt, "Max Mustermann");
        assertThat(dto.beitrag()).isEqualByComparingTo("3786.00");
        assertThat(dto.pdfName()).isEqualTo("alt.pdf");
        assertThat(alt.getPdfDateiname()).isEqualTo("alt.pdf");
    }

    @Test
    void aendernMitNeuerPdfErsetztSie() {
        BgBeitragsbescheid alt = vorhanden(3L, 2025, "3786.00");
        when(repository.findById(3L)).thenReturn(Optional.of(alt));

        BgBescheidDto dto = speichern.aendern(3L, "2025", "3786.00", "176900.00", pdf("korrigiert.pdf"),
                "Max Mustermann");

        verify(fassungen).sichere(alt, "Max Mustermann");
        assertThat(dto.pdfName()).isEqualTo("korrigiert.pdf");
    }

    @Test
    void ohneAenderungKeineFassung() {
        BgBeitragsbescheid alt = vorhanden(3L, 2025, "3786.00");
        when(repository.findById(3L)).thenReturn(Optional.of(alt));

        speichern.aendern(3L, "2025", "3786", "176900", null, "Max Mustermann");

        verify(fassungen, never()).sichere(any(), any());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void jahrAufBelegtesJahrGibt400() {
        BgBeitragsbescheid alt = vorhanden(3L, 2025, "3786.00");
        when(repository.findById(3L)).thenReturn(Optional.of(alt));
        when(repository.findByJahr(2024)).thenReturn(Optional.of(vorhanden(4L, 2024, "1000.00")));

        assertThatThrownBy(() -> speichern.aendern(3L, "2024", "3786.00", "176900.00", null, "Max Mustermann"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Für 2024 ist schon ein Bescheid eingetragen. Bitte dort korrigieren.");
        verify(fassungen, never()).sichere(any(), any());
    }

    @Test
    void jahrAufFreiesJahrWirdUebernommen() {
        BgBeitragsbescheid alt = vorhanden(3L, 2025, "3786.00");
        when(repository.findById(3L)).thenReturn(Optional.of(alt));
        when(repository.findByJahr(2024)).thenReturn(Optional.empty());

        assertThat(speichern.aendern(3L, "2024", "3786.00", "176900.00", null, "Max Mustermann").jahr()).isEqualTo(2024);
        verify(fassungen).sichere(alt, "Max Mustermann");
    }

    @Test
    void unbekannterBescheidGibt404() {
        when(repository.findById(any())).thenReturn(Optional.empty());

        for (Long id : new Long[] { null, 0L, -1L, Long.MAX_VALUE }) {
            assertThatThrownBy(() -> speichern.aendern(id, "2025", "1", "1", null, "Max Mustermann"))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        }
    }
}
