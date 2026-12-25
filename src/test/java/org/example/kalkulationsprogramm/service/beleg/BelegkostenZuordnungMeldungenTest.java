package org.example.kalkulationsprogramm.service.beleg;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Die Meldungen von „Belegkosten zuordnen“ stehen genau so im Fenster, deshalb mit echten Umlauten. */
@ExtendWith(MockitoExtension.class)
class BelegkostenZuordnungMeldungenTest {

    @Mock private BelegRepository belege;
    @Mock private KostenstelleRepository kostenstellen;
    @Mock private LieferantDokumentRepository dokumente;
    @Mock private DoppelSuche doppel;
    @InjectMocks private BelegkostenZuordnung zuordnung;

    @BeforeEach
    void beleg() {
        Beleg beleg = new Beleg();
        beleg.setId(1L);
        beleg.setBetragNetto(new BigDecimal("100.00"));
        lenient().when(belege.findByIdZumAendern(1L)).thenReturn(Optional.of(beleg));
        lenient().when(belege.findById(1L)).thenReturn(Optional.of(beleg));
        when(dokumente.findByBelegId(1L)).thenReturn(Optional.empty());
        lenient().when(kostenstellen.findById(anyLong())).thenReturn(Optional.of(new Kostenstelle()));
    }

    @Test
    void meldungenHabenEchteUmlaute() {
        meldet("Summe der Prozent-Anteile darf 100% nicht überschreiten", anteil("60", null), anteil("60", null));
        meldet("Summe der Beträge darf den Belegbetrag nicht überschreiten", anteil(null, "120"));
        meldet("Betrag muss größer als 0 sein", anteil(null, "0"));
        ProjektAnteil projekt = anteil("100", null);
        projekt.projektId = 5L;
        meldet("Belege ohne E-Mail-Import können nur Kostenstellen zugeordnet werden", projekt);
    }

    private void meldet(String text, ProjektAnteil... anteile) {
        assertThatThrownBy(() -> zuordnung.ordneZu(1L, List.of(anteile), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(text);
    }

    private static ProjektAnteil anteil(String prozent, String betrag) {
        ProjektAnteil a = new ProjektAnteil();
        a.kostenstelleId = 3L;
        a.prozentanteil = prozent == null ? null : new BigDecimal(prozent);
        a.betrag = betrag == null ? null : new BigDecimal(betrag);
        return a;
    }
}
