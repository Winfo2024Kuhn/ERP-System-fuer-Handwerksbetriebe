package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektErstellenDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektResponseDto;
import org.example.kalkulationsprogramm.mapper.ProjektMapper;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.nummern.AuftragsnummerVorschau;
import org.example.kalkulationsprogramm.service.nummern.NummernKunde;
import org.example.kalkulationsprogramm.service.nummern.NummernRegelWerte;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Projekt anlegen mit eigenem Muster: Die Nummer vergibt der Server erst beim Speichern. */
class ProjektAuftragsnummerAutomatischTest {

    private final ProjektRepository projekte = mock(ProjektRepository.class);
    private final KundeRepository kunden = mock(KundeRepository.class);
    private final ProjektPersistenceService speicher = mock(ProjektPersistenceService.class);
    private final ProjektMapper mapper = mock(ProjektMapper.class);
    private final TestNummern nummern = new TestNummern(projekte, mock(AusgangsGeschaeftsDokumentRepository.class),
            mock(AnfrageRepository.class));
    private ProjektManagementService service;

    @BeforeEach
    void setUp() {
        service = new ProjektManagementService(projekte, stumm(), stumm(), stumm(), kunden, stumm(), mapper, stumm(), stumm(),
                stumm(), stumm(), stumm(), speicher, stumm(), stumm(), stumm(), stumm(), stumm(), stumm(), nummern.auftraegeNummern);
        Kunde kunde = new Kunde();
        kunde.setId(10L);
        kunde.setName("Max Mustermann");
        kunde.setKundennummer("1042");
        when(kunden.findById(10L)).thenReturn(Optional.of(kunde));
        when(mapper.toProjektResponseDto(any())).thenReturn(new ProjektResponseDto());
        when(speicher.saveProjektWithRetry(any())).thenAnswer(i -> i.getArgument(0));
        when(projekte.findById(any())).thenReturn(Optional.of(new Projekt()));
    }

    /** Mitarbeiter-Klasse, die hier nichts beiträgt. */
    @SafeVarargs
    private static <T> T stumm(T... typ) {
        return mock(typ);
    }

    private void eigenesMuster() {
        nummern.regel(new NummernRegelWerte(NummernBereich.AUFTRAG, NummernFormat.MUSTER, "{JJJJ}-{KN}-{NR}", "", "",
                NummernZeitraum.JAHR, NummernZaehlbereich.KUNDE, 1, false, Map.of()));
    }

    private static ProjektErstellenDto dto(Boolean automatisch, Long kundeId, String nummer) {
        ProjektErstellenDto dto = new ProjektErstellenDto();
        dto.setBauvorhaben("Geländer");
        dto.setAnlegedatum(LocalDate.of(2025, 5, 6));
        dto.setKundenId(kundeId);
        dto.setKunde("Max Mustermann");
        dto.setKundennummer("1042");
        dto.setAuftragsnummer(nummer);
        dto.setAuftragsnummerAutomatisch(automatisch);
        dto.setKundenEmails(List.of());
        return dto;
    }

    private String gespeicherteNummer(ProjektErstellenDto dto) {
        service.erstelleProjekt(dto, null, null, null, null, null, null);
        ArgumentCaptor<Projekt> projekt = ArgumentCaptor.forClass(Projekt.class);
        verify(speicher).saveProjektWithRetry(projekt.capture());
        return projekt.getValue().getAuftragsnummer();
    }

    @Test
    void serverVergibtNachAnlagedatumUndIgnoriertDieGesendeteNummer() {
        eigenesMuster();
        assertThat(gespeicherteNummer(dto(true, 10L, "2025-1042-99"))).isEqualTo("2025-1042-1");
    }

    @Test
    void vonHandEingetragenBleibtMoeglich() {
        eigenesMuster();
        assertThat(gespeicherteNummer(dto(false, 10L, "VON-HAND-7"))).isEqualTo("VON-HAND-7");
    }

    @Test
    void imMitgeliefertenFormatZaehltDieGesendeteNummer() {
        assertThat(gespeicherteNummer(dto(true, 10L, "2025/05/00300"))).isEqualTo("2025/05/00300");
    }

    @Test
    void ohneKundenKlareMeldungUndNichtsGespeichert() {
        eigenesMuster();
        assertThatThrownBy(() -> service.erstelleProjekt(dto(true, null, null), null, null, null, null, null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo("Bitte zuerst einen Kunden auswählen.");
                });
        verify(speicher, never()).saveProjektWithRetry(any());
    }

    @Test
    void vorschauFuerDenDialog() {
        AuftragsnummerVorschau vorschau = new AuftragsnummerVorschau(nummern.auftraegeNummern, kunden);
        assertThat(vorschau.eigenesMuster()).isFalse();
        eigenesMuster();
        when(projekte.existsByAuftragsnummer(anyString())).thenReturn(false);
        LocalDate tag = LocalDate.of(2026, 12, 23);
        assertThat(vorschau.eigenesMuster()).isTrue();
        assertThat(vorschau.zu(tag, 10L)).isEqualTo(new AuftragsnummerVorschau.Ergebnis("2026-1042-1", null));
        assertThat(vorschau.zu(tag, null))
                .isEqualTo(new AuftragsnummerVorschau.Ergebnis("", "Bitte zuerst einen Kunden auswählen."));
    }

    @Test
    void beimAendernVergibtDerServerNieEineNeueNummer() {
        eigenesMuster();
        Projekt bestehend = new Projekt();
        bestehend.setId(5L);
        bestehend.setAuftragsnummer("2025-1042-1");
        when(projekte.findById(5L)).thenReturn(Optional.of(bestehend));

        ProjektErstellenDto unveraendert = dto(true, 10L, "2025-1042-1");
        unveraendert.setBauvorhaben("Geländer und Tor");
        service.aktualisiereProjekt(5L, unveraendert, null, null, null, null, null);
        assertThat(bestehend.getBauvorhaben()).isEqualTo("Geländer und Tor");
        assertThat(bestehend.getAuftragsnummer()).isEqualTo("2025-1042-1");

        service.aktualisiereProjekt(5L, dto(true, 10L, null), null, null, null, null, null);
        assertThat(bestehend.getAuftragsnummer()).isEqualTo("2025-1042-1");
        // und es ist auch keine verbraucht
        assertThat(nummern.auftraegeNummern.voraussichtlich(LocalDate.of(2025, 5, 6), NummernKunde.von(kunden.findById(10L).orElseThrow())))
                .isEqualTo("2025-1042-1");
    }
}
