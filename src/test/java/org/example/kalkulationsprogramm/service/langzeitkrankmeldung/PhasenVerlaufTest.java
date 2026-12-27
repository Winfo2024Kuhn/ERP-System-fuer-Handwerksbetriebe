package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhase;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Was über den Service nicht zu erreichen ist, weil er Lücken ablehnt; der Rest steht im {@link LangzeitkrankmeldungJpaTest}. */
class PhasenVerlaufTest {

    private static final LocalDate BEGINN = LocalDate.of(2025, 10, 1);

    @ParameterizedTest
    @CsvSource({ "0,", "1,2025-10-10" })
    @DisplayName("Letzte Stufe gelöscht: Endete die davor am Vortag, ist sie wieder offen, mit Lücke behält sie ihr Ende")
    void stufeDavor(int tageLuecke, LocalDate endeDanach) {
        Langzeitkrankmeldung meldung = new Langzeitkrankmeldung();
        meldung.setStatus(LangzeitkrankmeldungStatus.LAUFEND);
        meldung.setLohnfortzahlungBis(BEGINN);
        LangzeitkrankmeldungPhase davor = stufe(meldung, BEGINN, LocalDate.of(2025, 10, 10));
        LangzeitkrankmeldungPhase letzte = stufe(meldung, LocalDate.of(2025, 10, 11).plusDays(tageLuecke), null);

        PhasenVerlauf.entferne(meldung, letzte);

        assertThat(meldung.getPhasen()).containsExactly(davor);
        assertThat(davor.getBisDatum()).isEqualTo(endeDanach);
    }

    private static LangzeitkrankmeldungPhase stufe(Langzeitkrankmeldung meldung, LocalDate von, LocalDate bis) {
        LangzeitkrankmeldungPhase phase = new LangzeitkrankmeldungPhase();
        phase.setTyp(LangzeitkrankmeldungPhaseTyp.WIEDEREINGLIEDERUNG);
        phase.setVonDatum(von);
        phase.setBisDatum(bis);
        meldung.getPhasen().add(phase);
        return phase;
    }
}
