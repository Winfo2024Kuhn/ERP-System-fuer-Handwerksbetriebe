package org.example.kalkulationsprogramm.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Anrede;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.junit.jupiter.api.Test;

/** Antwort-DTO einer Anfrage ({@link AnfrageDtoMapper}). */
class AnfrageDtoMapperTest {

    private final AnfrageDokumentRepository dokumente = mock(AnfrageDokumentRepository.class);
    private final AusgangsGeschaeftsDokumentService ausgangsDokumente = mock(AusgangsGeschaeftsDokumentService.class);
    private final AnfrageDtoMapper mapper = new AnfrageDtoMapper(dokumente, ausgangsDokumente, TestSteuer.nettopreise(Steuerart.REGEL));

    private Anfrage anfrage() {
        Kunde kunde = new Kunde();
        kunde.setId(7L);
        kunde.setName("Max Mustermann");
        kunde.setKundennummer("K-1");
        kunde.setKundenEmails(new java.util.ArrayList<>(List.of("max@example.com")));
        kunde.setAnrede(Anrede.HERR);
        Anfrage anfrage = new Anfrage();
        anfrage.setId(5L);
        anfrage.setKunde(kunde);
        anfrage.setBauvorhaben("<script>alert(1)</script>");
        anfrage.setAnlegedatum(LocalDate.of(2026, 10, 1));
        anfrage.getKundenEmails().addAll(List.of("max@example.com", "buero@example.com"));
        return anfrage;
    }

    private AnfrageGeschaeftsdokument dokument(String art, String nummer) {
        AnfrageGeschaeftsdokument doc = new AnfrageGeschaeftsdokument();
        doc.setId(11L);
        doc.setGeschaeftsdokumentart(art);
        doc.setDokumentid(nummer);
        return doc;
    }

    @Test
    void uebernimmtKundeUndFuehrtEmailsOhneDoppelteZusammen() {
        AnfrageResponseDto dto = mapper.zuDto(anfrage());

        assertThat(dto.getId()).isEqualTo(5L);
        assertThat(dto.getKundenId()).isEqualTo(7L);
        assertThat(dto.getKundenName()).isEqualTo("Max Mustermann");
        assertThat(dto.getKundennummer()).isEqualTo("K-1");
        assertThat(dto.getKundenAnrede()).isEqualTo("HERR");
        assertThat(dto.getKundenEmails()).containsExactly("max@example.com", "buero@example.com");
        assertThat(dto.getBauvorhaben()).isEqualTo("<script>alert(1)</script>");
        assertThat(dto.getAnlegedatum()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(dto.getProjektId()).isNull();
        assertThat(dto.getAnfragesnummer()).isNull();
    }

    @Test
    void ohneKundeUndMitProjekt() {
        Anfrage anfrage = new Anfrage();
        anfrage.setId(5L);
        Projekt projekt = new Projekt();
        projekt.setId(9L);
        anfrage.setProjekt(projekt);

        AnfrageResponseDto dto = mapper.zuDto(anfrage);

        assertThat(dto.getKundenId()).isNull();
        assertThat(dto.getKundenEmails()).isNull();
        assertThat(dto.getProjektId()).isEqualTo(9L);
    }

    @Test
    void anfragesnummerAusHochgeladenemAnfrageDokument() {
        when(dokumente.findByAnfrageId(5L)).thenReturn(List.of(dokument("Angebot", "ANG-1"),
                dokument("Anfrage", "ANF-7")));

        assertThat(mapper.zuDto(anfrage()).getAnfragesnummer()).isEqualTo("ANF-7");
    }

    @Test
    void anfragesnummerAusAusgangsdokumentHatVorrang() {
        when(dokumente.findByAnfrageId(5L)).thenReturn(List.of(dokument("Anfrage", "ANF-7")));
        when(ausgangsDokumente.resolveAnfragesnummer(5L)).thenReturn("ANG-123");

        assertThat(mapper.zuDto(anfrage()).getAnfragesnummer()).isEqualTo("ANG-123");
    }
}
