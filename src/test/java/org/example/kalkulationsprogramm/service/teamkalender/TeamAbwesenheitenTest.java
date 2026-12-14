package org.example.kalkulationsprogramm.service.teamkalender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.dto.TeamAbwesenheitDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.WerktageRechner;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachter;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachterErmittlung;
import org.example.kalkulationsprogramm.service.sichtregel.SichtRegeln;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Team-Kalender: Abwesenheitstage samt zusammenhängendem Block, Antrag und Notiz.
 * Dummy-Daten: Max Mustermann, Erika Musterfrau.
 */
@ExtendWith(MockitoExtension.class)
class TeamAbwesenheitenTest {

    @Mock
    private AbwesenheitRepository abwesenheitRepository;
    @Mock
    private FeiertagService feiertagService;
    @Mock
    private SichtBetrachterErmittlung ermittlung;
    @Mock
    private SichtRegeln sichtRegeln;

    private TeamAbwesenheiten teamAbwesenheiten;

    private Mitarbeiter max;
    private Mitarbeiter erika;

    @BeforeEach
    void setUp() {
        teamAbwesenheiten = new TeamAbwesenheiten(abwesenheitRepository, new WerktageRechner(feiertagService),
                ermittlung, sichtRegeln);
        max = mitarbeiter(1L, "Max", "Mustermann");
        erika = mitarbeiter(2L, "Erika", "Musterfrau");
    }

    private static Mitarbeiter mitarbeiter(long id, String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname(nachname);
        return m;
    }

    private static Abwesenheit abwesenheit(long id, Mitarbeiter m, LocalDate datum, AbwesenheitsTyp typ) {
        Abwesenheit a = new Abwesenheit();
        a.setId(id);
        a.setMitarbeiter(m);
        a.setDatum(datum);
        a.setTyp(typ);
        a.setStunden(new BigDecimal("8.00"));
        return a;
    }

    /** Betrachter samt Sichtregeln; ohne Regel gilt der Standard des Bereichs (Krankheit: nicht für alle). */
    private void sicht(boolean alle, Long eigene, Sichtregel... regeln) {
        SichtBetrachter betrachter = new SichtBetrachter(alle, eigene, Set.of(10L));
        Map<SichtBereich, Sichtregel> map = new EnumMap<>(SichtBereich.class);
        for (Sichtregel r : regeln) {
            map.put(r.getBereich(), r);
        }
        when(ermittlung.aus(any())).thenReturn(betrachter);
        when(sichtRegeln.fuer(betrachter)).thenReturn(new SichtRegeln.Sichten(betrachter, map));
    }

    private static Sichtregel nurAbteilung(SichtBereich bereich, Long... abteilungen) {
        Sichtregel r = new Sichtregel(bereich);
        r.setNurAbteilungen(true);
        r.setAbteilungIds(Set.of(abteilungen));
        return r;
    }

    @Test
    void laedtGepolstertenZeitraum_undLiefertNurTageDerAbfrage_mitVollemBlock() {
        sicht(true, null);
        LocalDate von = LocalDate.of(2026, 12, 1);
        // Fr 27.11., Mo 30.11., Di 1.12. – der Block beginnt vor der Abfrage.
        when(abwesenheitRepository.findFuerTeamkalender(LocalDate.of(2026, 10, 31), LocalDate.of(2027, 1, 31)))
                .thenReturn(List.of(
                        abwesenheit(1, max, LocalDate.of(2026, 11, 27), AbwesenheitsTyp.URLAUB),
                        abwesenheit(2, max, LocalDate.of(2026, 11, 30), AbwesenheitsTyp.URLAUB),
                        abwesenheit(3, max, LocalDate.of(2026, 12, 1), AbwesenheitsTyp.URLAUB)));

        List<TeamAbwesenheitDto> liste = teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null);

        assertThat(liste).singleElement().satisfies(dto -> {
            assertThat(dto.id()).isEqualTo(3L);
            assertThat(dto.datum()).isEqualTo(von);
            assertThat(dto.zeitraumVon()).isEqualTo(LocalDate.of(2026, 11, 27));
            assertThat(dto.zeitraumBis()).isEqualTo(von);
            assertThat(dto.tageImBlock()).isEqualTo(3);
            assertThat(dto.mitarbeiterId()).isEqualTo(1L);
            assertThat(dto.mitarbeiterName()).isEqualTo("Max Mustermann");
            assertThat(dto.typ()).isEqualTo("URLAUB");
            assertThat(dto.stunden()).isEqualByComparingTo("8");
            assertThat(dto.urlaubsantragId()).isNull();
            assertThat(dto.antragStatus()).isNull();
        });
        verify(feiertagService).getFeiertageZwischen(LocalDate.of(2026, 10, 31), LocalDate.of(2027, 1, 31));
    }

    @Test
    void feiertagAusDemFeiertagService_unterbrichtDenBlockNicht() {
        sicht(true, null);
        // Mo 7.12. und Mi 9.12., Di 8.12. ist (hier gedachter) Feiertag.
        when(feiertagService.getFeiertageZwischen(any(), any()))
                .thenReturn(List.of(new Feiertag(LocalDate.of(2026, 12, 8), "Mariä Empfängnis")));
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(
                abwesenheit(1, max, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.URLAUB),
                abwesenheit(2, max, LocalDate.of(2026, 12, 9), AbwesenheitsTyp.URLAUB)));

        List<TeamAbwesenheitDto> liste = teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null);

        assertThat(liste).allSatisfy(dto -> {
            assertThat(dto.zeitraumVon()).isEqualTo(LocalDate.of(2026, 12, 7));
            assertThat(dto.zeitraumBis()).isEqualTo(LocalDate.of(2026, 12, 9));
            assertThat(dto.tageImBlock()).isEqualTo(2);
        });
    }

    @Test
    void antragstag_liefertAntragMitStatus_undZeitraumDesAntrags() {
        sicht(true, null);
        Urlaubsantrag antrag = new Urlaubsantrag();
        antrag.setId(5L);
        antrag.setVonDatum(LocalDate.of(2026, 12, 22));
        antrag.setBisDatum(LocalDate.of(2027, 1, 2));
        antrag.setStatus(Urlaubsantrag.Status.GENEHMIGT);
        Abwesenheit tag = abwesenheit(1, max, LocalDate.of(2026, 12, 22), AbwesenheitsTyp.URLAUB);
        tag.setUrlaubsantrag(antrag);
        tag.setNotiz("Skiurlaub");
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(tag));

        TeamAbwesenheitDto dto = teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null).get(0);

        assertThat(dto.urlaubsantragId()).isEqualTo(5L);
        assertThat(dto.antragStatus()).isEqualTo("GENEHMIGT");
        assertThat(dto.zeitraumVon()).isEqualTo(LocalDate.of(2026, 12, 22));
        assertThat(dto.zeitraumBis()).isEqualTo(LocalDate.of(2027, 1, 2));
        assertThat(dto.tageImBlock()).isEqualTo(1);
        assertThat(dto.notiz()).isEqualTo("Skiurlaub");
    }

    @Test
    void ohneRecht_krankheitAndererWirdAbwesendOhneNotiz_eigeneBleibtKrankheitMitNotiz() {
        sicht(false, 1L);
        Abwesenheit eigene = abwesenheit(1, max, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.KRANKHEIT);
        eigene.setNotiz("Krankheit (abzgl. 2 h)");
        Abwesenheit fremde = abwesenheit(2, erika, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.KRANKHEIT);
        fremde.setNotiz("Krankheit (abzgl. 2 h)");
        Urlaubsantrag krankmeldung = new Urlaubsantrag();
        krankmeldung.setId(8L);
        krankmeldung.setVonDatum(LocalDate.of(2026, 12, 7));
        krankmeldung.setBisDatum(LocalDate.of(2026, 12, 9));
        krankmeldung.setStatus(Urlaubsantrag.Status.GENEHMIGT);
        fremde.setUrlaubsantrag(krankmeldung);
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(eigene, fremde));

        List<TeamAbwesenheitDto> liste = teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null);

        // Sortiert nach Datum, dann Name: „Erika Musterfrau“ vor „Max Mustermann“.
        assertThat(liste).extracting(TeamAbwesenheitDto::mitarbeiterName)
                .containsExactly("Erika Musterfrau", "Max Mustermann");
        assertThat(liste.get(0).typ()).isEqualTo("ABWESEND");
        assertThat(liste.get(0).notiz()).isNull();
        // Datensparsam: Antrag und Status verraten bei „abwesend“ nichts, der Block bleibt.
        assertThat(liste.get(0).urlaubsantragId()).isNull();
        assertThat(liste.get(0).antragStatus()).isNull();
        assertThat(liste.get(0).zeitraumVon()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(liste.get(0).zeitraumBis()).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(liste.get(1).typ()).isEqualTo("KRANKHEIT");
        assertThat(liste.get(1).notiz()).isEqualTo("Krankheit (abzgl. 2 h)");
    }

    @Test
    void leereNotiz_wirdNull() {
        sicht(true, null);
        Abwesenheit tag = abwesenheit(1, max, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.FORTBILDUNG);
        tag.setNotiz("   ");
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(tag));

        assertThat(teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null).get(0).notiz()).isNull();
    }

    @Test
    void sortiertNachDatumDannName() {
        sicht(true, null);
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(
                abwesenheit(1, max, LocalDate.of(2026, 12, 8), AbwesenheitsTyp.URLAUB),
                abwesenheit(2, max, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.URLAUB),
                abwesenheit(3, erika, LocalDate.of(2026, 12, 8), AbwesenheitsTyp.ZEITAUSGLEICH)));

        assertThat(teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null))
                .extracting(TeamAbwesenheitDto::id).containsExactly(2L, 3L, 1L);
    }

    @Test
    void ohneMitarbeiter_idNullUndUnbekannt() {
        sicht(true, null);
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(
                abwesenheit(1, null, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.URLAUB)));

        TeamAbwesenheitDto dto = teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null).get(0);

        assertThat(dto.mitarbeiterId()).isZero();
        assertThat(dto.mitarbeiterName()).isEqualTo("Unbekannt");
        assertThat(dto.tageImBlock()).isEqualTo(1);
    }

    @Test
    void krankheit_inErlaubterAbteilung_bleibtKrankheit() {
        sicht(false, 1L, nurAbteilung(SichtBereich.KALENDER_KRANKHEIT, 10L));
        Abwesenheit fremde = abwesenheit(2, erika, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.KRANKHEIT);
        fremde.setNotiz("Arzttermin");
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(fremde));

        TeamAbwesenheitDto dto = teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null).get(0);

        assertThat(dto.typ()).isEqualTo("KRANKHEIT");
        assertThat(dto.notiz()).isEqualTo("Arzttermin");
    }

    @Test
    void urlaubOhneRecht_fehlt_eigenerUrlaubBleibt() {
        sicht(false, 1L, nurAbteilung(SichtBereich.KALENDER_URLAUB, 99L));
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(
                abwesenheit(1, max, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.URLAUB),
                abwesenheit(2, erika, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.URLAUB)));

        assertThat(teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null))
                .extracting(TeamAbwesenheitDto::mitarbeiterName).containsExactly("Max Mustermann");
    }

    @Test
    void fortbildungUndZeitausgleichOhneRecht_fehlen() {
        sicht(false, 1L, nurAbteilung(SichtBereich.KALENDER_FORTBILDUNG_ZEITAUSGLEICH));
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(
                abwesenheit(1, erika, LocalDate.of(2026, 12, 7), AbwesenheitsTyp.FORTBILDUNG),
                abwesenheit(2, erika, LocalDate.of(2026, 12, 8), AbwesenheitsTyp.ZEITAUSGLEICH),
                abwesenheit(3, erika, LocalDate.of(2026, 12, 9), AbwesenheitsTyp.URLAUB)));

        assertThat(teamAbwesenheiten.fuerZeitraum("2026-12-01", "2026-12-31", null))
                .singleElement().satisfies(dto -> {
                    assertThat(dto.typ()).isEqualTo("URLAUB");
                    // Ausgeblendete Tage bilden keinen Block mit.
                    assertThat(dto.zeitraumVon()).isEqualTo(LocalDate.of(2026, 12, 9));
                    assertThat(dto.tageImBlock()).isEqualTo(1);
                });
    }

    @Test
    void ungueltigesDatum_400MitMeldung_ohneAbfrage() {
        for (String kaputt : new String[] { "gestern", "2026-13-01", "'; DROP TABLE abwesenheit; --",
                "<script>alert(1)</script>", "" }) {
            assertThatThrownBy(() -> teamAbwesenheiten.fuerZeitraum(kaputt, "2026-12-31", null))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte ein gültiges Datum angeben.");
        }
        assertThatThrownBy(() -> teamAbwesenheiten.fuerZeitraum("2026-12-01", null, null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte ein gültiges Datum angeben.");
        verifyNoInteractions(abwesenheitRepository, feiertagService);
    }

    @Test
    void mehrAlsEinJahr_400OhneFeiertagsOderDatenbankAufruf() {
        assertThatThrownBy(() -> teamAbwesenheiten.fuerZeitraum("2026-01-01", "2027-02-05", null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte höchstens ein Jahr auf einmal abfragen.");
        verifyNoInteractions(abwesenheitRepository, feiertagService);
    }

    @Test
    void genauDasHoechstmass_istErlaubt() {
        sicht(true, null);
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of());

        // 400 Tage einschließlich beider Grenzen.
        assertThat(teamAbwesenheiten.fuerZeitraum("2026-01-01", "2027-02-04", null)).isEmpty();
    }

    @Test
    void jahrAusserhalb2000Bis2100_400OhneAufruf() {
        String[][] faelle = { { "1999-12-31", "2000-01-05" }, { "2100-12-30", "2101-01-01" },
                { "0001-01-01", "9999-12-31" }, { "+999999999-12-31", "+999999999-12-31" } };
        for (String[] fall : faelle) {
            assertThatThrownBy(() -> teamAbwesenheiten.fuerZeitraum(fall[0], fall[1], null))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte ein Datum zwischen 2000 und 2100 angeben.");
        }
        verifyNoInteractions(abwesenheitRepository, feiertagService);
    }

    @Test
    void bisVorVon_400MitMeldung() {
        assertThatThrownBy(() -> teamAbwesenheiten.fuerZeitraum("2026-12-31", "2026-12-01", null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("‚Bis‘ darf nicht vor ‚Von‘ liegen.");
        verifyNoInteractions(abwesenheitRepository, feiertagService);
    }
}
