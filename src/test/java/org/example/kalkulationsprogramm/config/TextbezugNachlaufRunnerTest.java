package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.textbezug.TextbezugNachlauf;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;

@ExtendWith(MockitoExtension.class)
class TextbezugNachlaufRunnerTest {

    @Mock private TextbezugNachlauf nachlauf;
    @Mock private SystemSettingsService einstellungen;

    private TextbezugNachlaufRunner runner() {
        return new TextbezugNachlaufRunner(nachlauf, einstellungen, new SyncTaskExecutor());
    }

    @Test
    @DisplayName("Erster Start: Nachlauf läuft und merkt sich „fertig“")
    void laeuftEinmal() {
        when(einstellungen.get(TextbezugNachlaufRunner.EINSTELLUNG, "false")).thenReturn("false");

        when(nachlauf.laufe()).thenReturn(new TextbezugNachlauf.Ergebnis(2, 1, 0, 0, 0, 0));

        runner().nachDemStart();

        verify(nachlauf).laufe();
        verify(einstellungen).save(eq(TextbezugNachlaufRunner.EINSTELLUNG), eq("true"), anyString());
    }

    @Test
    @DisplayName("Schon erledigt: kein zweiter Lauf")
    void schonFertig() {
        when(einstellungen.get(TextbezugNachlaufRunner.EINSTELLUNG, "false")).thenReturn("true");

        assertThat(runner().laufeFallsNoetig()).isFalse();

        verify(nachlauf, never()).laufe();
    }

    @Test
    @DisplayName("Upload-Ordner fehlt: nicht als fertig merken")
    void unvollstaendigerLaufWirdNichtGemerkt() {
        when(einstellungen.get(TextbezugNachlaufRunner.EINSTELLUNG, "false")).thenReturn("false");
        when(nachlauf.laufe()).thenReturn(new TextbezugNachlauf.Ergebnis(0, 0, 0, 3, 0, 0));

        assertThat(runner().laufeFallsNoetig()).isFalse();

        verify(einstellungen, never()).save(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Fehler: nicht als fertig merken, beim nächsten Start erneut")
    void fehlerWirdNichtGemerkt() {
        when(einstellungen.get(TextbezugNachlaufRunner.EINSTELLUNG, "false")).thenReturn("false");
        when(nachlauf.laufe()).thenThrow(new IllegalStateException("Datenbank weg"));

        assertThat(runner().laufeFallsNoetig()).isFalse();

        verify(einstellungen, never()).save(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Thread-Pool voll: der Start läuft weiter, beim nächsten Start neuer Versuch")
    void vollerThreadPoolStoertDenStartNicht() {
        new TextbezugNachlaufRunner(nachlauf, einstellungen, aufgabe -> {
            throw new TaskRejectedException("voll");
        }).nachDemStart();

        verify(nachlauf, never()).laufe();
        verify(einstellungen, never()).save(anyString(), anyString(), anyString());
    }
}
