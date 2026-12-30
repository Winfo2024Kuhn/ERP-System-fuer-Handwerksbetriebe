package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.fassung.Fassungen.Beleg;
import org.example.kalkulationsprogramm.service.fassung.Fassungen.Nachfolger;
import org.junit.jupiter.api.Test;

class FassungenTest {

    private static final LocalDate TAG = LocalDate.of(2026, 10, 1);

    private static Beleg ab(long id, String nummer, LocalDate datum) {
        return new Beleg(id, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, nummer, datum);
    }

    @Test
    void gleicheNummerNeuesterGilt() {
        var kette = List.of(ab(1, "AB 1184", TAG), ab(2, "ab1184", TAG.plusDays(3)), ab(3, "AB 1184", TAG.plusDays(1)));

        var nachfolger = Fassungen.nachfolger(kette, Map.of());

        assertThat(nachfolger).containsOnly(Map.entry(1L, new Nachfolger(3L, false)),
                Map.entry(3L, new Nachfolger(2L, false)));
        assertThat(Fassungen.geltende(1L, nachfolger)).isEqualTo(2L);
    }

    @Test
    void ohneDatumEntscheidetDieHoehereId() {
        var kette = List.of(ab(7, "1184", null), ab(5, "1184", TAG.plusDays(9)), ab(6, "1184", TAG));

        assertThat(Fassungen.nachfolger(kette, Map.of())).containsOnly(Map.entry(5L, new Nachfolger(6L, false)),
                Map.entry(6L, new Nachfolger(7L, false)));
    }

    @Test
    void bestaetigteErsetzungInDerKette() {
        var kette = List.of(ab(1, "1184", TAG), ab(2, "1201", TAG), ab(3, "1215", TAG));

        var nachfolger = Fassungen.nachfolger(kette, Map.of(1L, 2L, 2L, 3L));

        assertThat(nachfolger).containsOnly(Map.entry(1L, new Nachfolger(2L, true)),
                Map.entry(2L, new Nachfolger(3L, true)));
        assertThat(Fassungen.geltende(1L, nachfolger)).isEqualTo(3L);
    }

    @Test
    void ersetzungDurchBelegAusserhalbDerKetteZaehltNicht() {
        assertThat(Fassungen.nachfolger(List.of(ab(1, "1184", TAG)), Map.of(1L, 2L))).isEmpty();
    }

    @Test
    void verschiedeneNummernUndArtenBleibenNebeneinander() {
        var kette = List.of(ab(1, "1184", TAG), ab(2, "1201", TAG), ab(3, " ", TAG), ab(4, null, TAG),
                new Beleg(5L, LieferantDokumentTyp.ANGEBOT, "1184", TAG),
                new Beleg(6L, LieferantDokumentTyp.LIEFERSCHEIN, "1300", TAG),
                new Beleg(7L, LieferantDokumentTyp.LIEFERSCHEIN, "1300", TAG));

        assertThat(Fassungen.nachfolger(kette, Map.of())).isEmpty();
    }

    @Test
    void bestaetigungGehtVorGleicherNummerUndErgibtNieEinenKreis() {
        // 2 ist die neuere Fassung von 1, aber jemand hat festgelegt: 1 ersetzt 2.
        var kette = List.of(ab(1, "1184", TAG), ab(2, "1184", TAG.plusDays(1)));

        var nachfolger = Fassungen.nachfolger(kette, Map.of(2L, 1L));

        assertThat(nachfolger).containsOnly(Map.entry(2L, new Nachfolger(1L, true)));
        assertThat(Fassungen.geltende(2L, nachfolger)).isEqualTo(1L);
    }

    @Test
    void bestaetigteErsetzungZaehltNurBeiGleicherArt() {
        // Nach dem Bestätigen auf „Angebot“ umgestellt
        var kette = List.of(ab(1, "1184", TAG), new Beleg(2L, LieferantDokumentTyp.ANGEBOT, "1201", TAG));

        assertThat(Fassungen.nachfolger(kette, Map.of(1L, 2L))).isEmpty();
    }

    @Test
    void ersetzteFassungZaehltBeiGleicherNummerNichtMehrMit() {
        var kette = List.of(ab(1, "1184", TAG), ab(2, "1184", TAG.plusDays(1)), ab(3, "1184", TAG.plusDays(2)));

        assertThat(Fassungen.nachfolger(kette, Map.of(2L, 1L))).containsOnly(Map.entry(2L, new Nachfolger(1L, true)),
                Map.entry(1L, new Nachfolger(3L, false)));
    }
}
