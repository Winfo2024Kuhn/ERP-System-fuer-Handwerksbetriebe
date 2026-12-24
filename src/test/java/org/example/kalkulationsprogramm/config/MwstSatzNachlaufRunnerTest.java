package org.example.kalkulationsprogramm.config;

import org.example.kalkulationsprogramm.service.beleg.MwstSatzNachlauf;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class MwstSatzNachlaufRunnerTest {

    private final MwstSatzNachlauf nachlauf = mock(MwstSatzNachlauf.class);

    @Test
    @DisplayName("Ein Fehler im Nachlauf verhindert den Programmstart nicht")
    void fehlerBleibtFolgenlos() {
        doThrow(new IllegalStateException("Datenbank weg")).when(nachlauf).laufe();

        assertThatCode(() -> new MwstSatzNachlaufRunner(nachlauf, new SyncTaskExecutor()).nachDemStart())
                .doesNotThrowAnyException();

        verify(nachlauf).laufe();
    }

    @Test
    @DisplayName("Voller Thread-Pool verhindert den Programmstart nicht")
    void vollerPoolBleibtFolgenlos() {
        assertThatCode(() -> new MwstSatzNachlaufRunner(nachlauf, aufgabe -> {
            throw new TaskRejectedException("voll");
        }).nachDemStart()).doesNotThrowAnyException();

        verifyNoInteractions(nachlauf);
    }
}
