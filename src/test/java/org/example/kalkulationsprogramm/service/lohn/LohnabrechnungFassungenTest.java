package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungFassung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.dto.LohnabrechnungFassungDto;
import org.example.kalkulationsprogramm.repository.LohnabrechnungFassungRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.service.LohnabrechnungService.PdfDatei;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Frühere Fassungen einer Lohnabrechnung: sichern, auflisten, PDF holen. Dummy-Daten: Max Mustermann. */
class LohnabrechnungFassungenTest {

    @TempDir Path ordner;

    private LohnabrechnungFassungRepository fassungRepository;
    private LohnabrechnungRepository lohnabrechnungRepository;
    private LohnabrechnungDateiablage ablage;
    private LohnabrechnungFassungen fassungen;
    private Lohnabrechnung abrechnung;

    @BeforeEach
    void setUp() {
        fassungRepository = mock(LohnabrechnungFassungRepository.class);
        lohnabrechnungRepository = mock(LohnabrechnungRepository.class);
        ablage = new LohnabrechnungDateiablage(ordner.resolve("lohn").toString(), ordner.resolve("mail").toString());
        Clock clock = Clock.fixed(Instant.parse("2026-11-20T09:30:00Z"), ZoneId.of("Europe/Berlin"));
        fassungen = new LohnabrechnungFassungen(fassungRepository, lohnabrechnungRepository, ablage, clock);
        when(fassungRepository.save(any(LohnabrechnungFassung.class))).thenAnswer(a -> a.getArgument(0));

        Mitarbeiter max = new Mitarbeiter();
        max.setId(3L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        abrechnung = new Lohnabrechnung();
        abrechnung.setId(42L);
        abrechnung.setMitarbeiter(max);
        abrechnung.setJahr(2026);
        abrechnung.setMonat(10);
        abrechnung.setBruttolohn(new BigDecimal("1000.00"));
        abrechnung.setNettolohn(new BigDecimal("800.00"));
        abrechnung.setGespeicherterDateiname("alt.pdf");
        abrechnung.setOriginalDateiname("Sammel Oktober.pdf");
    }

    private LohnabrechnungFassung gesichert() {
        ArgumentCaptor<LohnabrechnungFassung> captor = ArgumentCaptor.forClass(LohnabrechnungFassung.class);
        verify(fassungRepository).save(captor.capture());
        return captor.getValue();
    }

    private static LohnabrechnungFassung fassung(long id, String datei) {
        LohnabrechnungFassung f = new LohnabrechnungFassung();
        f.setId(id);
        f.setGespeicherterDateiname(datei);
        f.setOriginalDateiname("Sammel Oktober.pdf");
        f.setBruttolohn(new BigDecimal("1000.00"));
        f.setNettolohn(new BigDecimal("800.00"));
        f.setErsetztAm(LocalDateTime.of(2026, 11, 20, 10, 30));
        f.setErsetztVon("Erika Musterfrau");
        return f;
    }

    // ==================== sichern ====================

    @Test
    void sichertDenBisherigenStandMitZeitUndBenutzer() {
        fassungen.sichere(abrechnung, "Erika Musterfrau");

        LohnabrechnungFassung f = gesichert();
        assertThat(f.getLohnabrechnung()).isSameAs(abrechnung);
        assertThat(f.getGespeicherterDateiname()).isEqualTo("alt.pdf");
        assertThat(f.getOriginalDateiname()).isEqualTo("Sammel Oktober.pdf");
        assertThat(f.getBruttolohn()).isEqualByComparingTo("1000.00");
        assertThat(f.getNettolohn()).isEqualByComparingTo("800.00");
        assertThat(f.getErsetztAm()).isEqualTo(LocalDateTime.of(2026, 11, 20, 10, 30));
        assertThat(f.getErsetztVon()).isEqualTo("Erika Musterfrau");
    }

    @Test
    void benutzernameLeerWirdNullUndZuLangWirdGekuerzt() {
        fassungen.sichere(abrechnung, "  ");
        assertThat(gesichert().getErsetztVon()).isNull();

        LohnabrechnungFassung lang = fassungen.sichere(abrechnung, "x".repeat(300));
        assertThat(lang.getErsetztVon()).hasSize(200);
    }

    // ==================== auflisten ====================

    @Test
    void listeNeuesteZuerstMitDownloadNurBeiPdf() {
        when(lohnabrechnungRepository.existsById(42L)).thenReturn(true);
        when(fassungRepository.findByLohnabrechnungIdOrderByErsetztAmDescIdDesc(42L))
                .thenReturn(List.of(fassung(7L, "alt.pdf"), fassung(5L, null)));

        List<LohnabrechnungFassungDto> liste = fassungen.liste(42L);

        assertThat(liste).hasSize(2);
        assertThat(liste.get(0)).isEqualTo(new LohnabrechnungFassungDto(7L, LocalDateTime.of(2026, 11, 20, 10, 30),
                "Erika Musterfrau", new BigDecimal("1000.00"), new BigDecimal("800.00"), "Sammel Oktober.pdf", true,
                "/api/lohnabrechnungen/fassungen/7/download"));
        assertThat(liste.get(1).hatPdf()).isFalse();
        assertThat(liste.get(1).downloadUrl()).isNull();
    }

    @Test
    void unbekannteAbrechnungGibt404() {
        assertThatThrownBy(() -> fassungen.liste(99L))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Lohnabrechnung nicht gefunden.");
                });
        assertThatThrownBy(() -> fassungen.liste(null)).isInstanceOf(ResponseStatusException.class);
    }

    // ==================== PDF einer Fassung ====================

    @Test
    void pdfDerFassungAusDemLohnOrdner() throws Exception {
        byte[] inhalt = TestPdfs.mitSeiten(1);
        String datei = ablage.speichere(inhalt);
        when(fassungRepository.findById(7L)).thenReturn(Optional.of(fassung(7L, datei)));

        Optional<PdfDatei> pdf = fassungen.pdf(7L);

        assertThat(pdf).isPresent();
        assertThat(Files.readAllBytes(pdf.get().pfad())).isEqualTo(inhalt);
        assertThat(pdf.get().anzeigeName()).isEqualTo("Sammel Oktober.pdf");
    }

    @Test
    void ohneFassungOhneDateiOderMitFremdemPfadKeinePdf() throws Exception {
        Files.createDirectories(ordner.resolve("lohn"));
        Files.writeString(ordner.resolve("fremd.pdf"), "x");
        when(fassungRepository.findById(5L)).thenReturn(Optional.of(fassung(5L, null)));
        when(fassungRepository.findById(6L)).thenReturn(Optional.of(fassung(6L, "weg.pdf")));
        when(fassungRepository.findById(8L)).thenReturn(Optional.of(fassung(8L, "../fremd.pdf")));

        assertThat(fassungen.pdf(5L)).isEmpty();
        assertThat(fassungen.pdf(6L)).isEmpty();
        assertThat(fassungen.pdf(8L)).isEmpty();
        assertThat(fassungen.pdf(99L)).isEmpty();
        assertThat(fassungen.pdf(null)).isEmpty();
    }

    @Test
    void ohneOriginalnamenHeisstDieDateiLohnabrechnung() throws Exception {
        LohnabrechnungFassung f = fassung(7L, ablage.speichere(TestPdfs.mitSeiten(1)));
        f.setOriginalDateiname(null);
        when(fassungRepository.findById(7L)).thenReturn(Optional.of(f));

        assertThat(fassungen.pdf(7L)).get().extracting(PdfDatei::anzeigeName).isEqualTo("lohnabrechnung.pdf");
    }

    // ==================== Anzeige mit Zahl der Fassungen ====================

    @Test
    void anzeigeZaehltFassungenFuerDieGanzeListeInEinerAbfrage() {
        Lohnabrechnung ohne = new Lohnabrechnung();
        ohne.setId(43L);
        ohne.setMitarbeiter(abrechnung.getMitarbeiter());
        when(fassungRepository.anzahlJeAbrechnung(List.of(42L, 43L)))
                .thenReturn(List.<Object[]>of(new Object[] {42L, 2L}));
        LohnabrechnungAnzeige anzeige = new LohnabrechnungAnzeige(fassungRepository);

        List<LohnabrechnungDto> dtos = anzeige.dtos(List.of(abrechnung, ohne));

        assertThat(dtos).extracting(LohnabrechnungDto::getAnzahlFassungen).containsExactly(2, 0);
        assertThat(anzeige.dtos(List.of())).isEmpty();
    }

    @Test
    void anzeigeEinerAbrechnung() {
        when(fassungRepository.countByLohnabrechnungId(42L)).thenReturn(3L);

        LohnabrechnungDto dto = new LohnabrechnungAnzeige(fassungRepository).dto(abrechnung);

        assertThat(dto.getAnzahlFassungen()).isEqualTo(3);
        assertThat(dto.getId()).isEqualTo(42L);
    }
}
