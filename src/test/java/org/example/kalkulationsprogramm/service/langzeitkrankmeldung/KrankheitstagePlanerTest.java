package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class KrankheitstagePlanerTest {

    @Test
    @DisplayName("Ein Fehler hält die anderen Meldungen nicht auf; im Log steht nur die Nummer")
    void fehlerBleibtBeiSeinerMeldung(CapturedOutput log) {
        KrankheitstageEintragen eintragen = mock(KrankheitstageEintragen.class);
        given(eintragen.offeneMeldungen()).willReturn(List.of(1L, 2L, 3L));
        willThrow(new IllegalStateException("Max Mustermann")).given(eintragen).fortschreiben(2L);

        new KrankheitstagePlaner(eintragen).eintragen();

        verify(eintragen).fortschreiben(1L);
        verify(eintragen).fortschreiben(3L);
        assertThat(log.getAll()).contains("Langzeitkrankmeldung 2 ").doesNotContain("Mustermann");
    }
}
