package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp.KRANKENGELD;
import static org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp.LOHNFORTZAHLUNG;
import static org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp.WIEDEREINGLIEDERUNG;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Krankheitstage, die das Programm während einer langen Krankheit selbst einträgt. */
public class KrankheitstageEintragenJpaTest extends LangeKrankheitTestbasis {

    @Autowired TagesSollService tagessoll;

    private static final String DEZEMBER_ZU = "Der Monat 12/2026 ist bereits festgeschrieben. Bitte zuerst den Monatsabschluss zurücksetzen.";

    @Test
    @DisplayName("Neu angelegt: jeder Arbeitstag ab Beginn bis heute, ohne Wochenende und Feiertag, der Phase zugeordnet")
    void rueckwirkend() {
        LocalDate feiertag = LocalDate.of(2026, 11, 18);
        feiertag(feiertag);

        Long id = krankSeit(BEGINN);

        assertThat(kalender(BEGINN.minusDays(5), HEUTE.plusDays(30)))
                .containsExactlyElementsOf(krank(BEGINN, HEUTE).stream().filter(z -> !z.startsWith(feiertag.toString())).toList());
        assertThat(tag(BEGINN).isAutomatisch()).isTrue();
        assertThat(tag(BEGINN).getLangzeitkrankmeldungPhase().getTyp()).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(tag(BEGINN).getNotiz()).isEqualTo("Automatisch eingetragen");
        assertThat(detail(id).getKrankheitstageBis()).isEqualTo(HEUTE);
        // Tag 43 ohne Folgephase: trotzdem krank, die Phase kommt beim Umstellen
        assertThat(tag(HEUTE).getLangzeitkrankmeldungPhase()).isNull();
        krankmeldungen.phaseHinzufuegen(id, KRANKENGELD, HEUTE, null, null);
        assertThat(tag(HEUTE).getLangzeitkrankmeldungPhase().getTyp()).isEqualTo(KRANKENGELD);
    }

    @Test
    @DisplayName("Stündlicher Lauf: holt Ausfalltage nach, ist wiederholbar und ändert die Version nicht")
    void planer() {
        Long id = krankSeit(BEGINN);
        Long version = meldung(id).getVersion();

        planerAm(HEUTE.plusDays(4));
        planerAm(HEUTE.plusDays(4));

        assertThat(kalender(BEGINN, HEUTE.plusDays(30))).containsExactlyElementsOf(krank(BEGINN, HEUTE.plusDays(4)));
        assertThat(meldung(id).getVersion()).isEqualTo(version);
        assertThat(meldung(id).getKrankheitstageBis()).isEqualTo(HEUTE.plusDays(4));
    }

    @Test
    @DisplayName("Von Hand gelöscht: der Lauf trägt den Tag nicht erneut ein, erst wieder Speichern durch einen Menschen")
    void vonHandGeloescht() {
        Long id = krankSeit(BEGINN);
        abwesenheiten.loescheAbwesenheit(tag(HEUTE).getId());

        planerAm(HEUTE);
        planerAm(HEUTE.plusDays(1));
        assertThat(tag(HEUTE)).isNull();
        assertThat(tag(HEUTE.plusDays(1))).isNotNull();

        neuLaden();
        krankmeldungen.aendern(id, null, null, "Reha");
        assertThat(tag(HEUTE)).isNotNull();
    }

    @Test
    @DisplayName("Früheres Ende löscht nur die automatischen Tage danach; der Rest bleibt. Zurückgenommen: alle weg")
    void beendenUndAbbrechen() {
        LocalDate vonHand = LocalDate.of(2026, 12, 10);
        abwesenheiten.bucheAbwesenheit(max.getId(), vonHand, AbwesenheitsTyp.KRANKHEIT, false);
        Long id = krankSeit(BEGINN);
        LocalDate ende = LocalDate.of(2026, 12, 4);

        neuLaden();
        krankmeldungen.beenden(id, ende);
        List<String> erwartet = new java.util.ArrayList<>(krank(BEGINN, ende));
        erwartet.add(vonHand + " KRANKHEIT 8.00");
        assertThat(kalender(BEGINN, HEUTE)).containsExactlyElementsOf(erwartet);
        assertThat(meldung(id).getKrankheitstageBis()).isEqualTo(ende);
        planerAm(HEUTE.plusDays(1));
        assertThat(kalender(BEGINN, HEUTE.plusDays(1))).containsExactlyElementsOf(erwartet);

        krankmeldungen.wiederEroeffnen(id);
        assertThat(kalender(BEGINN, HEUTE)).containsExactlyElementsOf(krank(BEGINN, HEUTE));
        neuLaden();
        krankmeldungen.abbrechen(id);
        assertThat(kalender(BEGINN, HEUTE.plusDays(1))).containsExactly(vonHand + " KRANKHEIT 8.00");
    }

    @Test
    @DisplayName("Letzter Krankheitstag liegt noch vor uns: Der Lauf trägt auch nach dem Beenden bis dahin ein, nicht weiter")
    void beendetMitKuenftigemEnde() {
        Long id = krankSeit(BEGINN);
        neuLaden();
        krankmeldungen.beenden(id, HEUTE.plusDays(2));

        assertThat(kalender(HEUTE, HEUTE.plusDays(9))).containsExactlyElementsOf(krank(HEUTE, HEUTE));
        planerAm(HEUTE.plusDays(4));
        assertThat(kalender(HEUTE, HEUTE.plusDays(9))).containsExactlyElementsOf(krank(HEUTE, HEUTE.plusDays(2)));
        assertThat(eintragen.offeneMeldungen()).isEmpty();
    }

    @Test
    @DisplayName("Wiedereingliederung: keine Krankheitstage, schon eingetragene werden gelöscht")
    void wiedereingliederung() {
        Long id = krankSeit(BEGINN);
        LocalDate stufe = LocalDate.of(2026, 12, 7);
        neuLaden();
        krankmeldungen.phaseHinzufuegen(id, WIEDEREINGLIEDERUNG, stufe, null, new BigDecimal("4.00"));

        planerAm(HEUTE.plusDays(1));

        assertThat(kalender(BEGINN, HEUTE.plusDays(1))).containsExactlyElementsOf(krank(BEGINN, stufe.minusDays(1)));
    }

    @Test
    @DisplayName("Gearbeitete Stunden: Krankheit füllt nur auf; voller Tag ohne Eintrag; später gestempelt wird nachgerechnet")
    void teilstunden() {
        gestempelt(BEGINN, "3.00");
        gestempelt(BEGINN.plusDays(1), "8.00");
        krankSeit(BEGINN);

        assertThat(tag(BEGINN).getStunden()).isEqualByComparingTo("5.00");
        assertThat(tag(BEGINN).getNotiz()).isEqualTo("Krankheit (abzgl. 3 h gearbeitet)");
        assertThat(tag(BEGINN.plusDays(1))).isNull();

        gestempelt(HEUTE, "2.50");
        planerAm(HEUTE.plusDays(1));
        assertThat(tag(HEUTE).getStunden()).isEqualByComparingTo("5.50");
    }

    @Test
    @DisplayName("Abgeschlossener Monat bleibt unverändert und steht als Hinweis im Detail, nicht in der Liste")
    void festgeschriebenerMonat() {
        festschreiben(2026, 11);

        Long id = krankSeit(BEGINN);

        assertThat(kalender(BEGINN, HEUTE)).containsExactlyElementsOf(krank(LocalDate.of(2026, 12, 1), HEUTE));
        assertThat(detail(id).getHinweise()).containsExactly("Der November 2026 ist abgeschlossen. Dort fehlen 21 Krankheitstage.");
        assertThat(krankmeldungen.toDtos(List.of(meldung(id))).getFirst().getHinweise()).isEmpty();
    }

    @Test
    @DisplayName("Früheres Ende in einem abgeschlossenen Monat: 409 mit Klartext, nichts wird geändert")
    void frueheresEndeInFestgeschriebenemMonat() {
        Long id = krankSeit(BEGINN);
        festschreiben(2026, 12);
        neuLaden();

        assertThatThrownBy(() -> krankmeldungen.beenden(id, LocalDate.of(2026, 11, 20)))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason()).isEqualTo(DEZEMBER_ZU);
                });
        em.clear();
        assertThat(tage.findByMitarbeiterIdAndDatumBetween(max.getId(), BEGINN, HEUTE)).hasSize(krank(BEGINN, HEUTE).size());
    }

    @Test
    @DisplayName("Altbestand: erst ab dem Tag der Einführung, auch beim Bearbeiten und Wieder-Öffnen")
    void altbestand() {
        Long id = krankSeit(BEGINN);
        krankmeldungen.abbrechen(id);
        Long alt = krankSeit(BEGINN);
        tage.deleteAll();
        LocalDate einfuehrung = LocalDate.of(2026, 12, 9);
        meldung(alt).setKrankheitstageAb(einfuehrung);
        krankmeldungen.findeMitPhasen(alt).setKrankheitstageBis(null);

        planerAm(HEUTE);
        assertThat(kalender(BEGINN, HEUTE)).containsExactlyElementsOf(krank(einfuehrung, HEUTE));
        krankmeldungen.beenden(alt, HEUTE);
        neuLaden();
        krankmeldungen.wiederEroeffnen(alt);
        assertThat(kalender(BEGINN, HEUTE)).containsExactlyElementsOf(krank(einfuehrung, HEUTE));
    }

    @Test
    @DisplayName("Andere Abwesenheiten bleiben, kein zweiter Eintrag am selben Tag; auf automatische Tage lässt sich nichts anderes buchen")
    void andereAbwesenheit() {
        LocalDate fortbildung = LocalDate.of(2026, 11, 5);
        abwesenheiten.bucheAbwesenheit(max.getId(), fortbildung, AbwesenheitsTyp.FORTBILDUNG, false);
        krankSeit(BEGINN);

        assertThat(kalender(fortbildung, fortbildung)).containsExactly(fortbildung + " FORTBILDUNG 8.00");
        assertThatThrownBy(() -> abwesenheiten.bucheAbwesenheit(max.getId(), HEUTE, AbwesenheitsTyp.URLAUB, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("An diesem Tag ist schon Krankheit eingetragen.");
    }

    @Test
    @DisplayName("Ohne Arbeitszeit (Geschäftsführer) wird nichts eingetragen")
    void ohneSoll() {
        Mitarbeiter chef = new Mitarbeiter();
        chef.setVorname("Erika");
        chef.setNachname("Mustermann");
        chef.setIstGeschaeftsfuehrer(true);
        em.persistAndFlush(chef);

        krankmeldungen.anlegen(chef.getId(), BEGINN, null, null);
        neuLaden();
        assertThat(tage.findByMitarbeiterIdAndDatumBetween(chef.getId(), BEGINN, HEUTE)).isEmpty();
    }

    @Test
    @DisplayName("Halber Feiertag (Heiligabend): Krankheit für die zu arbeitende Hälfte, der Tag geht auf 0 auf; ganzer bleibt aus")
    void halberFeiertag() {
        LocalDate halb = LocalDate.of(2026, 11, 4);
        LocalDate halbMitArbeit = halb.plusDays(7);
        LocalDate ganz = halb.plusDays(14);
        given(feiertage.getFeiertageZwischen(any(), any())).willAnswer(i -> Stream.of(feiertagAm(halb, true),
                feiertagAm(halbMitArbeit, true), feiertagAm(ganz, false)).filter(f -> !f.getDatum().isBefore(i.getArgument(0))
                        && !f.getDatum().isAfter(i.getArgument(1))).toList());
        gestempelt(halbMitArbeit, "1.50");

        krankSeit(BEGINN);

        assertThat(kalender(halb, halb)).containsExactly(halb + " KRANKHEIT 4.00");
        assertThat(kalender(halbMitArbeit, halbMitArbeit)).containsExactly(halbMitArbeit + " KRANKHEIT 2.50");
        assertThat(tag(ganz)).isNull();
        assertThat(tagessoll.feiertagsGutschrift(max.getId(), halb).add(tag(halb).getStunden()))
                .as("Gutschrift + Krankheit = Soll").isEqualByComparingTo(tagessoll.periodenSoll(max.getId(), halb));
    }

    private static Feiertag feiertagAm(LocalDate datum, boolean halb) {
        Feiertag f = new Feiertag();
        f.setDatum(datum);
        f.setHalbTag(halb);
        return f;
    }

    @Test
    @DisplayName("Wiedereingliederung mit Enddatum: danach kommt nichts mehr, bis das Büro die nächste Phase anlegt")
    void nachWiedereingliederung() {
        Long id = krankSeit(BEGINN);
        LocalDate stufe = LocalDate.of(2026, 12, 7);
        neuLaden();
        krankmeldungen.phaseHinzufuegen(id, WIEDEREINGLIEDERUNG, stufe, stufe.plusDays(2), new BigDecimal("4.00"));

        planerAm(HEUTE.plusDays(1));
        assertThat(kalender(BEGINN, HEUTE.plusDays(1))).containsExactlyElementsOf(krank(BEGINN, stufe.minusDays(1)));

        krankmeldungen.phaseHinzufuegen(id, KRANKENGELD, stufe.plusDays(3), null, null);
        assertThat(kalender(stufe, HEUTE.plusDays(1))).containsExactlyElementsOf(krank(stufe.plusDays(3), HEUTE.plusDays(1)));
    }

    @Test
    @DisplayName("Gespeicherte Monatssalden der betroffenen Monate gelten danach nicht mehr")
    void saldenInvalidiert() {
        Long id = krankSeit(HEUTE.minusDays(7));
        MonatsSaldo dezember = new MonatsSaldo();
        dezember.setMitarbeiter(em.find(Mitarbeiter.class, max.getId()));
        dezember.setJahr(2026);
        dezember.setMonat(12);
        dezember.setBerechnetAm(HEUTE.atStartOfDay());
        em.persistAndFlush(dezember);

        planerAm(HEUTE.plusDays(1));

        assertThat(salden.findByMitarbeiterIdAndJahrAndMonat(max.getId(), 2026, 12).orElseThrow().getGueltig()).isFalse();
        assertThat(meldung(id).getKrankheitstageBis()).isEqualTo(HEUTE.plusDays(1));
    }

    @Test
    @DisplayName("Beginn höchstens zwei Jahre zurück und ein Jahr voraus; künftiger Beginn trägt noch nichts ein")
    void beginnPlausibel() {
        for (LocalDate falsch : List.of(HEUTE.minusYears(2).minusDays(1), HEUTE.plusYears(1).plusDays(1))) {
            assertThatThrownBy(() -> krankSeit(falsch)).isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Der Beginn darf höchstens zwei Jahre zurück und ein Jahr in der Zukunft liegen. Bitte prüfe das Datum.");
        }
        assertThatThrownBy(() -> krankSeit(null)).isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte den ersten Krankheitstag angeben.");
        Long id = krankSeit(HEUTE.plusDays(3));
        assertThat(kalender(HEUTE.minusDays(9), HEUTE.plusDays(9))).isEmpty();
        assertThat(detail(id).getKrankheitstageBis()).isNull();
        planerAm(HEUTE.plusDays(4));
        assertThat(kalender(HEUTE.minusDays(9), HEUTE.plusDays(9))).containsExactlyElementsOf(krank(HEUTE.plusDays(3), HEUTE.plusDays(4)));
    }
}
