package org.example.kalkulationsprogramm.service.bgbescheid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
import org.example.kalkulationsprogramm.domain.BgBeitragsbescheidFassung;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidFassungDto;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidFassungRepository;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

/** Frühere Stände eines Bescheids: sichern, seitenweise lesen, PDF finden. */
class BgBescheidFassungenTest {

    private static final Clock UHR = Clock.fixed(Instant.parse("2026-06-01T08:00:00Z"), ZoneId.of("Europe/Berlin"));

    @TempDir Path ordner;

    private BgBeitragsbescheidFassungRepository fassungRepository;
    private BgBeitragsbescheidRepository bescheidRepository;
    private BgBescheidDateiablage ablage;
    private BgBescheidFassungen fassungen;

    @BeforeEach
    void setUp() {
        fassungRepository = mock(BgBeitragsbescheidFassungRepository.class);
        bescheidRepository = mock(BgBeitragsbescheidRepository.class);
        ablage = new BgBescheidDateiablage(ordner.toString());
        fassungen = new BgBescheidFassungen(fassungRepository, bescheidRepository, ablage, UHR);
        when(fassungRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static BgBeitragsbescheid bescheid() {
        BgBeitragsbescheid b = new BgBeitragsbescheid();
        b.setId(7L);
        b.setJahr(2025);
        b.setBeitrag(new BigDecimal("3650.00"));
        b.setLohnsumme(new BigDecimal("176900.00"));
        b.setPdfDateiname("alt-uuid.pdf");
        b.setPdfOriginalname("alt.pdf");
        return b;
    }

    private static BgBeitragsbescheidFassung fassung(long id, String pdf) {
        BgBeitragsbescheidFassung f = new BgBeitragsbescheidFassung();
        f.setId(id);
        f.setJahr(2025);
        f.setBeitrag(new BigDecimal("3650.00"));
        f.setLohnsumme(new BigDecimal("176900.00"));
        f.setPdfDateiname(pdf);
        f.setPdfOriginalname("alt.pdf");
        f.setErsetztAm(LocalDateTime.of(2026, 6, 1, 10, 0));
        f.setErsetztVon("Erika Musterfrau");
        return f;
    }

    @Test
    void sichertDenStandMitPdfVerweisUndZeitpunkt() {
        BgBeitragsbescheid bescheid = bescheid();

        BgBeitragsbescheidFassung f = fassungen.sichere(bescheid, "Max Mustermann");

        assertThat(f.getBescheid()).isSameAs(bescheid);
        assertThat(f.getJahr()).isEqualTo(2025);
        assertThat(f.getBeitrag()).isEqualByComparingTo("3650.00");
        assertThat(f.getLohnsumme()).isEqualByComparingTo("176900.00");
        assertThat(f.getPdfDateiname()).isEqualTo("alt-uuid.pdf");
        assertThat(f.getPdfOriginalname()).isEqualTo("alt.pdf");
        assertThat(f.getErsetztAm()).isEqualTo(LocalDateTime.of(2026, 6, 1, 10, 0));
        assertThat(f.getErsetztVon()).isEqualTo("Max Mustermann");
    }

    @Test
    void werErsetztHatWirdBereinigtOderBleibtLeer() {
        assertThat(fassungen.sichere(bescheid(), "Max\nMustermann").getErsetztVon()).isEqualTo("Max Mustermann");
        assertThat(fassungen.sichere(bescheid(), "x".repeat(300)).getErsetztVon()).hasSize(200);
        assertThat(fassungen.sichere(bescheid(), " ").getErsetztVon()).isNull();
    }

    @Test
    void seiteNeuesteZuerstMitSatz() {
        when(bescheidRepository.existsById(7L)).thenReturn(true);
        when(fassungRepository.seite(eq(7L), any())).thenReturn(new PageImpl<>(List.of(fassung(3L, "x.pdf")),
                PageRequest.of(0, 10), 1));

        Seite<BgBescheidFassungDto> seite = fassungen.seite(7L, 0, 10);

        assertThat(seite.gesamt()).isEqualTo(1);
        assertThat(seite.seite()).isZero();
        assertThat(seite.seitenGroesse()).isEqualTo(10);
        assertThat(seite.eintraege()).singleElement().satisfies(e -> {
            assertThat(e.id()).isEqualTo(3L);
            assertThat(e.satzProzent()).isEqualByComparingTo("2.0633");
            assertThat(e.pdfName()).isEqualTo("alt.pdf");
            assertThat(e.ersetztAm()).isEqualTo(LocalDateTime.of(2026, 6, 1, 10, 0));
            assertThat(e.ersetztVon()).isEqualTo("Erika Musterfrau");
        });
    }

    @Test
    void seiteUndGroesseWerdenBegrenzt() {
        when(bescheidRepository.existsById(7L)).thenReturn(true);
        when(fassungRepository.seite(eq(7L), any()))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.<Pageable>getArgument(1), 0));

        assertThat(fassungen.seite(7L, -1, 100_000).seitenGroesse()).isEqualTo(50);
        ArgumentCaptor<Pageable> seite = ArgumentCaptor.forClass(Pageable.class);
        verify(fassungRepository).seite(eq(7L), seite.capture());
        assertThat(seite.getValue().getPageNumber()).isZero();
        assertThat(seite.getValue().getPageSize()).isEqualTo(50);
        assertThat(fassungen.seite(7L, 0, 0).seitenGroesse()).isEqualTo(1);
    }

    @Test
    void riesigeSeiteBleibtImZahlenbereichStatt500() {
        when(bescheidRepository.existsById(7L)).thenReturn(true);
        when(fassungRepository.seite(eq(7L), any()))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.<Pageable>getArgument(1), 0));

        Seite<BgBescheidFassungDto> dto = fassungen.seite(7L, Integer.MAX_VALUE, 50);

        assertThat(dto.eintraege()).isEmpty();
        ArgumentCaptor<Pageable> seite = ArgumentCaptor.forClass(Pageable.class);
        verify(fassungRepository).seite(eq(7L), seite.capture());
        assertThat(seite.getValue().getOffset()).isLessThanOrEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void unbekannterBescheidGibt404() {
        when(bescheidRepository.existsById(any())).thenReturn(false);

        assertThatThrownBy(() -> fassungen.seite(99L, 0, 10)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> fassungen.seite(null, 0, 10)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void pdfNurWennFassungUndDateiDaSind() {
        String name = ablage.speichereBisZumRollback(new byte[] {1});
        when(fassungRepository.findById(3L)).thenReturn(Optional.of(fassung(3L, name)));
        when(fassungRepository.findById(4L)).thenReturn(Optional.of(fassung(4L, "../../etc/passwd")));
        when(fassungRepository.findById(5L)).thenReturn(Optional.empty());

        assertThat(fassungen.pdf(3L)).hasValueSatisfying(p -> assertThat(p.anzeigeName()).isEqualTo("alt.pdf"));
        assertThat(fassungen.pdf(4L)).isEmpty();
        assertThat(fassungen.pdf(5L)).isEmpty();
        assertThat(fassungen.pdf(null)).isEmpty();
    }
}
