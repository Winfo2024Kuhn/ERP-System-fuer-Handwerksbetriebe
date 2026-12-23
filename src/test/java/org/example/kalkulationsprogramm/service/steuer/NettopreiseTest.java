package org.example.kalkulationsprogramm.service.steuer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektResponseDto;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.PreisDokumentZeile;
import org.junit.jupiter.api.Test;

/** Nettopreise von Projekten und Anfragen (Issue #486, Fachregel 8). */
class NettopreiseTest {

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);

    private static ProjektResponseDto projekt(Long id, String brutto) {
        ProjektResponseDto dto = new ProjektResponseDto();
        dto.setId(id);
        dto.setBruttoPreis(brutto == null ? null : new BigDecimal(brutto));
        return dto;
    }

    private static PreisDokumentZeile zeile(long bezug, long id, AusgangsGeschaeftsDokumentTyp typ, Long vorgaenger,
                                            Steuerart art, String netto, String brutto) {
        return new PreisDokumentZeile(bezug, id, typ, vorgaenger,
                vorgaenger == null ? null : AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, false, true, null,
                netto == null ? null : new BigDecimal(netto), brutto == null ? null : new BigDecimal(brutto), art,
                art.getSatz(), netto == null ? "{\"blocks\":[{\"type\":\"SERVICE\",\"quantity\":2,\"price\":50}]}" : null);
    }

    private Nettopreise preise(Steuerart einstellung) {
        return new Nettopreise(dokumente, TestSteuer.ermittlung(einstellung, dokumente));
    }

    @Test
    void dokumentDesPreisesBestimmtDasNetto_sonstDieEinstellung_mitEinerAbfrage() {
        ProjektResponseDto gemischt = projekt(1L, "1190.00");
        ProjektResponseDto ohneBetrag = projekt(2L, "119.00");
        ProjektResponseDto ohneDokument = projekt(3L, "500.00");
        ProjektResponseDto ohnePreis = projekt(4L, null);
        when(dokumente.findePreisDokumenteJeProjekt(List.of(1L, 2L, 3L))).thenReturn(List.of(
                zeile(1, 10, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, Steuerart.REGEL, "1000", "1190"),
                zeile(1, 11, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, 10L, Steuerart.KLEINUNTERNEHMER, "500", "500"),
                zeile(2, 12, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, Steuerart.REGEL, null, null)));

        preise(Steuerart.KLEINUNTERNEHMER).ergaenzeProjekte(List.of(gemischt, ohneBetrag, ohneDokument, ohnePreis));

        assertThat(gemischt.getNettoPreis()).isEqualByComparingTo("1000.00");
        assertThat(ohneBetrag.getNettoPreis()).isEqualByComparingTo("100.00");
        assertThat(ohneDokument.getNettoPreis()).isEqualByComparingTo("500.00");
        assertThat(ohnePreis.getNettoPreis()).isNull();
        verify(dokumente, times(1)).findePreisDokumenteJeProjekt(any());
    }

    @Test
    void ohnePreiseGibtEsKeineAbfrage() {
        preise(Steuerart.REGEL).ergaenzeProjekte(List.of(projekt(1L, null)));

        verify(dokumente, never()).findePreisDokumenteJeProjekt(any());
    }

    @Test
    void anfragenBekommenIhrenNettobetrag_mitEinerAbfrage() {
        AnfrageResponseDto ohneDokument = anfrage(9L, "119.00");
        AnfrageResponseDto kleinunternehmer = anfrage(8L, "300.00");
        when(dokumente.findePreisDokumenteJeAnfrage(List.of(9L, 8L))).thenReturn(List.of(
                zeile(8, 20, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, Steuerart.KLEINUNTERNEHMER, "300", "300")));

        preise(Steuerart.REGEL).ergaenzeAnfragen(List.of(ohneDokument, kleinunternehmer));

        assertThat(ohneDokument.getBetragNetto()).isEqualByComparingTo("100.00");
        assertThat(kleinunternehmer.getBetragNetto()).isEqualByComparingTo("300.00");
        verify(dokumente, times(1)).findePreisDokumenteJeAnfrage(any());
    }

    private static AnfrageResponseDto anfrage(Long id, String betrag) {
        AnfrageResponseDto anfrage = new AnfrageResponseDto();
        anfrage.setId(id);
        anfrage.setBetrag(new BigDecimal(betrag));
        return anfrage;
    }

    @Test
    void auswertungenVertragenFehlendeUndDoppelteIds() {
        when(dokumente.findePreisDokumenteJeProjekt(List.of(1L))).thenReturn(List.of(
                zeile(1, 10, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, Steuerart.KLEINUNTERNEHMER, "100", "100")));

        ProjektNettopreise netto = preise(Steuerart.REGEL).fuerProjekte(Arrays.asList(1L, null, 1L));

        assertThat(netto.fuer(1L, new BigDecimal("100"))).isEqualByComparingTo("100");
        assertThat(netto.fuer(null, new BigDecimal("119"))).isEqualByComparingTo("100");
        assertThat(netto.fuer(77L, new BigDecimal("119"))).isEqualByComparingTo("100");
    }
}
