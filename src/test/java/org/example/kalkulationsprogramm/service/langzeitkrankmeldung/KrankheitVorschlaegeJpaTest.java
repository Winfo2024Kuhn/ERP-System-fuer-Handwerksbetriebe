package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.KrankheitVorschlagDto;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Vorschlag „seit vier Wochen krank“: 28 Kalendertage am Stück, freie Tage unterbrechen nicht. */
public class KrankheitVorschlaegeJpaTest extends LangeKrankheitTestbasis {

    /** Dienstag, 17.11.2026: Tag 28 ist Montag, der 14.12.2026 (heute). */
    private static final LocalDate TAG_1 = HEUTE.minusDays(27);

    @Autowired KrankheitVorschlaege vorschlaege;

    private void krankGebucht(Mitarbeiter wer, LocalDate von, LocalDate bis, Predicate<LocalDate> ausser) {
        for (LocalDate tag : werktage(von, bis)) {
            if (ausser.test(tag)) continue;
            Abwesenheit a = new Abwesenheit();
            a.setMitarbeiter(em.find(Mitarbeiter.class, wer.getId()));
            a.setTyp(AbwesenheitsTyp.KRANKHEIT);
            a.setDatum(tag);
            a.setStunden(new BigDecimal("8.00"));
            em.persist(a);
        }
        neuLaden();
    }

    private void krankGebucht(LocalDate von, LocalDate bis) {
        krankGebucht(max, von, bis, t -> false);
    }

    @Test
    @DisplayName("Ab 28 Tagen, mit 27 noch nicht; Wochenenden und Feiertage zählen mit; längste zuerst")
    void abVierWochen() {
        LocalDate feiertag = LocalDate.of(2026, 11, 25);
        feiertag(feiertag);
        krankGebucht(max, TAG_1, HEUTE, feiertag::equals);
        Mitarbeiter erika = mitarbeiter("Erika");
        krankGebucht(erika, TAG_1.minusDays(1), HEUTE, feiertag::equals);
        krankGebucht(mitarbeiter("Paul"), TAG_1.plusDays(1), HEUTE, feiertag::equals);

        assertThat(vorschlaege.liste()).containsExactly(
                new KrankheitVorschlagDto(erika.getId(), "Erika Mustermann", TAG_1.minusDays(1), 29),
                new KrankheitVorschlagDto(max.getId(), "Max Mustermann", TAG_1, 28));
    }

    @Test
    @DisplayName("Ein Arbeitstag ohne Krankheit mittendrin unterbricht, ein halber Feiertag nicht")
    void unterbrochen() {
        LocalDate halb = LocalDate.of(2026, 11, 25);
        Feiertag feiertag = new Feiertag();
        feiertag.setDatum(halb);
        feiertag.setHalbTag(true);
        given(feiertage.getFeiertageZwischen(any(), any())).willReturn(List.of(feiertag));
        Set<LocalDate> ohne = Set.of(LocalDate.of(2026, 11, 10), halb);
        krankGebucht(max, BEGINN, HEUTE, ohne::contains);

        assertThat(vorschlaege.liste()).singleElement().extracting(KrankheitVorschlagDto::beginn).isEqualTo(LocalDate.of(2026, 11, 11));
    }

    @Test
    @DisplayName("Die letzten Tage sind noch nicht eingetragen: Der Vorschlag bleibt bis zu 7 Kalendertage, die Dauer läuft bis heute")
    void nochNichtEingetragen() {
        LocalDate letzter = HEUTE.minusDays(3);
        krankGebucht(BEGINN, letzter);

        assertThat(vorschlaege.liste()).containsExactly(new KrankheitVorschlagDto(max.getId(), "Max Mustermann", BEGINN, 43));
        StellbareUhr.stelleAuf(letzter.plusDays(7));
        assertThat(vorschlaege.liste()).hasSize(1);
        StellbareUhr.stelleAuf(letzter.plusDays(8));
        assertThat(vorschlaege.liste()).isEmpty();
    }

    @Test
    @DisplayName("Wer seit dem letzten Krankheitstag gestempelt oder eine andere Abwesenheit hat, ist wieder da")
    void wiederDa() {
        krankGebucht(BEGINN, HEUTE.minusDays(4));
        gestempelt(HEUTE.minusDays(4), "1.00");
        neuLaden();
        assertThat(vorschlaege.liste()).as("am letzten Krankheitstag selbst gestempelt").hasSize(1);

        abwesenheiten.bucheAbwesenheit(max.getId(), HEUTE, AbwesenheitsTyp.FORTBILDUNG, false);
        neuLaden();
        assertThat(vorschlaege.liste()).isEmpty();
        abwesenheiten.loescheAbwesenheit(tag(HEUTE).getId());
        neuLaden();
        assertThat(vorschlaege.liste()).hasSize(1);
        gestempelt(HEUTE.minusDays(3), "8.00");
        neuLaden();
        assertThat(vorschlaege.liste()).isEmpty();
    }

    @Test
    @DisplayName("28 Tage zählen vom Beginn bis zum letzten Krankheitstag, nicht bis heute")
    void dauerBisZumLetztenKrankheitstag() {
        krankGebucht(TAG_1, HEUTE.minusDays(3));
        assertThat(vorschlaege.liste()).isEmpty();
    }

    @Test
    @DisplayName("Glocke alle 60 Sekunden: ohne Verdachtsfall eine Abfrage, sonst gleich viele für einen wie für drei")
    void abfragenBleibenGleich() {
        krankGebucht(HEUTE.minusDays(10), HEUTE);
        assertThat(abfragen(0)).isEqualTo(1);

        krankGebucht(mitarbeiter("Erika"), BEGINN, HEUTE, t -> false);
        long einer = abfragen(1);
        krankGebucht(mitarbeiter("Paul"), BEGINN, HEUTE, t -> false);
        krankGebucht(mitarbeiter("Lisa"), BEGINN, HEUTE, t -> false);
        assertThat(abfragen(3)).isEqualTo(einer);
    }

    private long abfragen(int erwartet) {
        neuLaden();
        Statistics s = em.getEntityManager().getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        s.setStatisticsEnabled(true);
        s.clear();
        assertThat(vorschlaege.liste()).hasSize(erwartet);
        return s.getPrepareStatementCount();
    }

    @Test
    @DisplayName("Mit laufender Meldung kein Vorschlag; nach einer beendeten zählt nur die Zeit danach; Ausgeschiedene nie")
    void mitMeldung() {
        krankGebucht(BEGINN, HEUTE);
        Long id = krankSeit(BEGINN);
        neuLaden();
        assertThat(vorschlaege.liste()).isEmpty();
        krankmeldungen.beenden(id, BEGINN.plusDays(10));
        neuLaden();
        assertThat(vorschlaege.liste()).extracting(KrankheitVorschlagDto::beginn).containsExactly(BEGINN.plusDays(11));
        krankmeldungen.wiederEroeffnen(id);
        neuLaden();
        krankmeldungen.abbrechen(id);
        neuLaden();
        assertThat(vorschlaege.liste()).extracting(KrankheitVorschlagDto::beginn).containsExactly(BEGINN);

        em.find(Mitarbeiter.class, max.getId()).setAktiv(false);
        neuLaden();
        assertThat(vorschlaege.liste()).isEmpty();
    }
}
