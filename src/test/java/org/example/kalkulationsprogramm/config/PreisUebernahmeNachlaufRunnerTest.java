package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeNachlauf;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SyncTaskExecutor;

@ExtendWith(MockitoExtension.class)
class PreisUebernahmeNachlaufRunnerTest {

    @Mock private PreisUebernahmeNachlauf nachlauf;
    @Mock private SystemSettingsService einstellungen;

    private PreisUebernahmeNachlaufRunner runner() {
        return new PreisUebernahmeNachlaufRunner(nachlauf, einstellungen, new SyncTaskExecutor());
    }

    @Test
    @DisplayName("Erster Start: Nachlauf läuft und merkt sich „fertig“")
    void laeuftEinmal() {
        when(einstellungen.get(PreisUebernahmeNachlaufRunner.EINSTELLUNG, "false")).thenReturn("false");
        when(einstellungen.get(LieferantDokumentPositionNachtragRunner.EINSTELLUNG, "0")).thenReturn("1");

        runner().nachDemStart();

        verify(nachlauf).laufe();
        verify(einstellungen).save(eq(PreisUebernahmeNachlaufRunner.EINSTELLUNG), eq("true"), anyString());
    }

    @Test
    @DisplayName("Schon erledigt: kein zweiter Lauf")
    void schonFertig() {
        when(einstellungen.get(PreisUebernahmeNachlaufRunner.EINSTELLUNG, "false")).thenReturn("true");

        assertThat(runner().laufeFallsNoetig()).isFalse();

        verify(nachlauf, never()).laufe();
    }

    @Test
    @DisplayName("Fehler: nicht als fertig merken, beim nächsten Start erneut")
    void fehlerWirdNichtGemerkt() {
        when(einstellungen.get(PreisUebernahmeNachlaufRunner.EINSTELLUNG, "false")).thenReturn("false");
        when(einstellungen.get(LieferantDokumentPositionNachtragRunner.EINSTELLUNG, "0")).thenReturn("1");
        when(nachlauf.laufe()).thenThrow(new IllegalStateException("Datenbank weg"));

        assertThat(runner().laufeFallsNoetig()).isFalse();

        verify(einstellungen, never()).save(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Positionen-Nachtrag noch nicht fertig: kein Lauf, nichts gemerkt – beim nächsten Start erneut")
    void wartetAufPositionenNachtrag() {
        when(einstellungen.get(PreisUebernahmeNachlaufRunner.EINSTELLUNG, "false")).thenReturn("false");
        when(einstellungen.get(LieferantDokumentPositionNachtragRunner.EINSTELLUNG, "0")).thenReturn("0");

        assertThat(runner().laufeFallsNoetig()).isFalse();

        verify(nachlauf, never()).laufe();
        verify(einstellungen, never()).save(anyString(), anyString(), anyString());
    }
}
