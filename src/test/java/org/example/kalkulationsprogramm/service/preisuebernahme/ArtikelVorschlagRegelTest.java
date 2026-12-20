package org.example.kalkulationsprogramm.service.preisuebernahme;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.example.kalkulationsprogramm.service.preisuebernahme.ArtikelVorschlagRegel.Kandidat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ArtikelVorschlagRegelTest {

    private static final List<Kandidat> STAHL = List.of(
            new Kandidat(1L, "Flachstahl 50x5 S235JR"),
            new Kandidat(2L, "Flachstahl 60x5 S235JR"),
            new Kandidat(3L, "Rundrohr 33,7x2,6 S235"),
            new Kandidat(4L, null));

    @Test
    @DisplayName("Bezeichnung mit Abmessung und Werkstoff findet den einen passenden Artikel")
    void eindeutigerTreffer() {
        assertThat(ArtikelVorschlagRegel.besterTreffer("FLACHSTAHL warmgewalzt", "50x5", "S235JR+AR", STAHL))
                .contains(1L);
        assertThat(ArtikelVorschlagRegel.besterTreffer("Flachstahl 50 x 5 S235JR", null, null, STAHL))
                .contains(1L);
    }

    @Test
    @DisplayName("Zwei gleich gute Artikel → kein Vorschlag")
    void mehrdeutig() {
        List<Kandidat> doppelt = List.of(new Kandidat(1L, "Flachstahl 50x5"), new Kandidat(2L, "Flachstahl 50x5 blank"));
        assertThat(ArtikelVorschlagRegel.besterTreffer("Flachstahl 50x5", null, null, doppelt)).isEmpty();
    }

    @Test
    @DisplayName("Zu wenig Übereinstimmung, leere Eingaben oder keine Kandidaten → kein Vorschlag")
    void zuSchwach() {
        assertThat(ArtikelVorschlagRegel.besterTreffer("Sechskantschraube M8x40", null, null, STAHL)).isEmpty();
        assertThat(ArtikelVorschlagRegel.besterTreffer("Flachstahl", null, null, STAHL)).isEmpty();
        assertThat(ArtikelVorschlagRegel.besterTreffer(null, null, null, STAHL)).isEmpty();
        assertThat(ArtikelVorschlagRegel.besterTreffer("Flachstahl 50x5", null, null, List.of())).isEmpty();
    }

    @Test
    @DisplayName("Umlaute und Schreibweisen zählen gleich (Würth = Wuerth)")
    void normalisierung() {
        List<Kandidat> kandidaten = List.of(new Kandidat(7L, "Gewindestange DIN 976 M12 verzinkt Würth"),
                new Kandidat(8L, "Sechskantmutter M12"));
        assertThat(ArtikelVorschlagRegel.besterTreffer("GEWINDESTANGE M12 VERZINKT WUERTH", null, null, kandidaten))
                .contains(7L);
    }
}
