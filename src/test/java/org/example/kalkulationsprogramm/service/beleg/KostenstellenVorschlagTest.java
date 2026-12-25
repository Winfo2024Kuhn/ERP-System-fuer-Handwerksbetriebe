package org.example.kalkulationsprogramm.service.beleg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.KostenstellenHaeufigkeit;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.junit.jupiter.api.Test;

class KostenstellenVorschlagTest {

    private final KostenstelleRepository kostenstellen = mock(KostenstelleRepository.class);
    private final BelegRepository belege = mock(BelegRepository.class);
    private final BelegKostenstellenAnteilRepository belegAnteile = mock(BelegKostenstellenAnteilRepository.class);
    private final LieferantDokumentProjektAnteilRepository dokumentAnteile =
            mock(LieferantDokumentProjektAnteilRepository.class);
    private final KostenstellenVorschlag vorschlag =
            new KostenstellenVorschlag(kostenstellen, belege, belegAnteile, dokumentAnteile);

    @Test
    void kiVorLieferantVorHistorie_undDreiAbfragenFuerDieGanzeSeite() {
        Kostenstelle ki = kostenstelle(1L, "Fuhrpark", true);
        Lieferanten mitStandard = lieferant(10L, kostenstelle(2L, "Werkstatt", true));
        Lieferanten ohne = lieferant(11L, null);
        Beleg a = beleg(1L, mitStandard, 1L);
        Beleg b = beleg(2L, mitStandard, null);
        Beleg c = beleg(3L, ohne, null);
        Beleg d = beleg(4L, ohne, null);
        when(kostenstellen.findAllById(Set.of(1L))).thenReturn(List.of(ki));
        when(dokumentAnteile.zaehleKostenstellenJeLieferant(any(), any())).thenReturn(List.of(
                haeufig(11L, 3L, "Lager", 2, LocalDate.of(2026, 1, 1))));
        when(belege.zaehleKostenstellenJeLieferant(any(), any())).thenReturn(List.of(
                haeufig(11L, 4L, "Büro", 3, LocalDate.of(2026, 5, 1))));
        when(belegAnteile.zaehleKostenstellenJeLieferant(any(), any())).thenReturn(List.of(
                haeufig(11L, 3L, "Lager", 2, LocalDate.of(2026, 2, 1))));

        var ergebnis = vorschlag.fuer(List.of(a, b, c, d));

        assertThat(ergebnis.get(1L)).satisfies(v -> {
            assertThat(v.getId()).isEqualTo(1L);
            assertThat(v.getQuelle()).isEqualTo("KI");
        });
        assertThat(ergebnis.get(2L).getQuelle()).isEqualTo("LIEFERANT_STANDARD");
        // Lager zählt 2 am Dokument + 2 am Beleg und schlägt Büro mit 3.
        assertThat(ergebnis.get(3L).getBezeichnung()).isEqualTo("Lager");
        assertThat(ergebnis.get(3L).getBegruendung()).contains("4-mal");
        assertThat(ergebnis.get(4L).getQuelle()).isEqualTo("HISTORIE");
        verify(belege, times(1)).zaehleKostenstellenJeLieferant(any(), any());
        verify(dokumentAnteile, times(1)).zaehleKostenstellenJeLieferant(any(), any());
        verify(kostenstellen, never()).findById(anyLong());
    }

    @Test
    void stillgelegteKostenstelleWirdNichtVorgeschlagen() {
        when(kostenstellen.findAllById(Set.of(1L))).thenReturn(List.of(kostenstelle(1L, "Alt", false)));

        assertThat(vorschlag.fuer(beleg(1L, lieferant(10L, kostenstelle(2L, "Auch alt", false)), 1L))).isNull();
    }

    @Test
    void ohneLieferantUndOhneKi_keinVorschlagUndKeineAbfrage() {
        assertThat(vorschlag.fuer(beleg(1L, null, null))).isNull();
        assertThat(vorschlag.fuer(List.<Beleg>of())).isEmpty();

        verifyNoInteractions(kostenstellen, belege, belegAnteile, dokumentAnteile);
    }

    private static KostenstellenHaeufigkeit haeufig(Long lieferant, Long id, String name, long anzahl, LocalDate am) {
        return new KostenstellenHaeufigkeit(lieferant, id, name, anzahl, am);
    }

    private static Kostenstelle kostenstelle(Long id, String name, boolean aktiv) {
        Kostenstelle k = new Kostenstelle();
        k.setId(id);
        k.setBezeichnung(name);
        k.setAktiv(aktiv);
        return k;
    }

    private static Lieferanten lieferant(Long id, Kostenstelle standard) {
        Lieferanten l = new Lieferanten();
        l.setId(id);
        l.setLieferantenname("Muster GmbH");
        l.setStandardKostenstelle(standard);
        return l;
    }

    private static Beleg beleg(Long id, Lieferanten lieferant, Long kiKostenstelle) {
        Beleg b = new Beleg();
        b.setId(id);
        b.setLieferant(lieferant);
        b.setKiVorgeschlagenerKostenstelleId(kiKostenstelle);
        return b;
    }
}
