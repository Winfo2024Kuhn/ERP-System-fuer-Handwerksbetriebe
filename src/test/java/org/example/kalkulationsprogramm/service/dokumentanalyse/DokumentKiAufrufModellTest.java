package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiModellStufe;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Lohnt sich ein zweiter Aufruf mit der Stufe „Gründlich“? */
class DokumentKiAufrufModellTest extends AnalyseMockBasis {

    /** Ist das Pro-Model auf dasselbe Model gestellt, bringt ein zweiter Aufruf nichts. */
    @Nested
    class ProModelNachversuch {

        private boolean hatEigenesProModel() {
            return kette.kiAufruf().hatEigenesProModel();
        }

        @Test
        void gleichesModelHeisstKeinNachversuch() throws Exception {
            when(kiDienst.modell(KiFunktion.DOKUMENT_ANALYSE, KiModellStufe.STANDARD))
                    .thenReturn(Optional.of("gemini-flash"));
            when(kiDienst.modell(KiFunktion.DOKUMENT_ANALYSE, KiModellStufe.GRUENDLICH))
                    .thenReturn(Optional.of("gemini-flash"));

            assertThat(hatEigenesProModel()).isFalse();
        }

        @Test
        void anderesModelHeisstNachversuch() throws Exception {
            when(kiDienst.modell(KiFunktion.DOKUMENT_ANALYSE, KiModellStufe.STANDARD))
                    .thenReturn(Optional.of("gemini-flash"));
            when(kiDienst.modell(KiFunktion.DOKUMENT_ANALYSE, KiModellStufe.GRUENDLICH))
                    .thenReturn(Optional.of("gemini-pro"));

            assertThat(hatEigenesProModel()).isTrue();
        }
    }
}
