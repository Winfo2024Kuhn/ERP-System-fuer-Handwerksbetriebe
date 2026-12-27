package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageFunnelRequestDto;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.ansprechpartner.KundeAnsprechpartnerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Kunde zu einer Website-Anfrage: Bestandskunde per E-Mail oder neuer Kunde, mit Kundenart. */
class AnfrageFunnelKundeTest {

    private KundeRepository kundeRepository;
    private KundennummerService kundennummerService;
    private KundeAnsprechpartnerService ansprechpartner;
    private AnfrageFunnelKunde funnelKunde;

    @BeforeEach
    void setUp() {
        kundeRepository = mock(KundeRepository.class);
        kundennummerService = mock(KundennummerService.class);
        ansprechpartner = mock(KundeAnsprechpartnerService.class);
        given(kundeRepository.save(any(Kunde.class))).willAnswer(inv -> inv.getArgument(0));
        given(kundennummerService.reserviereNaechsteKundennummer()).willReturn("1042");
        funnelKunde = new AnfrageFunnelKunde(kundeRepository, kundennummerService, ansprechpartner);
    }

    private static AnfrageFunnelRequestDto dto(String kundenart, String firmenname) {
        AnfrageFunnelRequestDto dto = new AnfrageFunnelRequestDto();
        dto.setVorname(" Max ");
        dto.setNachname("Mustermann ");
        dto.setEmail("max@example.de");
        dto.setKundenart(kundenart);
        dto.setFirmenname(firmenname);
        dto.setProjektAnschrift("Musterweg 7, 54321 Beispielstadt");
        dto.setRechnungsAnschriftGleichProjekt(true);
        return dto;
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "PRIVAT", "unbekannt", "<script>alert(1)</script>" })
    void neuerPrivatkundeOhneOderMitUnbekannterArt(String kundenart) {
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of());

        Kunde kunde = funnelKunde.findeOderErstelle(dto(kundenart, "Muster GmbH"), "max@example.de");

        assertThat(kunde.getKundenart()).isEqualTo(KundenArt.PRIVAT);
        assertThat(kunde.getName()).isEqualTo("Max Mustermann");
        verify(ansprechpartner).legeErstenAn(kunde, "Max", "Mustermann");
        assertThat(kunde.getKundennummer()).isEqualTo("1042");
        assertThat(kunde.getStrasse()).isEqualTo("Musterweg 7");
        assertThat(kunde.getPlz()).isEqualTo("54321");
        assertThat(kunde.getOrt()).isEqualTo("Beispielstadt");
        assertThat(kunde.getKundenEmails()).containsExactly("max@example.de");
    }

    @ParameterizedTest
    @ValueSource(strings = { "FIRMA", "firma", "OEFFENTLICH" })
    void neuerGeschaeftskundeHeisstWieDieFirma(String kundenart) {
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of());

        Kunde kunde = funnelKunde.findeOderErstelle(dto(kundenart, "  Muster Bau GmbH "), "max@example.de");

        assertThat(kunde.getKundenart()).isEqualTo(KundenArt.ausText(kundenart));
        assertThat(kunde.getName()).isEqualTo("Muster Bau GmbH");
        verify(ansprechpartner).legeErstenAn(kunde, "Max", "Mustermann");
        assertThat(kunde.getUstIdNr()).isNull();
        assertThat(kunde.getLeitwegId()).isNull();
    }

    @Test
    void bestandskundeBehaeltSeineArtUndSeinenNamen() {
        Kunde bestand = new Kunde();
        bestand.setId(7L);
        bestand.setName("Max Mustermann");
        bestand.setKundenart(KundenArt.PRIVAT);
        bestand.setKundenEmails(new ArrayList<>(List.of("max@example.de")));
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de")).willReturn(List.of(bestand));

        Kunde kunde = funnelKunde.findeOderErstelle(dto("FIRMA", "Muster Bau GmbH"), "max@example.de");

        assertThat(kunde).isSameAs(bestand);
        assertThat(kunde.getKundenart()).isEqualTo(KundenArt.PRIVAT);
        assertThat(kunde.getName()).isEqualTo("Max Mustermann");
        verify(kundennummerService, never()).reserviereNaechsteKundennummer();
        verifyNoInteractions(ansprechpartner);
    }

    @Test
    void kundeMitEigenerAdresseGehtVorKundeMitDieserAdresseBeimAnsprechpartner() {
        Kunde nurUeberAnsprechpartner = new Kunde();
        nurUeberAnsprechpartner.setId(3L);
        Kunde eigene = new Kunde();
        eigene.setId(7L);
        eigene.setKundenEmails(new ArrayList<>(List.of("Max@example.de")));
        given(kundeRepository.findByKundenEmailIgnoreCase("max@example.de"))
                .willReturn(List.of(nurUeberAnsprechpartner, eigene));

        assertThat(funnelKunde.findeOderErstelle(dto("PRIVAT", null), "max@example.de")).isSameAs(eigene);
    }
}
