package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp.KRANKENGELD;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.service.abwesenheit.FesteUhr;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.service.AbwesenheitService;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.GesamtsaldoRechner;
import org.example.kalkulationsprogramm.service.LangzeitkrankmeldungService;
import org.example.kalkulationsprogramm.service.MonatsSaldoBerechnung;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.MonatsSaldoSperre;
import org.example.kalkulationsprogramm.service.MonatsabschlussBerechtigungService;
import org.example.kalkulationsprogramm.service.MonatsabschlussService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Vom gebuchten Krankheitstag bis zur Aufteilung Krankheit/Krankengeld im Monatsabschluss, mit echter Datenbank (H2). */
@DataJpaTest(showSql = false)
@Import({ LangzeitkrankmeldungService.class, KrankheitstagZuordnung.class, AbwesenheitService.class,
        MonatsabschlussService.class, MonatsSaldoService.class, MonatsSaldoSperre.class, MonatsSaldoBerechnung.class, UrlaubBeiKrankheit.class, Krankheitsstunden.class,
        FestgeschriebeneMonate.class, FesteUhr.class })
class LangzeitkrankmeldungMonatsabschlussJpaTest {

    /** Lohnfortzahlung bis 11.11.2025 (Tag 42), der Phasenwechsel liegt mitten im November. */
    private static final LocalDate BEGINN = LocalDate.of(2025, 10, 1);
    private static final LocalDate TAG_42 = LocalDate.of(2025, 11, 11);
    private static final BigDecimal ACHT = new BigDecimal("8.00");

    @Autowired TestEntityManager em;
    @Autowired LangzeitkrankmeldungService krankmeldungen;
    @Autowired AbwesenheitService abwesenheiten;
    @Autowired MonatsabschlussService abschluss;
    @Autowired MonatsSaldoRepository salden;
    @MockitoBean MonatsabschlussBerechtigungService berechtigung;
    /** Hier geht es nur um von Hand gebuchte Tage; die automatischen prüft {@link KrankheitstageEintragenJpaTest}. */
    @MockitoBean KrankheitstageEintragen eintragen;
    @MockitoBean LangzeitkrankmeldungZusatz zusatz;
    @MockitoBean FeiertagService feiertage;
    @MockitoBean ZeitkontoService zeitkonto;
    @MockitoBean TagesSollService tagesSoll;
    @MockitoBean GesamtsaldoRechner gesamtsaldo;
    @MockitoBean AnmeldeCodes anmeldeCodes;

    private Mitarbeiter max;

    @BeforeEach
    void anlegen() {
        max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        em.persist(max);
        given(berechtigung.verlangeAkteur(any())).willReturn(max);
        given(zeitkonto.versionAm(anyLong(), any())).willReturn(java.util.Optional.of(new ZeitkontoVersion()));
        given(zeitkonto.berechneSollstundenFuerMonat(anyLong(), anyInt(), anyInt())).willReturn(new BigDecimal("160.00"));
        given(tagesSoll.arbeitsSoll(anyLong(), any())).willReturn(ACHT);
        given(tagesSoll.feiertagsGutschriftSumme(anyLong(), any(), any())).willReturn(BigDecimal.ZERO);
    }

    private void krankGebucht(LocalDate... tage) {
        for (LocalDate tag : tage) {
            neuLaden();
            abwesenheiten.bucheAbwesenheit(max.getId(), tag, AbwesenheitsTyp.KRANKHEIT, false);
        }
    }

    private MonatsSaldo november() {
        neuLaden();
        return salden.findByMitarbeiterIdAndJahrAndMonat(max.getId(), 2025, 11).orElseThrow();
    }

    private MonatsSaldo novemberAbschliessen() {
        neuLaden();
        abschluss.abschliessen(max.getId(), 2025, 11, null);
        return november();
    }

    private void neuLaden() {
        em.flush();
        em.clear();
    }

    private static void aufgeteilt(MonatsSaldo saldo, String krankheit, String krankengeld) {
        assertThat(saldo.getKrankheitStunden()).isEqualByComparingTo(krankheit);
        assertThat(saldo.getKrankengeldStunden()).isEqualByComparingTo(krankengeld);
        assertThat(saldo.getAbwesenheitsStunden()).isEqualByComparingTo(new BigDecimal(krankheit).add(new BigDecimal(krankengeld)));
    }

    @Test
    @DisplayName("Nach dem Umstellen gebuchte Tage stehen im Abschluss getrennt als Krankheit und Krankengeld")
    void buchungBisAbschluss() {
        Long id = krankmeldungen.anlegen(max.getId(), BEGINN, null, null).getId();
        neuLaden();
        krankmeldungen.phaseHinzufuegen(id, KRANKENGELD, TAG_42.plusDays(1), null, null);

        krankGebucht(TAG_42, TAG_42.plusDays(1), TAG_42.plusDays(2));

        aufgeteilt(novemberAbschliessen(), "8", "16");
    }

    @Test
    @DisplayName("Abgeschlossener Monat behält seine Summen beim Umstellen; wieder geöffnet und neu abgeschlossen stimmt die Aufteilung")
    void abgeschlossenerMonatBleibt() {
        Long id = krankmeldungen.anlegen(max.getId(), BEGINN, null, null).getId();
        krankGebucht(TAG_42, TAG_42.plusDays(1));
        aufgeteilt(novemberAbschliessen(), "16", "0");
        LocalDateTime abgeschlossenAm = november().getFestgeschriebenAm();

        krankmeldungen.phaseHinzufuegen(id, KRANKENGELD, TAG_42.plusDays(1), null, null);

        MonatsSaldo danach = november();
        aufgeteilt(danach, "16", "0");
        assertThat(danach.getFestgeschrieben()).isTrue();
        assertThat(danach.getGueltig()).isTrue();
        assertThat(danach.getFestgeschriebenAm()).isEqualTo(abgeschlossenAm);

        abschluss.oeffnen(max.getId(), 2025, 11, null);
        aufgeteilt(novemberAbschliessen(), "8", "8");
    }
}
