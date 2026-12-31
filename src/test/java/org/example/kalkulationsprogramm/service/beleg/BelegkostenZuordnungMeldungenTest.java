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
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Die Meldungen von „Kosten zuordnen“ stehen genau so im Fenster, deshalb mit echten Umlauten. */
@ExtendWith(MockitoExtension.class)
class BelegkostenZuordnungMeldungenTest {

    @Mock private BelegRepository belege;
    @Mock private KostenstelleRepository kostenstellen;
    @Mock private LieferantDokumentRepository dokumente;
    @Mock private DoppelSuche doppel;
    @Mock private org.example.kalkulationsprogramm.repository.ProjektRepository projekte;
    private BelegkostenZuordnung zuordnung;

    @BeforeEach
    void beleg() {
        zuordnung = new BelegkostenZuordnung(belege, null, new BelegAnteilWunsch(projekte, kostenstellen), dokumente,
                doppel, null, null);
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
        meldet("Zusammen dürfen es höchstens 100 % sein.", anteil("60", null),
                andere(anteil("60", null)));
        meldet("Zusammen darf es nicht mehr sein als der Belegbetrag.", anteil(null, "120"));
        meldet("Betrag muss größer als 0 sein", anteil(null, "0"));
        ProjektAnteil projekt = anteil("100", null);
        projekt.projektId = 5L;
        meldet("Wähl je Anteil entweder ein Projekt oder eine Kostenstelle.", projekt);
    }

    @Test
    void dasselbeZielZweimal_wirdGenannt() {
        Kostenstelle fuhrpark = new Kostenstelle();
        fuhrpark.setBezeichnung("Fuhrpark");
        when(kostenstellen.findById(3L)).thenReturn(Optional.of(fuhrpark));
        meldet("„Fuhrpark“ steht zweimal in der Liste. Fass die Anteile zusammen.", anteil("60", null),
                anteil("40", null));

        Projekt gelaender = new Projekt();
        gelaender.setBauvorhaben("Muster-Geländer");
        when(projekte.findById(5L)).thenReturn(Optional.of(gelaender));
        meldet("„Muster-Geländer“ steht zweimal in der Liste. Fass die Anteile zusammen.", amProjekt("60"),
                amProjekt("40"));
    }

    private static ProjektAnteil amProjekt(String prozent) {
        ProjektAnteil a = anteil(prozent, null);
        a.kostenstelleId = null;
        a.projektId = 5L;
        return a;
    }

    private void meldet(String text, ProjektAnteil... anteile) {
        assertThatThrownBy(() -> zuordnung.ordneZu(1L, List.of(anteile), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(text);
    }

    private static ProjektAnteil andere(ProjektAnteil anteil) {
        anteil.kostenstelleId = 4L;
        return anteil;
    }

    private static ProjektAnteil anteil(String prozent, String betrag) {
        ProjektAnteil a = new ProjektAnteil();
        a.kostenstelleId = 3L;
        a.prozentanteil = prozent == null ? null : new BigDecimal(prozent);
        a.betrag = betrag == null ? null : new BigDecimal(betrag);
        return a;
    }
}
