package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.LongStream;

import org.example.kalkulationsprogramm.domain.KalenderEintrag;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungKategorieDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungZusammenfassungDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.Meldungsart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** „Zu tun“ und „Neuigkeit“ über die ganze Glocke: Zähler, Reihenfolge und Grenzen. */
class BenachrichtigungEinordnungTest extends BenachrichtigungServiceBasis {

    private static BenachrichtigungEintragDto eintrag(String id, String zeitpunkt) {
        return new BenachrichtigungEintragDto(id, MeldungsSchluessel.typ(id), "Titel", "Text", zeitpunkt, "/link");
    }

    private void langeKrankheit(BenachrichtigungEintragDto... eintraege) {
        given(langeKrankheitBenachrichtigungen.langeKrankheiten()).willReturn(BenachrichtigungService.Quelle.von(
                "LANGE_KRANKHEIT", "Lange Krankheit", "Stethoscope", "/langzeitkrankmeldungen", List.of(eintraege),
                BenachrichtigungEintragDto::id, e -> e, 5));
    }

    private static BenachrichtigungKategorieDto kategorie(BenachrichtigungZusammenfassungDto summary, String typ) {
        return summary.categories().stream().filter(c -> c.type().equals(typ)).findFirst().orElseThrow();
    }

    private static List<String> ids(BenachrichtigungZusammenfassungDto summary) {
        return summary.recentItems().stream().map(BenachrichtigungEintragDto::id).toList();
    }

    @Test
    @DisplayName("Gemischte Kategorie: Aufgaben und Neuigkeiten getrennt gezählt, zusammen die Gesamtzahl")
    void gemischteKategorie() {
        maxAngemeldet();
        langeKrankheit(eintrag("LK_UMSTELLEN:1:2026-10-01", "2026-10-02"),
                eintrag("LK_LOHNFORTZAHLUNG_ENDET:2:2026-10-09", "2026-10-02"), eintrag("LK_GESPRAECH:3", "2026-10-01"),
                eintrag("LK_GESPRAECH:4", "2026-10-01"));
        given(kalenderEintragRepository.findByDatumBetween(any(), any())).willReturn(List.of(termin(1, "Aufmaß")));
        given(erledigtService.erledigteSchluessel(7L)).willReturn(Set.of("LK_GESPRAECH:4"));

        var summary = service.zusammenfassung(null, MAX);

        assertThat(kategorie(summary, "LANGE_KRANKHEIT").count()).isEqualTo(3);
        assertThat(kategorie(summary, "LANGE_KRANKHEIT").zuTunCount()).isEqualTo(2);
        assertThat(kategorie(summary, "TERMINE").zuTunCount()).isZero();
        assertThat(summary.zuTunCount()).isEqualTo(2);
        assertThat(summary.neuigkeitenCount()).isEqualTo(2);
        assertThat(summary.totalCount()).isEqualTo(4);
        assertThat(summary.recentItems()).allSatisfy(i -> {
            assertThat(i.art()).isNotNull();
            assertThat(i.wegklicken()).isNotNull();
        });
    }

    @Test
    @DisplayName("Nicht geladene Anträge zählen als Aufgaben, auch wenn alle geladenen weggeklickt sind")
    void nichtGeladeneSindAufgaben() {
        maxAngemeldet();
        given(urlaubsantragRepository.findByStatus(any(), any())).willReturn(
                new PageImpl<>(List.of(antrag(1), antrag(2)), PageRequest.of(0, 2), 9));
        given(erledigtService.erledigteSchluessel(7L)).willReturn(Set.of("URLAUBSANTRAG:1", "URLAUBSANTRAG:2"));

        var summary = service.zusammenfassung(null, MAX);

        assertThat(kategorie(summary, "URLAUBSANTRAEGE").zuTunCount()).isEqualTo(7);
        assertThat(summary.zuTunCount()).isEqualTo(7);
        assertThat(summary.neuigkeitenCount()).isZero();
    }

    @Test
    @DisplayName("Kurzfassung einer gemischten Kategorie: Neuigkeiten verdrängen keine Aufgabe")
    void aufgabenZuerstInnerhalbDerGrenze() {
        langeKrankheit(eintrag("LK_LOHNFORTZAHLUNG_ENDET:1:2026-10-09", "2026-10-09"), eintrag("LK_LOHNFORTZAHLUNG_ENDET:2:2026-10-09", "2026-10-08"),
                eintrag("LK_GESPRAECH:3", "2026-10-07"), eintrag("LK_GESPRAECH:4", "2026-10-06"), eintrag("LK_GESPRAECH:5", "2026-10-05"),
                eintrag("LK_GESPRAECH:6", "2026-10-04"));

        var summary = service.zusammenfassung(null, MAX);

        assertThat(ids(summary)).containsExactly("LK_GESPRAECH:3", "LK_GESPRAECH:4", "LK_GESPRAECH:5", "LK_GESPRAECH:6",
                "LK_LOHNFORTZAHLUNG_ENDET:1:2026-10-09");
        assertThat(kategorie(summary, "LANGE_KRANKHEIT").count()).isEqualTo(6);
    }

    @Test
    @DisplayName("Reihenfolge über alle Quellen: Dringendes, Aufgaben, Termine nach Uhrzeit, Neuigkeiten")
    void reihenfolgeUeberAlleQuellen() {
        given(betriebsstatusService.darfSehen(MAX)).willReturn(true);
        given(betriebsstatusService.sicherung()).willReturn(Optional.of(new BetriebsstatusService.Meldung(
                "SICHERUNG:1", "Sicherung fehlgeschlagen", "", LocalDateTime.of(2026, 10, 11, 2, 0))));
        given(betriebsstatusService.nachtupdate()).willReturn(Optional.empty());
        given(urlaubsantragRepository.findByStatus(any(), any())).willReturn(new PageImpl<>(List.of(antrag(1))));
        given(kalenderEintragRepository.findByDatumBetween(any(), any())).willReturn(List.of(
                termin(3, LocalDate.now().plusDays(1), LocalTime.of(14, 0)), termin(4, LocalDate.now().plusDays(1), LocalTime.of(7, 0)),
                ganztags(5, LocalDate.now())));
        langeKrankheit(eintrag("LK_LOHNFORTZAHLUNG_ENDET:2:2026-10-09", "2099-01-01"));

        assertThat(ids(service.zusammenfassung(null, MAX))).containsExactly("SICHERUNG:1", "URLAUBSANTRAG:1",
                "TERMIN:5", "TERMIN:4", "TERMIN:3", "LK_LOHNFORTZAHLUNG_ENDET:2:2026-10-09");
    }

    private static KalenderEintrag termin(long id, LocalDate tag, LocalTime um) {
        KalenderEintrag t = termin(id, "Termin " + id);
        t.setDatum(tag);
        t.setStartZeit(um);
        return t;
    }

    private static KalenderEintrag ganztags(long id, LocalDate tag) {
        KalenderEintrag t = termin(id, tag, null);
        t.setGanztaegig(true);
        return t;
    }

    @Test
    @DisplayName("60er-Grenze der Glocke greift nach der Sortierung: Alte Neuigkeiten fallen heraus, Aufgaben nicht")
    void grenzeTrifftZuerstNeuigkeiten() {
        List<BenachrichtigungEintragDto> viele = new ArrayList<>(LongStream.rangeClosed(1, 70)
                .mapToObj(i -> eintrag("BAUTAGEBUCH:" + i, "2026-12-01T10:%02d".formatted(i % 60))).toList());
        viele.add(eintrag("REKLAMATION:1", "2020-01-01"));
        given(meinUrlaubBenachrichtigungen.meinUrlaub(any())).willReturn(BenachrichtigungService.Quelle.von("MEIN_URLAUB",
                "Viele", "Plane", "/", viele, BenachrichtigungEintragDto::id, e -> e, 100));

        var glocke = service.zusammenfassung(null, MAX);
        var seite = service.zusammenfassung(null, MAX, true);

        assertThat(glocke.recentItems()).hasSize(60);
        assertThat(glocke.recentItems().getFirst().id()).isEqualTo("REKLAMATION:1");
        assertThat(glocke.recentItems()).filteredOn(i -> i.art() == Meldungsart.NEUIGKEIT).hasSize(59);
        assertThat(glocke.totalCount()).isEqualTo(71);
        assertThat(seite.recentItems()).hasSize(71);
    }
}
