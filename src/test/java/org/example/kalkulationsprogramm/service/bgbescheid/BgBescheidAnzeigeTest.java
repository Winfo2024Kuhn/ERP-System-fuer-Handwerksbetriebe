package org.example.kalkulationsprogramm.service.bgbescheid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BgBeitragsbescheid;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidDto;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidFassungRepository;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DTOs mit Satz und Anzahl Fassungen (eine Abfrage je Seite), PDF des Bescheids. */
class BgBescheidAnzeigeTest {

    @TempDir Path ordner;

    private static BgBeitragsbescheid bescheid(long id, int jahr, String pdf, String name) {
        BgBeitragsbescheid b = new BgBeitragsbescheid();
        b.setId(id);
        b.setJahr(jahr);
        b.setBeitrag(new BigDecimal("1000.00"));
        b.setLohnsumme(new BigDecimal("50000.00"));
        b.setPdfDateiname(pdf);
        b.setPdfOriginalname(name);
        return b;
    }

    @Test
    void dtosMitAnzahlFassungenAusEinerAbfrage() {
        BgBeitragsbescheidFassungRepository fassungen = mock(BgBeitragsbescheidFassungRepository.class);
        when(fassungen.anzahlJeBescheid(anyList())).thenReturn(List.<Object[]>of(new Object[] { 1L, 3L },
                new Object[] { null, 1L }));
        BgBescheidAnzeige anzeige = new BgBescheidAnzeige(mock(BgBeitragsbescheidRepository.class), fassungen,
                new BgBescheidDateiablage(ordner.toString()));

        Map<Integer, BgBescheidDto> dtos = anzeige.dtos(List.of(bescheid(1L, 2024, null, null),
                bescheid(2L, 2025, null, null)));

        assertThat(dtos.get(2024).anzahlFassungen()).isEqualTo(3);
        assertThat(dtos.get(2025).anzahlFassungen()).isZero();
        assertThat(dtos.get(2025).satzProzent()).isEqualByComparingTo("2.0000");
        verify(fassungen, times(1)).anzahlJeBescheid(anyList());
        assertThat(anzeige.dtos(List.of())).isEmpty();
    }

    @Test
    void pdfNurMitDateiImOrdner() {
        BgBeitragsbescheidRepository bescheide = mock(BgBeitragsbescheidRepository.class);
        BgBescheidDateiablage ablage = new BgBescheidDateiablage(ordner.toString());
        String name = ablage.speichereBisZumRollback(new byte[] { 1 });
        when(bescheide.findById(1L)).thenReturn(Optional.of(bescheid(1L, 2025, name, "BGHM.pdf")));
        when(bescheide.findById(2L)).thenReturn(Optional.of(bescheid(2L, 2025, "../../etc/passwd", null)));
        when(bescheide.findById(3L)).thenReturn(Optional.of(bescheid(3L, 2025, name, " ")));
        when(bescheide.findById(4L)).thenReturn(Optional.empty());
        BgBescheidAnzeige anzeige = new BgBescheidAnzeige(bescheide, mock(BgBeitragsbescheidFassungRepository.class),
                ablage);

        assertThat(anzeige.pdf(1L)).hasValueSatisfying(p -> assertThat(p.anzeigeName()).isEqualTo("BGHM.pdf"));
        assertThat(anzeige.pdf(2L)).isEmpty();
        assertThat(anzeige.pdf(3L)).hasValueSatisfying(p -> assertThat(p.anzeigeName()).isEqualTo("bg-bescheid.pdf"));
        assertThat(anzeige.pdf(4L)).isEmpty();
        assertThat(anzeige.pdf(null)).isEmpty();
    }
}
