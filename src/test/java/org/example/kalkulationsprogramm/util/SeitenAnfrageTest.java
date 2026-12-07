package org.example.kalkulationsprogramm.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class SeitenAnfrageTest {

    private static final Sort NACH_DATUM = Sort.by(Sort.Order.desc("zeitpunkt"), Sort.Order.desc("id"));

    @Test
    @DisplayName("Normale Werte bleiben, Sortierung wird übernommen")
    void normaleWerte() {
        Pageable p = SeitenAnfrage.von(2, 25, 100, NACH_DATUM);
        assertThat(p.getPageNumber()).isEqualTo(2);
        assertThat(p.getPageSize()).isEqualTo(25);
        assertThat(p.getSort()).isEqualTo(NACH_DATUM);
    }

    @Test
    @DisplayName("Negative Seite wird 0")
    void negativeSeite() {
        assertThat(SeitenAnfrage.von(-1, 25, 100, Sort.unsorted()).getPageNumber()).isZero();
        assertThat(SeitenAnfrage.von(Integer.MIN_VALUE, 25, 100, Sort.unsorted()).getPageNumber()).isZero();
    }

    @Test
    @DisplayName("Größe 0 oder negativ wird 1")
    void kleineGroesse() {
        assertThat(SeitenAnfrage.von(0, 0, 100, Sort.unsorted()).getPageSize()).isEqualTo(1);
        assertThat(SeitenAnfrage.von(0, -5, 100, Sort.unsorted()).getPageSize()).isEqualTo(1);
        assertThat(SeitenAnfrage.von(0, Integer.MIN_VALUE, 100, Sort.unsorted()).getPageSize()).isEqualTo(1);
    }

    @Test
    @DisplayName("Zu große Seiten werden auf den Höchstwert begrenzt")
    void grosseGroesse() {
        assertThat(SeitenAnfrage.von(0, 100_000, 100, Sort.unsorted()).getPageSize()).isEqualTo(100);
        assertThat(SeitenAnfrage.von(0, Integer.MAX_VALUE, 50, Sort.unsorted()).getPageSize()).isEqualTo(50);
    }

    @Test
    @DisplayName("Extrem hohe Seitenzahl: Versatz bleibt im int-Bereich (Hibernate), Seite ist dann einfach leer")
    void extremeSeite() {
        Pageable p = SeitenAnfrage.von(Integer.MAX_VALUE, SeitenAnfrage.MAX_GROESSE, SeitenAnfrage.MAX_GROESSE, Sort.unsorted());
        assertThat(p.getOffset()).isLessThanOrEqualTo(Integer.MAX_VALUE);
        assertThat(p.getPageNumber()).isEqualTo(Integer.MAX_VALUE / 100);

        Pageable eins = SeitenAnfrage.von(Integer.MAX_VALUE, 1, SeitenAnfrage.MAX_GROESSE, Sort.unsorted());
        assertThat(eins.getOffset()).isLessThanOrEqualTo(Integer.MAX_VALUE);
        assertThat(SeitenAnfrage.von(1000, 50, 100, Sort.unsorted()).getPageNumber()).isEqualTo(1000);
    }

    @Test
    @DisplayName("Ohne Sortierung (null) gilt unsortiert, Standard-Höchstwert ist 100")
    void ohneSortierung() {
        assertThat(SeitenAnfrage.von(0, 10, 100, null).getSort().isSorted()).isFalse();
        assertThat(SeitenAnfrage.MAX_GROESSE).isEqualTo(100);
    }
}
