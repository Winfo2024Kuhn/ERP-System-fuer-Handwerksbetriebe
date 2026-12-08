package org.example.kalkulationsprogramm.service.zeitbuchung;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.junit.jupiter.api.Test;

/**
 * Schreibt die Projekt-Zeitauswertung fest, wie sie bis Issue #451 im Controller stand:
 * Filter, Gruppierung nach Arbeitsgang, Minutensummen, Sortierung. Dummy-Daten: Max Mustermann.
 */
class ProjektZeitauswertungTest {

    private final Projekt projekt = projekt();

    private static Projekt projekt() {
        Projekt p = new Projekt();
        p.setId(5L);
        p.setBauvorhaben("Geländer Musterstraße");
        p.setAuftragsnummer("A-2026-001");
        return p;
    }

    private static Mitarbeiter mitarbeiter(long id) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        return m;
    }

    private Zeitbuchung buchung(long mitarbeiterId, String arbeitsgang, LocalDateTime start, LocalDateTime ende) {
        Zeitbuchung b = new Zeitbuchung();
        b.setProjekt(projekt);
        b.setMitarbeiter(mitarbeiter(mitarbeiterId));
        if (arbeitsgang != null) {
            Arbeitsgang ag = new Arbeitsgang();
            ag.setBeschreibung(arbeitsgang);
            ArbeitsgangStundensatz satz = new ArbeitsgangStundensatz();
            satz.setArbeitsgang(ag);
            b.setArbeitsgangStundensatz(satz);
        }
        b.setStartZeit(start);
        b.setEndeZeit(ende);
        return b;
    }

    private static LocalDateTime am(int tag, int stunde, int minute) {
        return LocalDateTime.of(2026, 9, tag, stunde, minute);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> taetigkeiten(Map<String, Object> ergebnis) {
        return (List<Map<String, Object>>) ergebnis.get("taetigkeiten");
    }

    @Test
    void gruppiertNachArbeitsgangUndSortiertNachStundenAbsteigend() {
        List<Zeitbuchung> buchungen = List.of(
                buchung(1, "Montage", am(2, 7, 0), am(2, 8, 0)),
                buchung(1, "Schweißen", am(1, 7, 0), am(1, 10, 10)),
                buchung(1, null, am(1, 12, 0), am(1, 12, 20)),
                buchung(1, "Montage", am(1, 7, 0), am(1, 7, 10)));

        Map<String, Object> ergebnis = ProjektZeitauswertung.auswerten(5L, buchungen, null, null, null);

        assertThat(ergebnis.keySet()).containsExactly("projektId", "projektName", "kunde", "auftragsnummer",
                "von", "bis", "taetigkeiten", "gesamtStunden", "anzahlBuchungen");
        assertThat(ergebnis).containsEntry("projektId", 5L).containsEntry("projektName", "Geländer Musterstraße")
                .containsEntry("auftragsnummer", "A-2026-001").containsEntry("anzahlBuchungen", 4);
        assertThat(taetigkeiten(ergebnis)).extracting(t -> t.get("arbeitsgang"))
                .containsExactly("Schweißen", "Montage", "Nicht zugeordnet");
        Map<String, Object> montage = taetigkeiten(ergebnis).get(1);
        assertThat(montage.keySet()).containsExactly("arbeitsgang", "anzahlBuchungen", "gesamtMinuten",
                "gesamtStunden", "buchungen");
        assertThat(montage).containsEntry("anzahlBuchungen", 2).containsEntry("gesamtMinuten", 70L)
                .containsEntry("gesamtStunden", new BigDecimal("1.17"));
        // Innerhalb des Arbeitsgangs nach Beginn sortiert
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> einzel = (List<Map<String, Object>>) montage.get("buchungen");
        assertThat(einzel).extracting(b -> b.get("startDateTime"))
                .containsExactly("2026-09-01T07:00", "2026-09-02T07:00");
        // 3,17 + 1,17 + 0,33 (Summe der gerundeten Stunden je Arbeitsgang)
        assertThat(ergebnis).containsEntry("gesamtStunden", new BigDecimal("4.67"));
    }

    @Test
    void laufendeBuchungZaehltMitAberOhneMinuten() {
        List<Zeitbuchung> buchungen = List.of(
                buchung(1, "Montage", am(1, 7, 0), am(1, 8, 0)),
                buchung(1, "Montage", am(1, 9, 0), null));

        Map<String, Object> montage = taetigkeiten(ProjektZeitauswertung.auswerten(5L, buchungen, null, null, null)).get(0);

        assertThat(montage).containsEntry("anzahlBuchungen", 2).containsEntry("gesamtMinuten", 60L)
                .containsEntry("gesamtStunden", new BigDecimal("1.00"));
    }

    @Test
    void filtertNachMitarbeiterUndZeitraumEinschliesslich() {
        Zeitbuchung vorher = buchung(1, "Montage", am(1, 7, 0), am(1, 8, 0));
        Zeitbuchung amVon = buchung(1, "Montage", am(2, 7, 0), am(2, 8, 0));
        Zeitbuchung amBis = buchung(1, "Montage", am(3, 7, 0), am(3, 8, 0));
        Zeitbuchung nachher = buchung(1, "Montage", am(4, 7, 0), am(4, 8, 0));
        Zeitbuchung andererMitarbeiter = buchung(2, "Montage", am(2, 7, 0), am(2, 8, 0));
        Zeitbuchung ohneBeginn = buchung(1, "Montage", null, null);

        Map<String, Object> ergebnis = ProjektZeitauswertung.auswerten(5L,
                List.of(vorher, amVon, amBis, nachher, andererMitarbeiter, ohneBeginn),
                LocalDate.of(2026, 9, 2), LocalDate.of(2026, 9, 3), 1L);

        assertThat(ergebnis).containsEntry("anzahlBuchungen", 2)
                .containsEntry("von", LocalDate.of(2026, 9, 2)).containsEntry("bis", LocalDate.of(2026, 9, 3))
                .containsEntry("gesamtStunden", new BigDecimal("2.00"));
    }

    @Test
    void ohneZeitraumZaehltAuchBuchungenOhneBeginn() {
        Zeitbuchung ohneBeginn = buchung(1, "Montage", null, null);

        Map<String, Object> ergebnis = ProjektZeitauswertung.auswerten(5L, List.of(ohneBeginn), null, null, null);

        assertThat(ergebnis).containsEntry("anzahlBuchungen", 1);
    }

    @Test
    void ohneBuchungenKeineProjektangaben() {
        Map<String, Object> ergebnis = ProjektZeitauswertung.auswerten(5L, List.of(), null, null, 1L);

        assertThat(ergebnis).doesNotContainKeys("projektName", "kunde", "auftragsnummer")
                .containsEntry("projektId", 5L).containsEntry("gesamtStunden", BigDecimal.ZERO)
                .containsEntry("anzahlBuchungen", 0);
        assertThat(taetigkeiten(ergebnis)).isEmpty();
    }
}
