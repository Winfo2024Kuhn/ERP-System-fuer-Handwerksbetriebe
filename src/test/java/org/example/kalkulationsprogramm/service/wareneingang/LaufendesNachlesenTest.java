package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionNachtrag;
import org.example.kalkulationsprogramm.service.dokumentanalyse.PositionenNachlese;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;

/** „Positionen werden gelesen“ darf nie stehen bleiben, sonst wartet das Handy für immer. */
class LaufendesNachlesenTest {

    private static final Instant JETZT = Instant.parse("2026-09-01T08:00:00Z");

    private final Clock uhr = mock(Clock.class);
    private final LaufendesNachlesen laufend = new LaufendesNachlesen(uhr);
    private final PositionenNachlese nachlese = mock(PositionenNachlese.class);

    @BeforeEach
    void uhrStellen() {
        when(uhr.instant()).thenReturn(JETZT);
        when(uhr.getZone()).thenReturn(ZoneOffset.UTC);
    }

    @Test
    void giltNurFuerDiesesDokumentUndBisZumEnde() {
        assertThat(laufend.laeuft(1L)).isFalse();
        laufend.beginne(1L);
        assertThat(laufend.laeuft(1L)).isTrue();
        assertThat(laufend.laeuft(2L)).isFalse();
        laufend.beende(1L);
        assertThat(laufend.laeuft(1L)).isFalse();
    }

    /** Hängt der KI-Aufruf, zeigt das Handy die Lieferung trotzdem irgendwann ohne Hinweis. */
    @Test
    void endetSpaetestensNachDerHoechstdauer() {
        laufend.beginne(1L);
        when(uhr.instant()).thenReturn(JETZT.plus(LaufendesNachlesen.HOECHSTENS).minusSeconds(1));
        assertThat(laufend.laeuft(1L)).isTrue();
        when(uhr.instant()).thenReturn(JETZT.plus(LaufendesNachlesen.HOECHSTENS));
        assertThat(laufend.laeuft(1L)).isFalse();
        assertThat(LaufendesNachlesen.HOECHSTENS).isLessThanOrEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void waehrendDesLesensTrueDanachFalseAuchNachEinemFehler() {
        LieferscheinNachlesen nachlesen = new LieferscheinNachlesen(nachlese, laufend);
        doAnswer(a -> {
            assertThat(laufend.laeuft(1L)).isTrue();
            return 1;
        }).when(nachlese).positionenNachlesen(1L);
        laufend.beginne(1L);
        nachlesen.lies(1L);
        assertThat(laufend.laeuft(1L)).isFalse();

        doThrow(new IllegalStateException("KI nicht erreichbar")).when(nachlese).positionenNachlesen(2L);
        laufend.beginne(2L);
        nachlesen.lies(2L);
        assertThat(laufend.laeuft(2L)).isFalse();

        doThrow(new NoClassDefFoundError("x")).when(nachlese).positionenNachlesen(3L);
        laufend.beginne(3L);
        assertThatCode(() -> nachlesen.lies(3L)).isInstanceOf(NoClassDefFoundError.class);
        assertThat(laufend.laeuft(3L)).isFalse();
    }

    /** Beim Herunterfahren nimmt der Hintergrund nichts mehr an; der Scan ist trotzdem gespeichert. */
    @Test
    void abgelehnterAuftragBleibtNichtStehen() {
        LieferscheinNachlesen nachlesen = mock(LieferscheinNachlesen.class);
        doAnswer(a -> {
            assertThat(laufend.laeuft(1L)).isTrue();
            throw new TaskRejectedException("voll");
        }).when(nachlesen).lies(anyLong());
        WareneingangEinstellung einstellung = mock(WareneingangEinstellung.class);
        when(einstellung.istErweitert()).thenReturn(true);
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(1L);
        dokument.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        Beleg beleg = new Beleg();
        beleg.setUploadDatum(LocalDateTime.now());

        assertThatCode(() -> new LieferscheinPositionen(einstellung, mock(LieferantDokumentPositionNachtrag.class),
                nachlesen, laufend).nachAnlage(beleg, dokument)).doesNotThrowAnyException();

        assertThat(laufend.laeuft(1L)).isFalse();
    }
}
