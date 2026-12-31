package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungFassung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LohnabrechnungFassungRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lohnabrechnung bearbeiten: nur Bruttolohn und PDF, der bisherige Stand wird als Fassung gesichert, keine
 * Datei wird gelöscht. Dummy-Daten: Max Mustermann, Erika Musterfrau.
 */
class LohnabrechnungBearbeitenTest {

    @TempDir Path ordner;

    private static final String ERIKA = "Erika Musterfrau";

    private LohnabrechnungRepository repository;
    private LohnabrechnungFassungRepository fassungRepository;
    private LohnabrechnungBearbeiten bearbeiten;
    private Lohnabrechnung abrechnung;
    private String altePdf;

    @BeforeEach
    void setUp() throws Exception {
        repository = mock(LohnabrechnungRepository.class);
        fassungRepository = mock(LohnabrechnungFassungRepository.class);
        LohnabrechnungDateiablage ablage = new LohnabrechnungDateiablage(ordner.toString(), ordner.toString());
        Clock clock = Clock.fixed(Instant.parse("2026-11-20T09:30:00Z"), ZoneId.of("Europe/Berlin"));
        bearbeiten = new LohnabrechnungBearbeiten(repository, ablage,
                new LohnabrechnungFassungen(fassungRepository, repository, ablage, clock),
                new LohnabrechnungAnzeige(fassungRepository));

        Mitarbeiter max = new Mitarbeiter();
        max.setId(3L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        SteuerberaterKontakt steuerberater = new SteuerberaterKontakt();
        steuerberater.setId(8L);
        altePdf = ablage.speichere(TestPdfs.mitSeiten(1));

        abrechnung = new Lohnabrechnung();
        abrechnung.setId(42L);
        abrechnung.setMitarbeiter(max);
        abrechnung.setSteuerberater(steuerberater);
        abrechnung.setJahr(2026);
        abrechnung.setMonat(10);
        abrechnung.setBruttolohn(new BigDecimal("1000.00"));
        abrechnung.setNettolohn(new BigDecimal("800.00"));
        abrechnung.setStatus(LohnabrechnungStatus.ANALYSIERT);
        abrechnung.setImportDatum(LocalDateTime.of(2026, 11, 2, 9, 0));
        abrechnung.setOriginalDateiname("Sammel Oktober.pdf");
        abrechnung.setGespeicherterDateiname(altePdf);

        when(repository.findById(42L)).thenReturn(Optional.of(abrechnung));
        when(repository.save(any(Lohnabrechnung.class))).thenAnswer(a -> a.getArgument(0));
        when(fassungRepository.save(any(LohnabrechnungFassung.class))).thenAnswer(a -> a.getArgument(0));
    }

    private LohnabrechnungFassung gesicherteFassung() {
        ArgumentCaptor<LohnabrechnungFassung> captor = ArgumentCaptor.forClass(LohnabrechnungFassung.class);
        verify(fassungRepository).save(captor.capture());
        return captor.getValue();
    }

    private static MockMultipartFile datei(String name, byte[] inhalt) {
        return new MockMultipartFile("datei", name, "application/pdf", inhalt);
    }

    private static void schliesseTransaktion(int status) {
        for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
            if (status == TransactionSynchronization.STATUS_COMMITTED) {
                s.afterCommit();
            }
            s.afterCompletion(status);
        }
    }

    @Test
    void nurBruttolohnAendernSichertFassungUndLeertDenNettolohn() {
        LohnabrechnungDto dto = bearbeiten.bearbeiten(42L, new BigDecimal("2879.80"), null, "3", ERIKA);

        verify(repository).save(abrechnung);
        assertThat(abrechnung.getBruttolohn()).isEqualByComparingTo("2879.80");
        assertThat(abrechnung.getNettolohn()).isNull();
        assertThat(abrechnung.getGespeicherterDateiname()).isEqualTo(altePdf);
        assertThat(abrechnung.getOriginalDateiname()).isEqualTo("Sammel Oktober.pdf");
        assertThat(abrechnung.getStatus()).isEqualTo(LohnabrechnungStatus.ANALYSIERT);
        assertThat(abrechnung.getSteuerberater().getId()).isEqualTo(8L);
        assertThat(abrechnung.getJahr()).isEqualTo(2026);
        assertThat(abrechnung.getMonat()).isEqualTo(10);
        assertThat(dto.getBruttolohn()).isEqualByComparingTo("2879.80");
        assertThat(dto.getStatus()).isEqualTo("ANALYSIERT");

        LohnabrechnungFassung fassung = gesicherteFassung();
        assertThat(fassung.getLohnabrechnung()).isSameAs(abrechnung);
        assertThat(fassung.getBruttolohn()).isEqualByComparingTo("1000.00");
        assertThat(fassung.getNettolohn()).isEqualByComparingTo("800.00");
        assertThat(fassung.getGespeicherterDateiname()).isEqualTo(altePdf);
        assertThat(fassung.getOriginalDateiname()).isEqualTo("Sammel Oktober.pdf");
        assertThat(fassung.getErsetztAm()).isEqualTo(LocalDateTime.of(2026, 11, 20, 10, 30));
        assertThat(fassung.getErsetztVon()).isEqualTo(ERIKA);
        assertThat(ordner.resolve(altePdf)).exists();
    }

    @Test
    void ohneAenderungKeineFassungUndNichtsGespeichert() {
        when(fassungRepository.countByLohnabrechnungId(42L)).thenReturn(1L);

        LohnabrechnungDto dto = bearbeiten.bearbeiten(42L, new BigDecimal("1000"), null, null, ERIKA);

        verify(fassungRepository, never()).save(any());
        verify(repository, never()).save(any());
        assertThat(abrechnung.getNettolohn()).isEqualByComparingTo("800.00");
        assertThat(dto.getBruttolohn()).isEqualByComparingTo("1000.00");
        assertThat(dto.getAnzahlFassungen()).isEqualTo(1);
    }

    @Test
    void antwortZaehltDieFassungen() {
        when(fassungRepository.countByLohnabrechnungId(42L)).thenReturn(2L);

        LohnabrechnungDto dto = bearbeiten.bearbeiten(42L, new BigDecimal("2879.80"), null, null, ERIKA);

        assertThat(dto.getAnzahlFassungen()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, Long.MAX_VALUE, 99L})
    void unbekannteAbrechnung404(long id) {
        assertThatThrownBy(() -> bearbeiten.bearbeiten(id, new BigDecimal("3000"), null, null, ERIKA))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Lohnabrechnung nicht gefunden.");
                });
        verify(repository, never()).save(any());
        verify(fassungRepository, never()).save(any());
    }

    @Test
    void ohneId404() {
        assertThatThrownBy(() -> bearbeiten.bearbeiten(null, new BigDecimal("3000"), null, null, ERIKA))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void ungueltigerBruttolohn400() {
        assertThatThrownBy(() -> bearbeiten.bearbeiten(42L, new BigDecimal("0"), null, null, ERIKA))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte einen Bruttolohn größer als 0 eintragen.");
        assertThatThrownBy(() -> bearbeiten.bearbeiten(42L, null, null, null, ERIKA))
                .isInstanceOf(UngueltigeEingabeException.class);
        verify(repository, never()).save(any());
        verify(fassungRepository, never()).save(any());
    }

    @Test
    void neuePdfErsetztDieAlteDieAlteBleibtAlsFassungUndWirdNieGeloescht() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            LohnabrechnungDto dto = bearbeiten.bearbeiten(42L, new BigDecimal("1000.00"),
                    datei("../Sammel November.pdf", TestPdfs.mitSeiten(12)), "3-4", ERIKA);

            String neu = abrechnung.getGespeicherterDateiname();
            assertThat(neu).isNotEqualTo(altePdf);
            assertThat(TestPdfs.seitenNummern(Files.readAllBytes(ordner.resolve(neu)))).containsExactly(3, 4);
            assertThat(abrechnung.getOriginalDateiname()).isEqualTo("Sammel November.pdf");
            assertThat(dto.isHatPdf()).isTrue();
            // gleicher Bruttolohn: Nettolohn bleibt
            assertThat(abrechnung.getNettolohn()).isEqualByComparingTo("800.00");
            assertThat(gesicherteFassung().getGespeicherterDateiname()).isEqualTo(altePdf);

            schliesseTransaktion(TransactionSynchronization.STATUS_COMMITTED);

            assertThat(ordner.resolve(altePdf)).exists();
            assertThat(ordner.resolve(neu)).exists();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void beiRollbackBleibtDieAlteUndDieNeueVerschwindet() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            bearbeiten.bearbeiten(42L, new BigDecimal("2879.80"), datei("neu.pdf", TestPdfs.mitSeiten(1)), null,
                    ERIKA);
            String neu = abrechnung.getGespeicherterDateiname();

            schliesseTransaktion(TransactionSynchronization.STATUS_ROLLED_BACK);

            assertThat(ordner.resolve(altePdf)).exists();
            assertThat(ordner.resolve(neu)).doesNotExist();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void mehrseitigePdfOhneSeitenGibt400UndNichtsAendertSich() throws Exception {
        assertThatThrownBy(() -> bearbeiten.bearbeiten(42L, new BigDecimal("2879.80"),
                datei("sammel.pdf", TestPdfs.mitSeiten(12)), " ", ERIKA))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die PDF hat 12 Seiten. Bitte die Seiten für Max Mustermann angeben.");
        verify(repository, never()).save(any());
        verify(fassungRepository, never()).save(any());
        assertThat(abrechnung.getBruttolohn()).isEqualByComparingTo("1000.00");
        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).hasSize(1);
        }
    }

    @Test
    void ohneAltePdfWirdDieNeueEinfachAbgelegt() {
        abrechnung.setGespeicherterDateiname(null);
        abrechnung.setOriginalDateiname(null);

        LohnabrechnungDto dto = bearbeiten.bearbeiten(42L, new BigDecimal("2879.80"),
                datei("lohn.pdf", TestPdfs.mitSeiten(1)), "", ERIKA);

        assertThat(dto.isHatPdf()).isTrue();
        assertThat(abrechnung.getOriginalDateiname()).isEqualTo("lohn.pdf");
        assertThat(gesicherteFassung().getGespeicherterDateiname()).isNull();
    }

    @Test
    void falscheSeitenGeben400UndNichtsAendertSich() throws Exception {
        assertThatThrownBy(() -> bearbeiten.bearbeiten(42L, new BigDecimal("2879.80"),
                datei("sammel.pdf", TestPdfs.mitSeiten(2)), "7", ERIKA))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Seite 7 gibt es in der PDF nicht. Sie hat 2 Seiten.");
        verify(repository, never()).save(any());
        assertThat(abrechnung.getGespeicherterDateiname()).isEqualTo(altePdf);
        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).hasSize(1);
        }
    }

    @Test
    void scheitertDasSpeichernWirdDieNeueSofortGeloeschtUndDieAlteBleibt() throws Exception {
        when(repository.save(any(Lohnabrechnung.class))).thenThrow(new IllegalStateException("DB weg"));

        assertThatThrownBy(() -> bearbeiten.bearbeiten(42L, new BigDecimal("2879.80"),
                datei("neu.pdf", TestPdfs.mitSeiten(1)), null, ERIKA))
                .isInstanceOf(IllegalStateException.class);

        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).containsExactly(ordner.resolve(altePdf));
        }
    }

    @Test
    void langerDateinameWirdFuerDieSpalteGekuerzt() {
        String lang = "z".repeat(300) + ".pdf";

        bearbeiten.bearbeiten(42L, new BigDecimal("2879.80"), datei(lang, TestPdfs.mitSeiten(1)), null, ERIKA);
        assertThat(abrechnung.getOriginalDateiname()).hasSize(255).endsWith(".pdf");
    }
}
