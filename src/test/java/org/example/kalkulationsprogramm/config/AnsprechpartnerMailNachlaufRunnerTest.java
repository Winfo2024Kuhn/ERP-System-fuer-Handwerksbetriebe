package org.example.kalkulationsprogramm.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.example.kalkulationsprogramm.service.lieferantansprechpartner.AnsprechpartnerMailNachlauf;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;

class AnsprechpartnerMailNachlaufRunnerTest {

    @Test
    @DisplayName("Nach dem Start und nachts wird der Nachlauf angestoßen (er selbst prüft, ob er erledigt ist)")
    void stoesstNachlaufAn() {
        AnsprechpartnerMailNachlauf nachlauf = mock(AnsprechpartnerMailNachlauf.class);
        AnsprechpartnerMailNachlaufRunner runner = new AnsprechpartnerMailNachlaufRunner(nachlauf,
                new SyncTaskExecutor());

        runner.nachDemStart();
        runner.naechtlich();

        verify(nachlauf, times(2)).nachholenFallsNoetig();
    }

    @Test
    @DisplayName("Nachts läuft der Nachlauf im Hintergrund-Pool, nicht im Scheduler-Thread (Sekunden je KI-Analyse)")
    void naechtlichImHintergrund() {
        AnsprechpartnerMailNachlauf nachlauf = mock(AnsprechpartnerMailNachlauf.class);
        TaskExecutor pool = mock(TaskExecutor.class);
        AnsprechpartnerMailNachlaufRunner runner = new AnsprechpartnerMailNachlaufRunner(nachlauf, pool);

        runner.naechtlich();

        verify(pool).execute(any());
        verify(nachlauf, never()).nachholenFallsNoetig();
    }
}
