package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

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
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Lohn von Hand nachtragen. „Heute“ ist der 15.05.2026. Dummy-Daten: Max Mustermann. */
class LohnabrechnungNachtragTest {

    private static final byte[] PDF = TestPdfs.mitSeiten(1);

    @TempDir Path ordner;

    private MitarbeiterRepository mitarbeiterRepository;
    private LohnabrechnungRepository lohnabrechnungRepository;
    private LohnabrechnungKeinLohnRepository keinLohnRepository;
    private LohnabrechnungNachtrag nachtrag;
    private Mitarbeiter max;

    @BeforeEach
    void setUp() {
        mitarbeiterRepository = mock(MitarbeiterRepository.class);
        lohnabrechnungRepository = mock(LohnabrechnungRepository.class);
        keinLohnRepository = mock(LohnabrechnungKeinLohnRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-05-15T08:00:00Z"), ZoneId.of("Europe/Berlin"));
        nachtrag = new LohnabrechnungNachtrag(mitarbeiterRepository, lohnabrechnungRepository, keinLohnRepository,
                new LohnabrechnungDateiablage(ordner.toString(), ordner.toString()),
                new LohnabrechnungAnzeige(mock(LohnabrechnungFassungRepository.class)), clock);

        max = new Mitarbeiter();
        max.setId(3L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        when(mitarbeiterRepository.findById(3L)).thenReturn(Optional.of(max));
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(any(), any(), any()))
                .thenReturn(List.of());
        when(lohnabrechnungRepository.save(any(Lohnabrechnung.class))).thenAnswer(a -> {
            Lohnabrechnung l = a.getArgument(0);
            if (l.getId() == null) {
                l.setId(42L);
            }
            return l;
        });
    }

    private static MockMultipartFile datei(String name, byte[] inhalt) {
        return new MockMultipartFile("datei", name, "application/pdf", inhalt);
    }

    private Lohnabrechnung gespeichert() {
        ArgumentCaptor<Lohnabrechnung> captor = ArgumentCaptor.forClass(Lohnabrechnung.class);
        verify(lohnabrechnungRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void ohneDateiNeueAbrechnungVonHandOhnePdf() {
        LohnabrechnungDto dto = nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3100.50"), null, null);

        Lohnabrechnung l = gespeichert();
        assertThat(l.getStatus()).isEqualTo(LohnabrechnungStatus.VON_HAND);
        assertThat(l.getBruttolohn()).isEqualByComparingTo("3100.50");
        assertThat(l.getJahr()).isEqualTo(2026);
        assertThat(l.getMonat()).isEqualTo(3);
        assertThat(l.getMitarbeiter()).isSameAs(max);
        assertThat(l.getGespeicherterDateiname()).isNull();
        assertThat(l.getSteuerberater()).isNull();
        assertThat(l.getSourceEmail()).isNull();
        assertThat(l.getImportDatum()).isNotNull();
        assertThat(dto.getId()).isEqualTo(42L);
        assertThat(dto.isHatPdf()).isFalse();
        assertThat(dto.getDownloadUrl()).isNull();
        assertThat(dto.getStatus()).isEqualTo("VON_HAND");
        verify(keinLohnRepository).deleteByMitarbeiterIdAndJahrAndMonat(3L, 2026, 3);
    }

    @Test
    void mitPdfWirdDieDateiAbgelegtUndDerNameBereinigt() throws Exception {
        LohnabrechnungDto dto = nachtrag.nachtragen(3L, 2026, 4, new BigDecimal("3000"),
                datei("../../boese.pdf", PDF), null);

        Lohnabrechnung l = gespeichert();
        assertThat(l.getOriginalDateiname()).isEqualTo("boese.pdf");
        assertThat(l.getGespeicherterDateiname()).endsWith(".pdf");
        assertThat(Files.readAllBytes(ordner.resolve(l.getGespeicherterDateiname()))).isEqualTo(PDF);
        assertThat(dto.isHatPdf()).isTrue();
        assertThat(dto.getDownloadUrl()).isEqualTo("/api/lohnabrechnungen/42/download");
    }

    @Test
    void laufenderMonatDarfNachgetragenWerden() {
        nachtrag.nachtragen(3L, 2026, 5, new BigDecimal("3000"), null, null);

        assertThat(gespeichert().getMonat()).isEqualTo(5);
    }

    @Test
    void vorhandeneAbrechnungMitBruttoGibt409() {
        Lohnabrechnung vorhanden = new Lohnabrechnung();
        vorhanden.setBruttolohn(new BigDecimal("2900"));
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(3L, 2026, 3))
                .thenReturn(List.of(vorhanden));

        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason())
                            .isEqualTo("Für Max Mustermann gibt es im März 2026 schon eine Lohnabrechnung.");
                });
        verify(lohnabrechnungRepository, never()).save(any());
        verify(keinLohnRepository, never()).deleteByMitarbeiterIdAndJahrAndMonat(any(), any(), any());
    }

    @Test
    void vorhandeneAbrechnungOhneBruttoWirdErgaenztPdfBleibt() throws Exception {
        Lohnabrechnung vorhanden = new Lohnabrechnung();
        vorhanden.setId(7L);
        vorhanden.setMitarbeiter(max);
        vorhanden.setJahr(2026);
        vorhanden.setMonat(2);
        vorhanden.setGespeicherterDateiname("alt.pdf");
        vorhanden.setOriginalDateiname("Lohn_02_2026.pdf");
        vorhanden.setStatus(LohnabrechnungStatus.ANALYSIERT);
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(3L, 2026, 2))
                .thenReturn(List.of(vorhanden));

        LohnabrechnungDto dto = nachtrag.nachtragen(3L, 2026, 2, new BigDecimal("2800"), datei("neu.pdf", PDF), null);

        Lohnabrechnung l = gespeichert();
        assertThat(l).isSameAs(vorhanden);
        assertThat(l.getBruttolohn()).isEqualByComparingTo("2800");
        assertThat(l.getGespeicherterDateiname()).isEqualTo("alt.pdf");
        assertThat(l.getOriginalDateiname()).isEqualTo("Lohn_02_2026.pdf");
        assertThat(l.getStatus()).isEqualTo(LohnabrechnungStatus.ANALYSIERT);
        assertThat(dto.getId()).isEqualTo(7L);
        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).isEmpty();
        }
        verify(keinLohnRepository).deleteByMitarbeiterIdAndJahrAndMonat(3L, 2026, 2);
    }

    @Test
    void vorhandeneAbrechnungOhneBruttoUndOhnePdfBekommtDieDatei() {
        Lohnabrechnung vorhanden = new Lohnabrechnung();
        vorhanden.setId(8L);
        vorhanden.setMitarbeiter(max);
        vorhanden.setJahr(2026);
        vorhanden.setMonat(1);
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(3L, 2026, 1))
                .thenReturn(List.of(vorhanden));

        nachtrag.nachtragen(3L, 2026, 1, new BigDecimal("2800"), datei("januar.pdf", PDF), null);

        Lohnabrechnung l = gespeichert();
        assertThat(l.getGespeicherterDateiname()).endsWith(".pdf");
        assertThat(l.getOriginalDateiname()).isEqualTo("januar.pdf");
    }

    @Test
    void unbekannterMitarbeiterGibt404() {
        when(mitarbeiterRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> nachtrag.nachtragen(99L, 2026, 3, new BigDecimal("3000"), null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void systemMitarbeiterGibt404AusgeschiedenerMenschNicht() {
        Mitarbeiter system = new Mitarbeiter();
        system.setId(98L);
        system.setVorname("Max");
        system.setNachname("Mustermann");
        system.setArt(MitarbeiterArt.SYSTEM);
        when(mitarbeiterRepository.findById(98L)).thenReturn(Optional.of(system));
        max.setAktiv(false);

        assertThatThrownBy(() -> nachtrag.nachtragen(98L, 2026, 3, new BigDecimal("3000"), null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Mitarbeiter nicht gefunden.");
                });
        verify(lohnabrechnungRepository, never()).save(any());
        assertThat(nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), null, null)).isNotNull();
    }

    @Test
    void bruttoMussGroesserNullSein() {
        for (BigDecimal brutto : Arrays.asList(null, BigDecimal.ZERO, new BigDecimal("-1"))) {
            assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, brutto, null, null))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte einen Bruttolohn größer als 0 eintragen.");
        }
    }

    @Test
    void monatMussZwischenEinsUndZwoelfLiegen() {
        for (Integer monat : Arrays.asList(null, 0, 13)) {
            assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, monat, new BigDecimal("3000"), null, null))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte einen Monat von 1 bis 12 wählen.");
        }
    }

    @Test
    void jahrMussGueltigSein() {
        for (Integer jahr : Arrays.asList(null, 1999, 10000)) {
            assertThatThrownBy(() -> nachtrag.nachtragen(3L, jahr, 3, new BigDecimal("3000"), null, null))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte ein gültiges Jahr wählen.");
        }
    }

    @Test
    void zukuenftigerMonatGeht400() {
        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 6, new BigDecimal("3000"), null, null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Der Monat liegt in der Zukunft.");
        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2027, 1, new BigDecimal("3000"), null, null))
                .hasMessage("Der Monat liegt in der Zukunft.");
    }

    @Test
    void keinPdfInhaltGibt400AuchMitPdfEndung() {
        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"),
                datei("lohn.pdf", "<html><script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte eine PDF-Datei auswählen.");
        verify(lohnabrechnungRepository, never()).save(any());
    }

    @Test
    void zuGrosseDateiGibt400() {
        byte[] gross = new byte[20 * 1024 * 1024 + 1];
        System.arraycopy(PDF, 0, gross, 0, PDF.length);

        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), datei("gross.pdf", gross), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die Datei ist zu groß (höchstens 20 MB).");
    }

    @Test
    void leereDateiZaehltWieKeineDatei() {
        nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), datei("", new byte[0]), null);

        assertThat(gespeichert().getGespeicherterDateiname()).isNull();
    }

    @Test
    void mehrAlsZweiNachkommastellenGeht400() {
        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000.555"), null, null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte den Bruttolohn mit höchstens zwei Nachkommastellen eintragen.");
        nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000.500"), null, null);
        assertThat(gespeichert().getBruttolohn()).isEqualByComparingTo("3000.50");
    }

    @Test
    void bruttoUeberEinerMillionGeht400() {
        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("1000000.01"), null, null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Der Bruttolohn ist zu hoch. Bitte den Betrag prüfen.");
        nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("1000000"), null, null);
        assertThat(gespeichert().getBruttolohn()).isEqualByComparingTo("1000000");
    }

    @Test
    void altDublettenImMonatMitBruttoGeben409() {
        Lohnabrechnung ohne = new Lohnabrechnung();
        ohne.setId(9L);
        Lohnabrechnung mit = new Lohnabrechnung();
        mit.setId(5L);
        mit.setBruttolohn(new BigDecimal("2900"));
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(3L, 2026, 3))
                .thenReturn(List.of(ohne, mit));

        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(lohnabrechnungRepository, never()).save(any());
    }

    @Test
    void altDublettenOhneBruttoErgaenztDieJuengste() {
        Lohnabrechnung juengste = new Lohnabrechnung();
        juengste.setId(9L);
        juengste.setMitarbeiter(max);
        juengste.setJahr(2026);
        juengste.setMonat(3);
        Lohnabrechnung aeltere = new Lohnabrechnung();
        aeltere.setId(5L);
        aeltere.setMitarbeiter(max);
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(3L, 2026, 3))
                .thenReturn(List.of(juengste, aeltere));

        LohnabrechnungDto dto = nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), null, null);

        assertThat(gespeichert()).isSameAs(juengste);
        assertThat(dto.getId()).isEqualTo(9L);
        assertThat(aeltere.getBruttolohn()).isNull();
    }

    @Test
    void beiRollbackWirdDieAbgelegtePdfWiederGeloescht() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), datei("lohn.pdf", PDF), null);
            Path abgelegt = ordner.resolve(gespeichert().getGespeicherterDateiname());
            assertThat(abgelegt).exists();

            for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
                s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }

            assertThat(abgelegt).doesNotExist();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void beiCommitBleibtDiePdf() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), datei("lohn.pdf", PDF), null);
            Path abgelegt = ordner.resolve(gespeichert().getGespeicherterDateiname());

            for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
                s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }

            assertThat(abgelegt).exists();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void scheitertDasSpeichernWirdDiePdfSofortGeloescht() throws Exception {
        when(lohnabrechnungRepository.save(any(Lohnabrechnung.class))).thenThrow(new IllegalStateException("DB weg"));

        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), datei("lohn.pdf", PDF), null))
                .isInstanceOf(IllegalStateException.class);

        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).isEmpty();
        }
    }
    @Test
    void mitSeitenWirdNurDieseSeiteAbgelegt() throws Exception {
        nachtrag.nachtragen(3L, 2026, 4, new BigDecimal("2879.80"),
                datei("Sammel November.pdf", TestPdfs.mitSeiten(12)), "3-4");

        Lohnabrechnung l = gespeichert();
        byte[] abgelegt = Files.readAllBytes(ordner.resolve(l.getGespeicherterDateiname()));
        assertThat(TestPdfs.seitenNummern(abgelegt)).containsExactly(3, 4);
        assertThat(l.getOriginalDateiname()).isEqualTo("Sammel November.pdf");
    }

    @Test
    void seitenOhneDateiWerdenIgnoriert() {
        nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), null, "99");

        assertThat(gespeichert().getGespeicherterDateiname()).isNull();
    }

    @Test
    void seiteAusserhalbGibt400UndNichtsWirdAbgelegt() throws Exception {
        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"),
                datei("sammel.pdf", TestPdfs.mitSeiten(2)), "5"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Seite 5 gibt es in der PDF nicht. Sie hat 2 Seiten.");
        verify(lohnabrechnungRepository, never()).save(any());
        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).isEmpty();
        }
    }
    @Test
    void langerDateinameWirdFuerDieSpalteGekuerzt() {
        String lang = "z".repeat(300) + ".pdf";

        nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"), datei(lang, TestPdfs.mitSeiten(1)), null);
        assertThat(gespeichert().getOriginalDateiname()).hasSize(255).endsWith(".pdf");
    }

    @Test
    void mehrseitigePdfOhneSeitenGibt400UndNichtsWirdAbgelegt() throws Exception {
        assertThatThrownBy(() -> nachtrag.nachtragen(3L, 2026, 3, new BigDecimal("3000"),
                datei("sammel.pdf", TestPdfs.mitSeiten(5)), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die PDF hat 5 Seiten. Bitte die Seiten für Max Mustermann angeben.");
        verify(lohnabrechnungRepository, never()).save(any());
        try (var dateien = Files.list(ordner)) {
            assertThat(dateien).isEmpty();
        }
    }
}
