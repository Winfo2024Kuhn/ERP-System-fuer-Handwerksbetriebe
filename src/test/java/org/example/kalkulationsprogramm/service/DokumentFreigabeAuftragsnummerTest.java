package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektErstellenDto;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.service.nummern.NummernRegelWerte;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/** Nimmt ein Kunde online an, entsteht der Auftrag von selbst – seine Nummer folgt der Einstellung. */
class DokumentFreigabeAuftragsnummerTest {

    private final AnfrageRepository anfragen = mock(AnfrageRepository.class);
    private final ProjektManagementService projekte = mock(ProjektManagementService.class);
    private final TestNummern nummern = new TestNummern();
    private final Kunde kunde = new Kunde();
    private DokumentFreigabeService service;

    @BeforeEach
    void setUp() {
        service = new DokumentFreigabeService(null, null, null, null, mock(AusgangsGeschaeftsDokumentService.class), null, null,
                null, projekte, anfragen, null, null, nummern.auftraegeNummern);
        kunde.setId(3L);
        kunde.setKundennummer("1042");
        Anfrage anfrage = new Anfrage();
        anfrage.setKunde(kunde);
        when(anfragen.findById(9L)).thenReturn(Optional.of(anfrage));
    }

    private ProjektErstellenDto angelegt() {
        ReflectionTestUtils.invokeMethod(service, "erzeugeAutoProjektAusAnfrage", 9L);
        ArgumentCaptor<ProjektErstellenDto> dto = ArgumentCaptor.forClass(ProjektErstellenDto.class);
        verify(projekte).erstelleProjekt(dto.capture(), any(), any(), any(), any(), any(), any());
        return dto.getValue();
    }

    private void eigenesMusterMitKundennummer() {
        nummern.regel(new NummernRegelWerte(NummernBereich.AUFTRAG, NummernFormat.MUSTER, "{KN}-{NR}", "", "",
                NummernZeitraum.NIE, NummernZaehlbereich.KUNDE, 1, false, Map.of()));
    }

    @Test
    void mitgelieferteNummerWieBisher() {
        LocalDate heute = LocalDate.now();
        assertThat(angelegt().getAuftragsnummer()).isEqualTo("%d/%02d/00100".formatted(heute.getYear(), heute.getMonthValue()));
    }

    @Test
    void eigenesMusterVergibtDerServerBeimSpeichern() {
        eigenesMusterMitKundennummer();
        assertThat(angelegt().getAuftragsnummerAutomatisch()).isTrue();
    }

    @Test
    void ohneBrauchbareKundennummerScheitertDieAnnahmeNicht() {
        eigenesMusterMitKundennummer();
        kunde.setKundennummer(" ");
        ProjektErstellenDto dto = angelegt();
        assertThat(dto.getAuftragsnummerAutomatisch()).isNotEqualTo(Boolean.TRUE);
        assertThat(dto.getAuftragsnummer()).isNotBlank();
    }
}
