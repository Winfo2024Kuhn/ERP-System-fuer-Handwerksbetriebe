package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageListenFilter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageSeiteResponseDto;
import org.example.kalkulationsprogramm.mapper.AnfrageDtoMapper;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.steuer.Nettopreise;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;

/** Suche und Seitenliste der Anfragen ({@link AnfrageSuche}). */
class AnfrageSucheTest {

    private AnfrageSuche neueSuche(AnfrageRepository anfrageRepository) {
        return neueSuche(anfrageRepository, mock(DokumentFreigabeService.class));
    }

    private AnfrageSuche neueSuche(AnfrageRepository anfrageRepository,
            DokumentFreigabeService dokumentFreigabeService) {
        AnfrageDtoMapper mapper = new AnfrageDtoMapper(mock(AnfrageDokumentRepository.class),
                mock(AusgangsGeschaeftsDokumentService.class), TestSteuer.nettopreise(Steuerart.REGEL));
        return new AnfrageSuche(anfrageRepository, dokumentFreigabeService, mapper);
    }

    private List<Long> ids(List<AnfrageResponseDto> treffer) {
        return treffer.stream().map(AnfrageResponseDto::getId).toList();
    }

    private Anfrage mitProjekt(Anfrage anfrage) {
        Projekt p = new Projekt();
        p.setId(99L);
        anfrage.setProjekt(p);
        return anfrage;
    }

    @Test
    void sucheOhneFilterLiefertAlleUndOhneProjektNurOffene() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        Anfrage offen = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage zugeordnet = mitProjekt(anfrageMit(2L, LocalDateTime.of(2024, 2, 1, 0, 0)));
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(offen, zugeordnet));
        AnfrageSuche service = neueSuche(anfrageRepository);

        assertThat(ids(service.suche(null, null, null, null, null, false))).containsExactly(1L, 2L);
        assertThat(ids(service.suche(null, "  ", "", null, "   ", true))).containsExactly(1L);
        assertThat(service.suche(null, null, null, null, null, true).getFirst().getKundenName())
                .isEqualTo("Max Mustermann 1");
    }

    @Test
    void sucheMitFreitextFiltertNachJahrUndProjekt() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        Anfrage im2024 = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        im2024.setAnlegedatum(LocalDate.of(2024, 5, 1));
        Anfrage im2025 = anfrageMit(2L, LocalDateTime.of(2025, 1, 1, 0, 0));
        im2025.setAnlegedatum(LocalDate.of(2025, 5, 1));
        Anfrage ohneDatum = anfrageMit(3L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage mitProjekt = mitProjekt(anfrageMit(4L, LocalDateTime.of(2024, 1, 1, 0, 0)));
        mitProjekt.setAnlegedatum(LocalDate.of(2024, 6, 1));
        when(anfrageRepository.searchByBauvorhabenOrKundeOrEmail("'; DROP TABLE anfrage; --"))
                .thenReturn(List.of(im2024, im2025, ohneDatum, mitProjekt));
        AnfrageSuche service = neueSuche(anfrageRepository);

        assertThat(ids(service.suche(null, null, null, null, " '; DROP TABLE anfrage; -- ", false)))
                .containsExactly(1L, 2L, 3L, 4L);
        assertThat(ids(service.suche(2024, "ignoriert", null, null, "'; DROP TABLE anfrage; --", false)))
                .containsExactly(1L, 4L);
        assertThat(ids(service.suche(2024, null, null, null, "'; DROP TABLE anfrage; --", true)))
                .containsExactly(1L);
    }

    @Test
    void sucheMitFeldfilternFragtDieDatenbankMitBereinigtenWerten() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        Anfrage offen = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage zugeordnet = mitProjekt(anfrageMit(2L, LocalDateTime.of(2024, 2, 1, 0, 0)));
        when(anfrageRepository.search("Max Mustermann", null, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31),
                "AN-1")).thenReturn(List.of(offen, zugeordnet));
        AnfrageSuche service = neueSuche(anfrageRepository);

        assertThat(ids(service.suche(2024, " Max Mustermann ", " ", "AN-1", null, false))).containsExactly(1L, 2L);
        assertThat(ids(service.suche(2024, "Max Mustermann", null, "AN-1", "", true))).containsExactly(1L);
        verify(anfrageRepository, never()).findAllWithKundenEmails();
    }

    @Test
    void verfuegbareAnlegeJahreOhneTrefferIstLeer() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        when(anfrageRepository.findDistinctAnlegedatumJahre()).thenReturn(null);
        assertThat(neueSuche(anfrageRepository).verfuegbareAnlegeJahre()).isEmpty();

        when(anfrageRepository.findDistinctAnlegedatumJahre()).thenReturn(List.of(2026, 2025));
        assertThat(neueSuche(anfrageRepository).verfuegbareAnlegeJahre()).containsExactly(2026, 2025);
    }


    private Anfrage anfrageMit(long id, LocalDateTime createdAt) {
        Anfrage a = new Anfrage();
        a.setId(id);
        Kunde k = new Kunde();
        k.setName("Max Mustermann " + id);
        a.setKunde(k);
        a.setCreatedAt(createdAt);
        return a;
    }

    @Test
    void sucheSeitePaginiertUndLiefertGesamt() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageSuche service = neueSuche(anfrageRepository);

        List<Anfrage> dreizehn = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            dreizehn.add(anfrageMit(i + 1, LocalDateTime.of(2024, 1, 1, 0, 0).plusHours(i)));
        }
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(dreizehn);

        AnfrageSeiteResponseDto seite = service.sucheSeiteGefiltert(null, null, null, null, null, false, null, 0, 12);

        assertThat(seite.gesamt()).isEqualTo(13);
        assertThat(seite.seite()).isZero();
        assertThat(seite.seitenGroesse()).isEqualTo(12);
        assertThat(seite.anfragen()).hasSize(12);
    }

    @Test
    void sucheSeiteAusserhalbBereichLiefertLeerenSliceMitKorrektemGesamt() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageSuche service = neueSuche(anfrageRepository);

        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(
                anfrageMit(1, LocalDateTime.of(2024, 1, 1, 0, 0)),
                anfrageMit(2, LocalDateTime.of(2024, 1, 2, 0, 0))));

        AnfrageSeiteResponseDto seite = service.sucheSeiteGefiltert(null, null, null, null, null, false, null, 5, 12);

        assertThat(seite.anfragen()).isEmpty();
        assertThat(seite.gesamt()).isEqualTo(2);
        assertThat(seite.seite()).isEqualTo(5);
    }

    @Test
    void sucheSeiteSortiertNeuesteZuerst() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageSuche service = neueSuche(anfrageRepository);

        Anfrage alt = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage neu = anfrageMit(2L, LocalDateTime.of(2024, 6, 1, 0, 0));
        Anfrage mittel = anfrageMit(3L, LocalDateTime.of(2024, 3, 1, 0, 0));
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(alt, neu, mittel));

        AnfrageSeiteResponseDto seite = service.sucheSeiteGefiltert(null, null, null, null, null, false, null, 0, 12);

        assertThat(seite.anfragen()).extracting(AnfrageResponseDto::getId)
                .containsExactly(2L, 3L, 1L);
    }

    @Test
    void sucheSeiteFiltertAnfragenMitProjektWennNurOhneProjekt() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        AnfrageSuche service = neueSuche(anfrageRepository);

        Anfrage offen = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage zugeordnet = anfrageMit(2L, LocalDateTime.of(2024, 2, 1, 0, 0));
        Projekt p = new Projekt();
        p.setId(99L);
        zugeordnet.setProjekt(p);
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(offen, zugeordnet));

        AnfrageSeiteResponseDto seite = service.sucheSeiteGefiltert(null, null, null, null, null, true, null, 0, 12);

        assertThat(seite.gesamt()).isEqualTo(1);
        assertThat(seite.anfragen()).extracting(AnfrageResponseDto::getId).containsExactly(1L);
    }

    /**
     * Kernfall des Bugfixes: Der Angebots-Status-Filter muss VOR der Paginierung greifen.
     * Sonst bleibt ein Treffer, der erst auf Seite 2 liegt, für den Nutzer unsichtbar.
     */
    @Test
    void sucheSeiteFiltertNachFreigabeStatusVorDerPaginierung() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DokumentFreigabeService dokumentFreigabeService = mock(DokumentFreigabeService.class);
        AnfrageSuche service = neueSuche(anfrageRepository, dokumentFreigabeService);

        List<Anfrage> vierzehn = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            vierzehn.add(anfrageMit(i + 1, LocalDateTime.of(2024, 1, 1, 0, 0).plusHours(i)));
        }
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(vierzehn);
        // Anfrage 1 ist die älteste und läge bei Seitengröße 12 auf Seite 2.
        when(dokumentFreigabeService.findJuengsteProAnfrage(anyList()))
                .thenReturn(java.util.Map.of(1L, freigabeMit(FreigabeStatus.PENDING)));

        AnfrageSeiteResponseDto seite = service.sucheSeiteGefiltert(null, null, null, null, null, false,
                AnfrageListenFilter.nurFreigabe("pending"), 0, 12);

        assertThat(seite.gesamt()).isEqualTo(1);
        assertThat(seite.anfragen()).extracting(AnfrageResponseDto::getId).containsExactly(1L);
    }

    @Test
    void sucheSeiteBehandeltExpiredUndRevokedAlsAbgelaufen() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DokumentFreigabeService dokumentFreigabeService = mock(DokumentFreigabeService.class);
        AnfrageSuche service = neueSuche(anfrageRepository, dokumentFreigabeService);

        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(
                anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0)),
                anfrageMit(2L, LocalDateTime.of(2024, 1, 2, 0, 0)),
                anfrageMit(3L, LocalDateTime.of(2024, 1, 3, 0, 0))));
        when(dokumentFreigabeService.findJuengsteProAnfrage(anyList())).thenReturn(java.util.Map.of(
                1L, freigabeMit(FreigabeStatus.EXPIRED),
                2L, freigabeMit(FreigabeStatus.REVOKED),
                3L, freigabeMit(FreigabeStatus.ACCEPTED)));

        AnfrageSeiteResponseDto seite = service.sucheSeiteGefiltert(null, null, null, null, null, false,
                AnfrageListenFilter.nurFreigabe("expired"), 0, 12);

        assertThat(seite.gesamt()).isEqualTo(2);
        assertThat(seite.anfragen()).extracting(AnfrageResponseDto::getId).containsExactly(2L, 1L);
    }

    @Test
    void sucheSeiteIgnoriertUnbekanntenUndLeerenFreigabeFilter() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        DokumentFreigabeService dokumentFreigabeService = mock(DokumentFreigabeService.class);
        AnfrageSuche service = neueSuche(anfrageRepository, dokumentFreigabeService);

        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of(
                anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0)),
                anfrageMit(2L, LocalDateTime.of(2024, 1, 2, 0, 0))));

        assertThat(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                AnfrageListenFilter.nurFreigabe("all"), 0, 12).gesamt())
                .isEqualTo(2);
        assertThat(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                AnfrageListenFilter.nurFreigabe("'; DROP TABLE anfrage; --"), 0, 12)
                .gesamt()).isEqualTo(2);
        assertThat(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                AnfrageListenFilter.nurFreigabe("   "), 0, 12).gesamt())
                .isEqualTo(2);
        verify(dokumentFreigabeService, never()).findJuengsteProAnfrage(anyList());
    }

    private AnfrageSuche sucheMitDreiAnfragen(AnfrageRepository anfrageRepository) {
        Anfrage offenWebseite = anfrageMit(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        Anfrage beendetManuell = anfrageMit(2L, LocalDateTime.of(2024, 1, 2, 0, 0));
        beendetManuell.setAbgeschlossen(true);
        Anfrage offenManuell = anfrageMit(3L, LocalDateTime.of(2024, 1, 3, 0, 0));
        when(anfrageRepository.findAllWithKundenEmails())
                .thenReturn(List.of(offenWebseite, beendetManuell, offenManuell));
        when(anfrageRepository.findFunnelAnfrageIds(AnfrageFunnelService.SYSTEM_MITARBEITER_KENNUNG))
                .thenReturn(List.of(1L));
        return neueSuche(anfrageRepository);
    }

    private List<Long> ids(AnfrageSeiteResponseDto seite) {
        return ids(seite.anfragen());
    }

    @Test
    void sucheSeiteGefiltertNachStatus() {
        AnfrageSuche service = sucheMitDreiAnfragen(mock(AnfrageRepository.class));

        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, "offen", null, null), 0, 12))).containsExactly(3L, 1L);
        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, "BEENDET", null, null), 0, 12))).containsExactly(2L);
        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, "alle", null, null), 0, 12))).containsExactly(3L, 2L, 1L);
    }

    @Test
    void sucheSeiteGefiltertNachHerkunftUndMarkiertWebseite() {
        AnfrageSuche service = sucheMitDreiAnfragen(mock(AnfrageRepository.class));

        AnfrageSeiteResponseDto webseite = service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, null, "webseite", null), 0, 12);
        assertThat(ids(webseite)).containsExactly(1L);
        assertThat(webseite.anfragen().get(0).getAusWebseite()).isTrue();

        AnfrageSeiteResponseDto manuell = service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, null, "manuell", null), 0, 12);
        assertThat(ids(manuell)).containsExactly(3L, 2L);
        assertThat(manuell.anfragen()).extracting(AnfrageResponseDto::getAusWebseite).containsOnly(false);
    }

    @Test
    void sucheSeiteGefiltertSortiertNachAnlegezeitpunkt() {
        AnfrageSuche service = sucheMitDreiAnfragen(mock(AnfrageRepository.class));

        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, null, null, "alt"), 0, 12))).containsExactly(1L, 2L, 3L);
        // Unbekannte Werte fallen auf „neueste zuerst" und „nicht einschränken" zurück.
        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, "<script>alert(1)</script>", "'; DROP TABLE anfrage; --", "x"), 0, 12)))
                .containsExactly(3L, 2L, 1L);
        assertThat(ids(service.sucheSeiteGefiltert(null, null, null, null, null, false, null, 0, 12)))
                .containsExactly(3L, 2L, 1L);
    }

    @Test
    void sucheSeiteGefiltertFragtWebseitenIdsNurBeiTreffernAb() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        when(anfrageRepository.findAllWithKundenEmails()).thenReturn(List.of());
        AnfrageSuche service = neueSuche(anfrageRepository);

        assertThat(service.sucheSeiteGefiltert(null, null, null, null, null, false,
                new AnfrageListenFilter(null, null, "webseite", null), 0, 12).gesamt()).isZero();
        verify(anfrageRepository, never()).findFunnelAnfrageIds(org.mockito.ArgumentMatchers.anyString());
    }

    private DokumentFreigabe freigabeMit(FreigabeStatus status) {
        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setStatus(status);
        return freigabe;
    }

    @Test
    void sucheLaedtDieDokumenteFuerAlleTrefferInEinerAbfrage() {
        AnfrageRepository anfrageRepository = mock(AnfrageRepository.class);
        List<Anfrage> viele = java.util.stream.LongStream.rangeClosed(1, 30)
                .mapToObj(id -> anfrageMit(id, LocalDateTime.of(2024, 1, 1, 0, 0))).toList();
        viele.forEach(a -> a.setBetrag(new BigDecimal("119.00")));
        when(anfrageRepository.searchByBauvorhabenOrKundeOrEmail("Tor")).thenReturn(viele);
        AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
        AnfrageSuche service = new AnfrageSuche(anfrageRepository, mock(DokumentFreigabeService.class),
                new AnfrageDtoMapper(mock(AnfrageDokumentRepository.class), mock(AusgangsGeschaeftsDokumentService.class),
                        new Nettopreise(dokumente, TestSteuer.ermittlung(Steuerart.REGEL, dokumente))));

        assertThat(service.suche(null, null, null, null, "Tor", false)).hasSize(30)
                .allSatisfy(a -> assertThat(a.getBetragNetto()).isEqualByComparingTo("100.00"));

        verify(dokumente, times(1)).findePreisDokumenteJeAnfrage(org.mockito.ArgumentMatchers.any());
    }
}
