package org.example.kalkulationsprogramm.service.teamkalender;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.service.teamkalender.AbwesenheitsBloecke.Block;
import org.example.kalkulationsprogramm.service.teamkalender.AbwesenheitsBloecke.Tag;
import org.junit.jupiter.api.Test;

/**
 * Zusammenhängende Abwesenheiten im Team-Kalender: ein Balken je Block.
 * Dezember 2026: Mo 7., Di 8., Mi 9., Do 10., Fr 11., Sa 12., So 13., Mo 14.
 */
class AbwesenheitsBloeckeTest {

    private static final long MAX = 1L;
    private static final long ERIKA = 2L;

    private static LocalDate dez(int tag) {
        return LocalDate.of(2026, 12, tag);
    }

    private static Predicate<LocalDate> werktageOhne(LocalDate... feiertage) {
        Set<LocalDate> frei = Set.of(feiertage);
        return d -> d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY
                && !frei.contains(d);
    }

    private static Tag tag(long id, long mitarbeiterId, LocalDate datum, String typ) {
        return new Tag(id, mitarbeiterId, datum, typ, null, null, null);
    }

    @Test
    void antragLiefertVonUndBisDesAntrags_undZaehltSeineTage() {
        LocalDate von = dez(22);
        LocalDate bis = LocalDate.of(2027, 1, 2);
        List<Tag> tage = List.of(
                new Tag(1, MAX, dez(22), "URLAUB", 5L, von, bis),
                new Tag(2, MAX, dez(23), "URLAUB", 5L, von, bis),
                new Tag(3, MAX, dez(28), "URLAUB", 5L, von, bis));

        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage, werktageOhne());

        assertThat(bloecke.get(1L)).isEqualTo(new Block(von, bis, 3));
        assertThat(bloecke.get(3L)).isEqualTo(new Block(von, bis, 3));
    }

    @Test
    void folgetageUeberDasWochenende_sindEinBlock() {
        List<Tag> tage = List.of(
                tag(1, MAX, dez(10), "URLAUB"),
                tag(2, MAX, dez(11), "URLAUB"),
                tag(3, MAX, dez(14), "URLAUB"));

        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage, werktageOhne());

        Block erwartet = new Block(dez(10), dez(14), 3);
        assertThat(bloecke).containsEntry(1L, erwartet).containsEntry(2L, erwartet).containsEntry(3L, erwartet);
    }

    @Test
    void feiertagInDerMitte_unterbrichtNicht() {
        List<Tag> tage = List.of(
                tag(1, MAX, dez(7), "FORTBILDUNG"),
                tag(2, MAX, dez(9), "FORTBILDUNG"));

        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage, werktageOhne(dez(8)));

        assertThat(bloecke.get(1L)).isEqualTo(new Block(dez(7), dez(9), 2));
        assertThat(bloecke.get(2L)).isEqualTo(new Block(dez(7), dez(9), 2));
    }

    @Test
    void fehlenderWerktag_trenntZweiBloecke() {
        List<Tag> tage = List.of(
                tag(1, MAX, dez(7), "URLAUB"),
                tag(2, MAX, dez(9), "URLAUB"),
                tag(3, MAX, dez(10), "URLAUB"));

        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage, werktageOhne());

        assertThat(bloecke.get(1L)).isEqualTo(new Block(dez(7), dez(7), 1));
        assertThat(bloecke.get(2L)).isEqualTo(new Block(dez(9), dez(10), 2));
        assertThat(bloecke.get(3L)).isEqualTo(new Block(dez(9), dez(10), 2));
    }

    @Test
    void typwechsel_trennt() {
        List<Tag> tage = List.of(
                tag(1, MAX, dez(7), "URLAUB"),
                tag(2, MAX, dez(8), "ABWESEND"),
                tag(3, MAX, dez(9), "ABWESEND"));

        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage, werktageOhne());

        assertThat(bloecke.get(1L)).isEqualTo(new Block(dez(7), dez(7), 1));
        assertThat(bloecke.get(2L)).isEqualTo(new Block(dez(8), dez(9), 2));
    }

    @Test
    void anderePerson_trennt_undTageOhneAntragVerschmelzenNichtMitAntragstagen() {
        LocalDate antragBis = dez(8);
        List<Tag> tage = List.of(
                tag(1, MAX, dez(7), "URLAUB"),
                tag(2, ERIKA, dez(8), "URLAUB"),
                new Tag(3, MAX, dez(8), "URLAUB", 9L, dez(8), antragBis),
                tag(4, MAX, dez(9), "URLAUB"));

        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage, werktageOhne());

        assertThat(bloecke.get(2L)).isEqualTo(new Block(dez(8), dez(8), 1));
        assertThat(bloecke.get(3L)).isEqualTo(new Block(dez(8), antragBis, 1));
        // Der 8. gehört zum Antrag, nicht zu den losen Tagen: Ihnen fehlt dieser Werktag – zwei Blöcke.
        assertThat(bloecke.get(1L)).isEqualTo(new Block(dez(7), dez(7), 1));
        assertThat(bloecke.get(4L)).isEqualTo(new Block(dez(9), dez(9), 1));
    }

    @Test
    void wochenendtagAlsAbwesenheit_gehoertZumBlock() {
        List<Tag> tage = List.of(
                tag(1, MAX, dez(11), "URLAUB"),
                tag(2, MAX, dez(12), "URLAUB"),
                tag(3, MAX, dez(14), "URLAUB"));

        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage, werktageOhne());

        assertThat(bloecke.get(2L)).isEqualTo(new Block(dez(11), dez(14), 3));
    }

    @Test
    void tageOhneMitarbeiter_werdenNichtUeberPersonenVerschmolzen() {
        List<Tag> tage = List.of(
                new Tag(1, null, dez(7), "URLAUB", null, null, null),
                new Tag(2, null, dez(8), "URLAUB", null, null, null));

        Map<Long, Block> bloecke = AbwesenheitsBloecke.bilde(tage, werktageOhne());

        assertThat(bloecke.get(1L)).isEqualTo(new Block(dez(7), dez(7), 1));
        assertThat(bloecke.get(2L)).isEqualTo(new Block(dez(8), dez(8), 1));
    }

    @Test
    void ohneTage_leer() {
        assertThat(AbwesenheitsBloecke.bilde(List.of(), werktageOhne())).isEmpty();
    }
}
