package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Typ;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/** Glocke der Admins: offene Anträge und Anfragen zum Zurückziehen. */
class UrlaubsantraegeBenachrichtigungenTest {

    private final UrlaubsantragRepository antraege = mock(UrlaubsantragRepository.class);
    private final UrlaubsantraegeBenachrichtigungen glocke = new UrlaubsantraegeBenachrichtigungen(antraege);

    private static Urlaubsantrag antrag(long id, Typ typ, LocalDateTime rueckzug) {
        Mitarbeiter max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        Urlaubsantrag a = new Urlaubsantrag();
        a.setId(id);
        a.setMitarbeiter(max);
        a.setTyp(typ);
        a.setVonDatum(LocalDate.of(2026, 12, 23));
        a.setBisDatum(LocalDate.of(2027, 1, 10));
        a.setStatus(rueckzug == null ? Urlaubsantrag.Status.OFFEN : Urlaubsantrag.Status.GENEHMIGT);
        a.setRueckzugBeantragtAm(rueckzug);
        return a;
    }

    private List<BenachrichtigungEintragDto> eintraege() {
        var quelle = glocke.urlaubsantraege();
        assertThat(quelle.typ()).isEqualTo("URLAUBSANTRAEGE");
        assertThat(quelle.link().apply(quelle.eintraege())).isEqualTo("/urlaubsantraege");
        List<BenachrichtigungEintragDto> dtos = quelle.eintraege().stream().map(quelle.anzeige()).toList();
        assertThat(dtos).extracting(BenachrichtigungEintragDto::id)
                .isEqualTo(quelle.eintraege().stream().map(quelle.schluessel()).toList());
        return dtos;
    }

    @Test
    @DisplayName("Rückzugsanfrage steht vor offenen Anträgen, mit eigenem Schlüssel je Anfrage; entschieden ist sie weg")
    void beides() {
        LocalDateTime um = LocalDateTime.of(2026, 12, 1, 9, 5, 7);
        given(antraege.findRueckzuege(any())).willReturn(new PageImpl<>(List.of(antrag(2, Typ.URLAUB, um))));
        given(antraege.findByStatus(eq(Urlaubsantrag.Status.OFFEN), any())).willReturn(new PageImpl<>(List.of(antrag(1, Typ.URLAUB, null))));

        var offen = new BenachrichtigungEintragDto("URLAUBSANTRAG:1", "URLAUBSANTRAG", "Max Mustermann beantragt Urlaub",
                "23.12.2026 bis 10.01.2027", "2026-12-23", "/urlaubsantraege?status=OFFEN&antragId=1");
        assertThat(eintraege()).containsExactly(
                new BenachrichtigungEintragDto("URLAUBSANTRAG_RUECKZUG:2:2026-12-01T09:05:07", "URLAUBSANTRAG_RUECKZUG",
                        "Max Mustermann möchte Urlaub zurückziehen", "23.12.2026 bis 10.01.2027", "2026-12-01T09:05:07",
                        "/urlaubsantraege?ansicht=genehmigen&antragId=2"), offen);
        assertThat(BenachrichtigungErledigtService.istDauerHinweis("URLAUBSANTRAG_RUECKZUG:2:2026-12-01T09:05:07")).isTrue();

        given(antraege.findRueckzuege(any())).willReturn(Page.empty());
        assertThat(eintraege()).containsExactly(offen);
    }

    @Test
    void jeArt() {
        LocalDateTime um = LocalDateTime.of(2026, 12, 1, 9, 0);
        given(antraege.findRueckzuege(any())).willReturn(new PageImpl<>(List.of(antrag(1, Typ.ZEITAUSGLEICH, um),
                antrag(2, Typ.FORTBILDUNG, um), antrag(3, Typ.KRANKHEIT, um))));
        given(antraege.findByStatus(any(), any())).willReturn(new PageImpl<>(List.of(antrag(4, Typ.ZEITAUSGLEICH, null),
                antrag(5, Typ.FORTBILDUNG, null), antrag(6, Typ.KRANKHEIT, null))));

        assertThat(eintraege()).extracting(BenachrichtigungEintragDto::title).containsExactly(
                "Max Mustermann möchte Zeitausgleich zurückziehen", "Max Mustermann möchte eine Fortbildung zurückziehen",
                "Max Mustermann möchte eine Krankmeldung zurückziehen", "Max Mustermann beantragt Zeitausgleich",
                "Max Mustermann beantragt eine Fortbildung", "Max Mustermann hat sich krankgemeldet");
    }

    @Test
    @DisplayName("Geladen werden je höchstens 100, ältester Beginn zuerst; der Zähler kennt trotzdem alle")
    void begrenzt() {
        given(antraege.findRueckzuege(any())).willReturn(new PageImpl<>(List.of(antrag(1, Typ.URLAUB, LocalDateTime.of(2026, 12, 1, 9, 0))),
                PageRequest.of(0, 1), 3));
        given(antraege.findByStatus(any(), any())).willReturn(new PageImpl<>(List.of(antrag(2, Typ.URLAUB, null)), PageRequest.of(0, 1), 140));

        assertThat(glocke.urlaubsantraege().nichtGeladen()).isEqualTo(141);
        verify(antraege).findByStatus(Urlaubsantrag.Status.OFFEN, PageRequest.of(0, 100, Sort.by("vonDatum", "id")));
    }
}
