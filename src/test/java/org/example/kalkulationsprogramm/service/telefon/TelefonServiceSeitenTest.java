package org.example.kalkulationsprogramm.service.telefon;

import org.example.kalkulationsprogramm.domain.Sprachnachricht;
import org.example.kalkulationsprogramm.domain.TelefonZuordnung;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.Telefon.SprachnachrichtDto;
import org.example.kalkulationsprogramm.repository.KontaktRufnummerRepository;
import org.example.kalkulationsprogramm.repository.SprachnachrichtRepository;
import org.example.kalkulationsprogramm.repository.SteuerberaterKontaktRepository;
import org.example.kalkulationsprogramm.repository.TelefonAnrufRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Seitenschnitt des Anrufbeantworters ohne Datenbank: Obergrenze und ein Rufnummern-Verzeichnis je Seite. */
@ExtendWith(MockitoExtension.class)
class TelefonServiceSeitenTest {

    @Mock TelefonAnrufRepository anrufRepository;
    @Mock SprachnachrichtRepository nachrichtRepository;
    @Mock KontaktRufnummerRepository kontaktRufnummerRepository;
    @Mock SteuerberaterKontaktRepository steuerberaterRepository;
    @Mock RufnummernZuordnungService zuordnung;
    @Mock SprachnachrichtDateiablage ablage;

    private TelefonService service() {
        return new TelefonService(anrufRepository, nachrichtRepository, kontaktRufnummerRepository,
                steuerberaterRepository, zuordnung, ablage, Clock.systemDefaultZone());
    }

    private static Sprachnachricht nachricht(long id) {
        Sprachnachricht s = new Sprachnachricht();
        s.setId(id);
        s.setAnrufbeantworter(0);
        s.setZeitpunkt(LocalDateTime.of(2026, 9, 29, 8, 0));
        s.setNummerRoh("0931 1234567");
        s.setZuordnung(TelefonZuordnung.KEINE);
        return s;
    }

    @Test
    @DisplayName("Seitengröße wird auf 100 begrenzt, negative Seite wird 0, Verzeichnis nur einmal je Seite")
    void begrenztUndEinVerzeichnis() {
        when(zuordnung.verzeichnis()).thenReturn(new RufnummernZuordnungService.Verzeichnis());
        when(nachrichtRepository.suche(anyBoolean(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(nachricht(1), nachricht(2), nachricht(3)),
                        i.getArgument(6, Pageable.class), 250));

        Seite<SprachnachrichtDto> seite = service().sprachnachrichten(false, null, null, null, null, -1, 100_000);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(nachrichtRepository).suche(eq(false), isNull(), isNull(), isNull(), isNull(), isNull(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(seite.eintraege()).extracting(SprachnachrichtDto::id).containsExactly(1L, 2L, 3L);
        assertThat(seite.gesamt()).isEqualTo(250);
        assertThat(seite.seitenGroesse()).isEqualTo(100);
        verify(zuordnung, times(1)).verzeichnis();
    }
}
