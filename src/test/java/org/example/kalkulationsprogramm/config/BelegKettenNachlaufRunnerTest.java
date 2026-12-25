package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.beleg.BelegKettenNachlauf;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;

class BelegKettenNachlaufRunnerTest {

    private static final String KEY = BelegKettenNachlaufRunner.EINSTELLUNG;

    private final BelegKettenNachlauf nachlauf = mock(BelegKettenNachlauf.class);
    private final SystemSettingsService einstellungen = mock(SystemSettingsService.class);
    private final BelegKettenNachlaufRunner runner =
            new BelegKettenNachlaufRunner(nachlauf, einstellungen, new SyncTaskExecutor());

    @Test
    void ersterStart_merktErstDieGrenze_danachFertig() {
        when(nachlauf.hoechsteBelegId()).thenReturn(42L);
        when(nachlauf.laufe(42L)).thenReturn(true);

        runner.nachDemStart();

        var reihenfolge = inOrder(einstellungen, nachlauf);
        reihenfolge.verify(einstellungen).save(eq(KEY), eq("42"), any());
        reihenfolge.verify(nachlauf).laufe(42L);
        reihenfolge.verify(einstellungen).save(eq(KEY), eq("fertig"), any());
    }

    @Test
    void fertig_laeuftNieWieder() {
        when(einstellungen.get(KEY, null)).thenReturn("fertig");

        runner.nachDemStart();

        verifyNoInteractions(nachlauf);
    }

    @Test
    void gescheiterterBeleg_naechsterStartNimmtDieselbeGrenze() {
        when(einstellungen.get(KEY, null)).thenReturn("42");
        when(nachlauf.laufe(42L)).thenReturn(false);

        runner.nachDemStart();

        verify(nachlauf).laufe(42L);
        verify(nachlauf, never()).hoechsteBelegId();
        verify(einstellungen, never()).save(any(), any(), any());
    }

    @Test
    void fehlerUndVollerPoolVerhindernDenStartNicht() {
        when(einstellungen.get(KEY, null)).thenReturn("42");
        when(nachlauf.laufe(anyLong())).thenThrow(new IllegalStateException("Datenbank weg"));
        assertThatCode(runner::nachDemStart).doesNotThrowAnyException();
        verify(einstellungen, never()).save(any(), any(), any());

        assertThatCode(() -> new BelegKettenNachlaufRunner(nachlauf, einstellungen, aufgabe -> {
            throw new TaskRejectedException("voll");
        }).nachDemStart()).doesNotThrowAnyException();
    }
}
