package org.example.kalkulationsprogramm.service.textbezug;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;

class TextbezugListenerTest {

    private final RechnungTextbezug textbezug = mock(RechnungTextbezug.class);

    @Test
    void fehlerStoertDenImportNicht() {
        doThrow(new IllegalStateException("Datenbank weg")).when(textbezug).pruefe(any());

        assertThatCode(() -> new TextbezugListener(textbezug, new SyncTaskExecutor())
                .nachEinordnung(new BelegEingeordnet(1L))).doesNotThrowAnyException();
        verify(textbezug).pruefe(1L);
    }

    @Test
    void beimHerunterfahrenWirdNurProtokolliert() {
        var listener = new TextbezugListener(textbezug, aufgabe -> {
            throw new TaskRejectedException("beendet");
        });

        assertThatCode(() -> listener.nachEinordnung(new BelegEingeordnet(1L))).doesNotThrowAnyException();
        assertThatCode(() -> listener.nachNeuVerknuepfen(new LieferantNeuVerknuepft(7L))).doesNotThrowAnyException();
        verifyNoInteractions(textbezug);
    }

    @Test
    void neuVerknuepfenPrueftDenLieferanten() {
        doThrow(new IllegalStateException("Datenbank weg")).when(textbezug).pruefeLieferant(any());

        assertThatCode(() -> new TextbezugListener(textbezug, new SyncTaskExecutor())
                .nachNeuVerknuepfen(new LieferantNeuVerknuepft(7L))).doesNotThrowAnyException();
        verify(textbezug).pruefeLieferant(7L);
    }

    @Test
    void ungespeicherterBelegWirdUebergangen() {
        new TextbezugListener(textbezug, new SyncTaskExecutor()).nachEinordnung(new BelegEingeordnet(null));

        verifyNoInteractions(textbezug);
    }
}
