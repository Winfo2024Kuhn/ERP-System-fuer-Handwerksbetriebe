package org.example.kalkulationsprogramm.service.beleg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAnhang;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegAnhangRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** Foto der unterschriebenen Quittung nachreichen, auch nach dem Monatsabschluss. Nur Dummy-Daten. */
@ExtendWith(MockitoExtension.class)
class BelegAnhaengeTest {

    @TempDir private Path uploads;
    @Mock private BelegRepository belege;
    @Mock private BelegAnhangRepository anhaenge;
    @Mock private BelegAbfrage abfrage;
    @Mock private BelegAuditService auditService;
    private BelegAnhaenge dienst;
    private Beleg beleg;
    private final Mitarbeiter max = new Mitarbeiter();

    @BeforeEach
    void festgeschriebenerBeleg() {
        BelegUpload upload = new BelegUpload(null, null, null, null);
        ReflectionTestUtils.setField(upload, "uploadPath", uploads.toString());
        dienst = new BelegAnhaenge(belege, anhaenge, abfrage, upload, auditService);
        beleg = new Beleg();
        beleg.setId(5L);
        beleg.setFestgeschrieben(true);
        beleg.setGespeicherterDateiname("quittung.pdf");
        lenient().when(belege.findByIdZumAendern(5L)).thenReturn(Optional.of(beleg));
        lenient().when(abfrage.sichtbarerBeleg(5L)).thenReturn(beleg);
        lenient().when(anhaenge.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void haengtAuchAnFestgeschriebeneAn_belegdateiBleibt() throws IOException {
        BelegDto.Anhang anhang = dienst.haengeAn(5L, foto("Quittung Dezember.JPG", "image/jpeg"), max).orElseThrow();

        assertThat(anhang.dateiname()).isEqualTo("Quittung Dezember.JPG");
        ArgumentCaptor<BelegAnhang> gespeichert = ArgumentCaptor.forClass(BelegAnhang.class);
        verify(anhaenge).save(gespeichert.capture());
        BelegAnhang a = gespeichert.getValue();
        // Der Name auf der Platte ist erzeugt, nicht der des Nutzers.
        assertThat(a.getGespeicherterDateiname()).matches("[0-9a-f-]{36}\\.jpg");
        assertThat(uploads.resolve("belege").resolve(a.getGespeicherterDateiname())).hasBinaryContent(new byte[] {1, 2});
        assertThat(a.getDateiHash()).hasSize(64);
        assertThat(a.getHochgeladenVon()).isSameAs(max);
        assertThat(beleg.getGespeicherterDateiname()).isEqualTo("quittung.pdf");
        verify(belege, never()).save(any());
        verify(auditService).protokolliereAenderung(eq(beleg), eq(max), contains("Datei angehängt"), isNull());
    }

    @Test
    void elfterAnhang_409_ohneDatei() {
        when(anhaenge.countByBelegId(5L)).thenReturn(10L);

        assertThatThrownBy(() -> dienst.haengeAn(5L, foto("a.jpg", "image/jpeg"), max))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("höchstens 10 Dateien");
        assertThat(uploads).isEmptyDirectory();
    }

    @ParameterizedTest
    @CsvSource({"../../boese.jpg, image/jpeg", "boese.svg, image/svg+xml", "boese.exe, image/jpeg", "ohne, image/jpeg"})
    void unerlaubteDateien_400(String name, String typ) {
        assertThatThrownBy(() -> dienst.haengeAn(5L, foto(name, typ), max))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(anhaenge, auditService);
    }

    @Test
    void unbekannterBelegOderAnhang_leer() throws IOException {
        assertThat(dienst.haengeAn(6L, foto("a.jpg", "image/jpeg"), max)).isEmpty();
        assertThat(dienst.datei(6L, 1L)).isEmpty();
        // Der Anhang eines anderen Belegs ist über diesen nicht zu holen.
        when(anhaenge.findByIdAndBelegId(1L, 5L)).thenReturn(Optional.empty());
        assertThat(dienst.datei(5L, 1L)).isEmpty();
        try (Stream<Path> dateien = Files.list(uploads)) {
            assertThat(dateien).isEmpty();
        }
    }

    private static MockMultipartFile foto(String name, String typ) {
        return new MockMultipartFile("datei", name, typ, new byte[] {1, 2});
    }
}
