package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhase;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.KrankheitVorschlagDto;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.UrlaubInKrankheitDto;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungRepository;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitVorschlaege;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.UrlaubBeiKrankheit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Glocke der Admins für lange Krankheiten. Heute ist der 14.12.2026. */
class LangeKrankheitBenachrichtigungenTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 14);

    private final LangzeitkrankmeldungRepository meldungen = mock(LangzeitkrankmeldungRepository.class);
    private final KrankheitVorschlaege vorschlaege = mock(KrankheitVorschlaege.class);
    private final UrlaubBeiKrankheit urlaub = mock(UrlaubBeiKrankheit.class);
    private final LangeKrankheitBenachrichtigungen glocke = new LangeKrankheitBenachrichtigungen(meldungen, vorschlaege, urlaub,
            Clock.fixed(Instant.parse("2026-12-14T08:00:00Z"), ZoneOffset.UTC));

    /** Lohnfortzahlung bis {@code lohnBis}, Beginn 42 Tage davor. */
    private static Langzeitkrankmeldung meldung(long id, LocalDate lohnBis) {
        Mitarbeiter max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        Langzeitkrankmeldung m = new Langzeitkrankmeldung();
        m.setId(id);
        m.setMitarbeiter(max);
        m.setStatus(LangzeitkrankmeldungStatus.LAUFEND);
        m.setBeginn(lohnBis.minusDays(41));
        m.setLohnfortzahlungBis(lohnBis);
        LangzeitkrankmeldungPhase phase = new LangzeitkrankmeldungPhase();
        phase.setTyp(LangzeitkrankmeldungPhaseTyp.LOHNFORTZAHLUNG);
        phase.setVonDatum(m.getBeginn());
        m.getPhasen().add(phase);
        return m;
    }

    private List<BenachrichtigungEintragDto> eintraege(Langzeitkrankmeldung... laufende) {
        given(meldungen.findMitPhasen(Set.of(LangzeitkrankmeldungStatus.LAUFEND))).willReturn(List.of(laufende));
        var quelle = glocke.langeKrankheiten();
        assertThat(quelle.typ()).isEqualTo("LANGE_KRANKHEIT");
        return quelle.eintraege().stream().map(quelle.anzeige()).toList();
    }

    @Test
    @DisplayName("Lohnfortzahlung: 7 Tage vorher bis zum letzten Tag „endet bald“, danach „umstellen“ und das Gespräch")
    void lohnfortzahlung() {
        assertThat(eintraege(meldung(12, HEUTE.plusDays(8)))).isEmpty();
        for (int tage : new int[] { 7, 0 }) {
            assertThat(eintraege(meldung(12, HEUTE.plusDays(tage)))).singleElement().satisfies(e -> {
                assertThat(e.type()).isEqualTo("LK_LOHNFORTZAHLUNG_ENDET");
                assertThat(e.title()).isEqualTo("Lohnfortzahlung endet bald: Max Mustermann");
                assertThat(e.link()).isEqualTo("/langzeitkrankmeldungen?meldungId=12");
            });
        }
        Langzeitkrankmeldung vorbei = meldung(12, HEUTE.minusDays(1));
        assertThat(eintraege(vorbei)).extracting(BenachrichtigungEintragDto::id)
                .containsExactlyInAnyOrder("LK_UMSTELLEN:12:2026-12-13", "LK_GESPRAECH:12");
        assertThat(eintraege(vorbei)).extracting(BenachrichtigungEintragDto::title)
                .contains("Gespräch zur Rückkehr anbieten: Max Mustermann");
        vorbei.setBemAngebotenAm(HEUTE);
        vorbei.getPhasen().getFirst().setTyp(LangzeitkrankmeldungPhaseTyp.KRANKENGELD);
        assertThat(eintraege(vorbei)).isEmpty();
    }

    @Test
    @DisplayName("Vier Wochen krank führt zum vorausgefüllten Eintragen, Urlaub in der Krankheit zur Meldung")
    void vorschlagUndUrlaub() {
        given(vorschlaege.liste()).willReturn(List.of(new KrankheitVorschlagDto(7L, "Max Mustermann", LocalDate.of(2026, 11, 2), 43)));
        given(urlaub.wartetAufAttest(any())).willReturn(Map.of(12L, new UrlaubInKrankheitDto(1, HEUTE, HEUTE)));

        var eintraege = eintraege(meldung(12, HEUTE.plusDays(20)));

        assertThat(eintraege).extracting(BenachrichtigungEintragDto::id).containsExactly("LK_URLAUB:12:2026-12-14", "LK_VIER_WOCHEN:7:2026-11-02");
        assertThat(eintraege.getFirst().subtitle()).isEqualTo("1 Urlaubstag (14.12.2026). Liegt ein Attest vor?");
        assertThat(eintraege.getLast().title()).isEqualTo("Max Mustermann ist seit vier Wochen krank");
        assertThat(eintraege.getLast().link()).isEqualTo("/langzeitkrankmeldungen?neu=1&mitarbeiterId=7&beginn=2026-11-02");
    }
}
