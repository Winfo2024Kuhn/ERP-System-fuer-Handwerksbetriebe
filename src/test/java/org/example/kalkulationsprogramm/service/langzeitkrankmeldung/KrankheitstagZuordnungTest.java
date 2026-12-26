package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhase;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungPhaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Randfälle der Zuordnung; der ganze Weg mit Datenbank steht im {@link LangzeitkrankmeldungJpaTest}. */
@ExtendWith(MockitoExtension.class)
class KrankheitstagZuordnungTest {

    private static final LocalDate BEGINN = LocalDate.of(2025, 10, 1);

    @Mock private AbwesenheitRepository abwesenheiten;
    @Mock private LangzeitkrankmeldungPhaseRepository phasen;

    private KrankheitstagZuordnung zuordnung;
    private Langzeitkrankmeldung meldung;
    private LangzeitkrankmeldungPhase offen;

    @BeforeEach
    void grunddaten() {
        zuordnung = new KrankheitstagZuordnung(abwesenheiten, phasen);
        Mitarbeiter max = new Mitarbeiter();
        max.setId(1L);
        meldung = new Langzeitkrankmeldung();
        meldung.setId(10L);
        meldung.setMitarbeiter(max);
        meldung.setBeginn(BEGINN);
        offen = new LangzeitkrankmeldungPhase();
        offen.setLangzeitkrankmeldung(meldung);
        offen.setTyp(LangzeitkrankmeldungPhaseTyp.KRANKENGELD);
        offen.setVonDatum(BEGINN);
        meldung.getPhasen().add(offen);
    }

    private Abwesenheit gebucht(LocalDate datum, AbwesenheitsTyp typ) {
        Abwesenheit a = new Abwesenheit();
        a.setMitarbeiter(meldung.getMitarbeiter());
        a.setDatum(datum);
        a.setTyp(typ);
        return a;
    }

    private void imKalender(Abwesenheit... tage) {
        given(abwesenheiten.findByMitarbeiterIdAndTypAndDatumBetween(eq(1L), eq(AbwesenheitsTyp.KRANKHEIT), eq(BEGINN), any()))
                .willReturn(List.of(tage));
    }

    @Test
    @DisplayName("Die Datenbank hat die gelöschte Phase schon ausgetragen: Der Tag hängt nur noch an der Meldung und wird gelöst")
    void nurNochAnDerMeldung() {
        offen.setBisDatum(BEGINN.plusDays(5));
        Abwesenheit rest = gebucht(BEGINN.plusDays(10), AbwesenheitsTyp.KRANKHEIT);
        rest.setLangzeitkrankmeldung(meldung);
        imKalender(rest);

        assertThat(zuordnung.ordneNeuZu(meldung)).containsExactly(rest.getDatum());

        assertThat(rest.getLangzeitkrankmeldung()).isNull();
    }

    @Test
    @DisplayName("Richtig zugeordnete Tage gelten nicht als geändert, auch Jahrzehnte später bei offenem Ende")
    void unveraendert() {
        Abwesenheit passt = gebucht(BEGINN.plusYears(30), AbwesenheitsTyp.KRANKHEIT);
        passt.setLangzeitkrankmeldung(meldung);
        passt.setLangzeitkrankmeldungPhase(offen);
        imKalender(passt);

        assertThat(zuordnung.ordneNeuZu(meldung)).isEmpty();
    }

    @Test
    @DisplayName("Keine Krankheit oder nichts zu buchen: keine Abfrage")
    void ohneKrankheitKeineAbfrage() {
        Abwesenheit urlaub = gebucht(BEGINN, AbwesenheitsTyp.URLAUB);

        zuordnung.ordneNeueZu(List.of(urlaub));
        zuordnung.ordneNeueZu(List.of());

        assertThat(urlaub.getLangzeitkrankmeldungPhase()).isNull();
        verifyNoInteractions(phasen);
    }
}
