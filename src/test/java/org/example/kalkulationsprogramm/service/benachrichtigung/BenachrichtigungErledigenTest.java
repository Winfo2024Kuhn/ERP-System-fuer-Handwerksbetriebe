package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungZusammenfassungDto;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

/** Was Weggeklicktes mit Zähler und Liste macht, einzelne Einträge und ganze Kategorien erledigen. */
class BenachrichtigungErledigenTest extends BenachrichtigungServiceBasis {

    @Test
    @DisplayName("Erledigte Einträge fehlen in Liste UND Zähler – auch jenseits der angezeigten drei")
    void erledigteEintraegeZaehlenNicht() {
        maxAngemeldet();
        given(urlaubsantragRepository.findByStatus(org.mockito.ArgumentMatchers.eq(org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status.OFFEN), any()))
                .willReturn(new org.springframework.data.domain.PageImpl<>(List.of(antrag(1), antrag(2), antrag(3), antrag(4))));
        given(erledigtService.erledigteSchluessel(7L)).willReturn(java.util.Set.of("URLAUBSANTRAG:2"));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, MAX);

        assertThat(summary.categories()).filteredOn(c -> "URLAUBSANTRAEGE".equals(c.type())).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(3));
        assertThat(summary.recentItems()).filteredOn(i -> "URLAUBSANTRAG".equals(i.type()))
                .extracting(BenachrichtigungEintragDto::id)
                .containsExactly("URLAUBSANTRAG:1", "URLAUBSANTRAG:3", "URLAUBSANTRAG:4");
    }

    @Test
    @DisplayName("Zähler nennt auch Anträge, die nicht geladen wurden; Weggeklicktes zählt nicht mit")
    void zaehlerMitNichtGeladenen() {
        maxAngemeldet();
        given(urlaubsantragRepository.findByStatus(any(), any())).willReturn(new org.springframework.data.domain.PageImpl<>(
                List.of(antrag(1), antrag(2)), org.springframework.data.domain.PageRequest.of(0, 2), 9));
        given(erledigtService.erledigteSchluessel(7L)).willReturn(java.util.Set.of("URLAUBSANTRAG:2"));
        assertThat(service.zusammenfassung(null, MAX).categories()).filteredOn(c -> "URLAUBSANTRAEGE".equals(c.type())).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(8));

        // Alle geladenen weggeklickt: Die übrigen gibt es trotzdem noch.
        given(erledigtService.erledigteSchluessel(7L)).willReturn(java.util.Set.of("URLAUBSANTRAG:1", "URLAUBSANTRAG:2"));
        assertThat(service.zusammenfassung(null, MAX).categories()).filteredOn(c -> "URLAUBSANTRAEGE".equals(c.type())).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(7));
    }

    @Test
    @DisplayName("Sind alle Einträge erledigt, verschwindet die Kategorie samt Zähler")
    void alleErledigtKeineKategorie() {
        maxAngemeldet();
        given(urlaubsantragRepository.findByStatus(org.mockito.ArgumentMatchers.eq(org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status.OFFEN), any()))
                .willReturn(new org.springframework.data.domain.PageImpl<>(List.of(antrag(1))));
        given(erledigtService.erledigteSchluessel(7L)).willReturn(java.util.Set.of("URLAUBSANTRAG:1"));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, MAX);

        assertThat(summary.categories()).noneMatch(c -> "URLAUBSANTRAEGE".equals(c.type()));
        assertThat(summary.totalCount()).isZero();
    }

    @Test
    @DisplayName("Termine am selben Tag haben eigene Schlüssel – einen wegklicken lässt den anderen stehen")
    void termineGleichenTagsEigeneIds() {
        maxAngemeldet();
        given(kalenderEintragRepository.findByDatumBetween(any(), any()))
                .willReturn(List.of(termin(1, "Aufmaß Bad"), termin(2, "Abnahme Treppe")));
        given(erledigtService.erledigteSchluessel(7L)).willReturn(java.util.Set.of("TERMIN:1"));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, MAX);

        assertThat(summary.categories()).filteredOn(c -> "TERMINE".equals(c.type())).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(1));
        assertThat(summary.recentItems()).filteredOn(i -> "TERMIN".equals(i.type())).singleElement()
                .satisfies(i -> {
                    assertThat(i.id()).isEqualTo("TERMIN:2");
                    assertThat(i.title()).isEqualTo("Abnahme Treppe");
                });
    }

    @Test
    @DisplayName("Erledigen: sichtbare Mails werden gelesen, fremde nicht; andere Einträge werden gemerkt")
    void erledigenMarkiertMailsUndMerktRest() {
        maxAngemeldet();
        org.example.kalkulationsprogramm.domain.EmailAbsender info = new org.example.kalkulationsprogramm.domain.EmailAbsender();
        info.setId(1L);
        org.example.kalkulationsprogramm.domain.EmailAbsender fremd = new org.example.kalkulationsprogramm.domain.EmailAbsender();
        fremd.setId(3L);
        Email sichtbar = email("Anfrage Carport", "kunde@example.org", EmailDirection.IN, false, EmailZuordnungTyp.KEINE);
        sichtbar.setId(11L);
        sichtbar.ordnePostfachZu(info, "INBOX", 11L);
        Email verborgen = email("Persönlich an Erika", "kunde@example.org", EmailDirection.IN, false, EmailZuordnungTyp.KEINE);
        verborgen.setId(12L);
        verborgen.ordnePostfachZu(fremd, "INBOX", 12L);
        given(postfachSichtbarkeitService.fuer(MAX))
                .willReturn(new org.example.kalkulationsprogramm.service.PostfachSichtbarkeit(false, java.util.Set.of(1L)));
        given(emailRepository.findAllById(any())).willReturn(List.of(sichtbar, verborgen));

        service.erledigen(List.of("EMAIL:11", "EMAIL:12", "EMAIL:abc", "TERMIN:5"), MAX);

        assertThat(sichtbar.isRead()).isTrue();
        assertThat(sichtbar.getFirstViewedAt()).isNotNull();
        assertThat(verborgen.isRead()).isFalse();
        org.mockito.Mockito.verify(erledigtService).merken(7L, List.of("TERMIN:5"));
    }

    @Test
    void erledigenOhneAnmeldungGehtNicht() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.erledigen(List.of("TERMIN:1"), null))
                .isInstanceOf(BenachrichtigungService.NichtAngemeldetException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.kategorienErledigen(List.of("TERMINE"), null, MAX))
                .isInstanceOf(BenachrichtigungService.NichtAngemeldetException.class);
        org.mockito.Mockito.verifyNoInteractions(erledigtService);
    }

    @Test
    @DisplayName("Ganze Spalte: ALLE ungelesenen Mails werden gelesen und alle offenen Termine gemerkt")
    void kategorienErledigenNimmtAlleEintraege() {
        maxAngemeldet();
        List<Email> ungelesen = new java.util.ArrayList<>();
        for (long i = 1; i <= 5; i++) {
            Email e = email("Mail " + i, "kunde@example.org", EmailDirection.IN, false, EmailZuordnungTyp.KEINE);
            e.setId(100 + i);
            e.setSentAt(LocalDateTime.of(2026, 10, 11, 12, 0).minusMinutes(i));
            ungelesen.add(e);
        }
        given(emailRepository.findInboxFiltered()).willReturn(ungelesen);
        given(postfachSichtbarkeitService.verborgeneEmailIds(any())).willReturn(java.util.Set.of());
        given(kalenderEintragRepository.findByDatumBetween(any(), any()))
                .willReturn(List.of(termin(1, "A"), termin(2, "B"), termin(3, "C"), termin(4, "D")));
        given(erledigtService.erledigteSchluessel(7L)).willReturn(java.util.Set.of("TERMIN:4"));

        var ergebnis = service.kategorienErledigen(List.of("EMAILS", "TERMINE"), null, MAX);

        assertThat(ergebnis.erledigt()).isEqualTo(8);
        assertThat(ergebnis.ids()).containsExactly("EMAIL:101", "EMAIL:102", "EMAIL:103", "EMAIL:104", "EMAIL:105",
                "TERMIN:1", "TERMIN:2", "TERMIN:3");
        assertThat(ungelesen).allSatisfy(e -> assertThat(e.isRead()).isTrue());
        org.mockito.Mockito.verify(erledigtService).merken(7L, List.of("TERMIN:1", "TERMIN:2", "TERMIN:3"));
    }

    @Test
    @DisplayName("Auf einen Mitarbeiter gefiltert: nur seine Termine werden abgehakt, genau die aus der Anzeige")
    void kategorienErledigenNurTermineDesMitarbeiters() {
        maxAngemeldet();
        given(kalenderEintragRepository.findByDatumBetween(any(), any()))
                .willReturn(List.of(termin(1, "A"), termin(2, "B"), termin(3, "C")));
        given(kalenderEintragRepository.findByMitarbeiterAndDatumBetween(org.mockito.ArgumentMatchers.eq(5L), any(), any()))
                .willReturn(List.of(termin(2, "B")));

        var angezeigt = service.zusammenfassung(5L, MAX, true).recentItems().stream().map(BenachrichtigungEintragDto::id).toList();
        var ergebnis = service.kategorienErledigen(List.of("TERMINE"), 5L, MAX);

        assertThat(ergebnis.ids()).containsExactly("TERMIN:2").isEqualTo(angezeigt);
        assertThat(ergebnis.erledigt()).isEqualTo(1);
        org.mockito.Mockito.verify(erledigtService).merken(7L, List.of("TERMIN:2"));
    }

    @Test
    @DisplayName("Ein fremder mitarbeiterId öffnet keine Kategorie, die der Benutzer in der Anzeige nicht hat")
    void mitarbeiterIdGibtKeineZusaetzlichenRechte() {
        var erika = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("erika", null, List.of());
        given(emailGelesenService.benutzerIdFuer(erika)).willReturn(java.util.Optional.of(8L));
        given(langeKrankheitBenachrichtigungen.langeKrankheiten()).willReturn(BenachrichtigungService.Quelle.von(
                "LANGE_KRANKHEIT", "Lange Krankheit", "Stethoscope", "/langzeitkrankmeldungen", List.of(
                        new BenachrichtigungEintragDto("LK_LOHNFORTZAHLUNG_ENDET:4:2026-10-09", "LK_LOHNFORTZAHLUNG_ENDET", "Endet", "", "2026-10-02", "")),
                BenachrichtigungEintragDto::id, e -> e, 5));

        assertThat(service.kategorienErledigen(List.of("LANGE_KRANKHEIT"), 5L, erika).ids()).isEmpty();
    }

    @Test
    @DisplayName("Erledigte Sicherungs-Meldung fällt aus Zähler und Liste")
    void erledigteBetriebsmeldungFaelltWeg() {
        maxAngemeldet();
        given(betriebsstatusService.darfSehen(MAX)).willReturn(true);
        given(betriebsstatusService.sicherung()).willReturn(java.util.Optional.of(new BetriebsstatusService.Meldung(
                "SICHERUNG:20261011-020017", "Sicherung fehlgeschlagen", "Text", LocalDateTime.of(2026, 10, 11, 2, 0))));
        given(betriebsstatusService.nachtupdate()).willReturn(java.util.Optional.empty());
        given(erledigtService.erledigteSchluessel(7L)).willReturn(java.util.Set.of("SICHERUNG:20261011-020017"));

        var summary = service.zusammenfassung(null, MAX);

        assertThat(summary.categories()).noneMatch(c -> c.type().equals("SICHERUNG"));
        assertThat(summary.recentItems()).noneMatch(i -> i.type().equals("SICHERUNG"));
    }

    @Test
    @DisplayName("Ganze Kategorie: Aufgaben bleiben stehen, auch in gemischten Kategorien")
    void kategorienErledigenLaesstAufgabenStehen() {
        maxAngemeldet();
        given(betriebsstatusService.darfSehen(MAX)).willReturn(true);
        given(betriebsstatusService.sicherung()).willReturn(java.util.Optional.of(new BetriebsstatusService.Meldung(
                "SICHERUNG:20261011-020017", "Sicherung fehlgeschlagen", "Text", LocalDateTime.of(2026, 10, 11, 2, 0))));
        given(betriebsstatusService.nachtupdate()).willReturn(java.util.Optional.empty());
        given(urlaubsantragRepository.findByStatus(any(), any()))
                .willReturn(new org.springframework.data.domain.PageImpl<>(List.of(antrag(1))));
        given(langeKrankheitBenachrichtigungen.langeKrankheiten()).willReturn(BenachrichtigungService.Quelle.von(
                "LANGE_KRANKHEIT", "Lange Krankheit", "Stethoscope", "/langzeitkrankmeldungen", List.of(
                        new BenachrichtigungEintragDto("LK_UMSTELLEN:3:2026-10-01", "LK_UMSTELLEN", "Umstellen", "", "2026-10-02", ""),
                        new BenachrichtigungEintragDto("LK_LOHNFORTZAHLUNG_ENDET:4:2026-10-09", "LK_LOHNFORTZAHLUNG_ENDET", "Endet", "", "2026-10-02", "")),
                BenachrichtigungEintragDto::id, e -> e, 5));

        var ergebnis = service.kategorienErledigen(List.of("SICHERUNG", "URLAUBSANTRAEGE", "LANGE_KRANKHEIT"), null, MAX);

        assertThat(ergebnis.ids()).containsExactly("LK_LOHNFORTZAHLUNG_ENDET:4:2026-10-09");
        assertThat(ergebnis.erledigt()).isEqualTo(1);
        org.mockito.Mockito.verify(erledigtService).merken(7L, List.of("LK_LOHNFORTZAHLUNG_ENDET:4:2026-10-09"));
    }
}
