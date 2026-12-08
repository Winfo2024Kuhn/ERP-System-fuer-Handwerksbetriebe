package org.example.kalkulationsprogramm.service.festekosten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.FesteKosten;
import org.example.kalkulationsprogramm.domain.FesteKostenRhythmus;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenDto;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenEingabe;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.FesteKostenRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.server.ResponseStatusException;

class FesteKostenServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private final FesteKostenRepository repo = mock(FesteKostenRepository.class);
    private final Clock uhr = Clock.fixed(ZonedDateTime.of(2026, 12, 8, 10, 0, 0, 0, ZONE).toInstant(), ZONE);
    private final FesteKostenService service = new FesteKostenService(repo, uhr);

    private static FesteKostenEingabe eingabe(String betrag, String rhythmus, Long version) {
        return new FesteKostenEingabe("  Werkstattmiete ", new BigDecimal(betrag), rhythmus, "RAUM", "2026-01", null,
                "4210", version);
    }

    private static FesteKosten eintrag(long id, String betrag, FesteKostenRhythmus rhythmus, String ab, String bis) {
        FesteKosten f = new FesteKosten();
        f.setId(id);
        f.setBezeichnung("Versicherung");
        f.setBetrag(new BigDecimal(betrag));
        f.setRhythmus(rhythmus);
        f.setKostengruppe(BwaKostengruppe.VERSICHERUNG_BEITRAG);
        f.setAbMonat(LocalDate.parse(ab));
        f.setBisMonat(bis == null ? null : LocalDate.parse(bis));
        f.setVersion(3L);
        return f;
    }

    @Test
    void anlegenSpeichertGepruefteWerteUndLiefertMonatsbetrag() {
        when(repo.save(any())).thenAnswer(a -> {
            FesteKosten f = a.getArgument(0);
            f.setId(7L);
            f.setVersion(0L);
            return f;
        });

        FesteKostenDto dto = service.anlegen(eingabe("1200.00", "JAEHRLICH", null));

        ArgumentCaptor<FesteKosten> gespeichert = ArgumentCaptor.forClass(FesteKosten.class);
        verify(repo).save(gespeichert.capture());
        assertThat(gespeichert.getValue().getBezeichnung()).isEqualTo("Werkstattmiete");
        assertThat(gespeichert.getValue().getAbMonat()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(dto.id()).isEqualTo(7L);
        assertThat(dto.rhythmus()).isEqualTo("JAEHRLICH");
        assertThat(dto.kostengruppe()).isEqualTo("RAUM");
        assertThat(dto.kostengruppeName()).isEqualTo("Miete, Strom & Werkstatt");
        assertThat(dto.abMonat()).isEqualTo("2026-01");
        assertThat(dto.bisMonat()).isNull();
        assertThat(dto.bwaKontonummer()).isEqualTo("4210");
        assertThat(dto.betragJeMonat()).isEqualByComparingTo("100.00");
    }

    @Test
    void anlegenMitUngueltigerEingabeSpeichertNichts() {
        assertThatThrownBy(() -> service.anlegen(eingabe("0", "MONATLICH", null)))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Der Betrag muss größer als 0 sein.");
        verify(repo, never()).save(any());
    }

    @Test
    void aendernUnbekannt404() {
        when(repo.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.aendern(99L, eingabe("10", "MONATLICH", 1L)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(404));
    }

    @Test
    void aendernOhneVersion400() {
        when(repo.findById(5L)).thenReturn(Optional.of(eintrag(5, "10", FesteKostenRhythmus.MONATLICH, "2026-01-01", null)));
        assertThatThrownBy(() -> service.aendern(5L, eingabe("10", "MONATLICH", null)))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage(FesteKostenService.MELDUNG_VERSION_FEHLT);
        verify(repo, never()).save(any());
    }

    @Test
    void aendernMitAlterVersion409() {
        when(repo.findById(5L)).thenReturn(Optional.of(eintrag(5, "10", FesteKostenRhythmus.MONATLICH, "2026-01-01", null)));
        assertThatThrownBy(() -> service.aendern(5L, eingabe("10", "MONATLICH", 2L)))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void aendernUebernimmtWerte() {
        FesteKosten alt = eintrag(5, "10", FesteKostenRhythmus.MONATLICH, "2025-01-01", null);
        when(repo.findById(5L)).thenReturn(Optional.of(alt));
        when(repo.saveAndFlush(alt)).thenReturn(alt);

        FesteKostenDto dto = service.aendern(5L, eingabe("300.00", "VIERTELJAEHRLICH", 3L));

        assertThat(dto.betrag()).isEqualByComparingTo("300.00");
        assertThat(dto.betragJeMonat()).isEqualByComparingTo("100.00");
        assertThat(alt.getKostengruppe()).isEqualTo(BwaKostengruppe.RAUM);
        assertThat(alt.getBezeichnung()).isEqualTo("Werkstattmiete");
    }

    @Test
    void loeschenUnbekannt404UndBekanntLoescht() {
        when(repo.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.loeschen(1L)).isInstanceOf(ResponseStatusException.class);

        FesteKosten f = eintrag(2, "10", FesteKostenRhythmus.MONATLICH, "2026-01-01", null);
        when(repo.findById(2L)).thenReturn(Optional.of(f));
        service.loeschen(2L);
        verify(repo).delete(f);
    }

    @Test
    void seiteBegrenztGroesseUndUebergibtAktuellenMonat() {
        when(repo.seite(eq(LocalDate.of(2026, 12, 1)), any())).thenAnswer(a -> new PageImpl<>(
                List.of(eintrag(1, "120", FesteKostenRhythmus.JAEHRLICH, "2026-01-01", null)),
                (Pageable) a.getArgument(1), 1));

        Seite<FesteKostenDto> seite = service.seite(0, 500);

        ArgumentCaptor<Pageable> anfrage = ArgumentCaptor.forClass(Pageable.class);
        verify(repo).seite(eq(LocalDate.of(2026, 12, 1)), anfrage.capture());
        assertThat(anfrage.getValue()).isEqualTo(PageRequest.of(0, 100));
        assertThat(seite.gesamt()).isEqualTo(1);
        assertThat(seite.eintraege().getFirst().betragJeMonat()).isEqualByComparingTo("10.00");
    }

    @Test
    void summeZaehltNurEintraegeDesAktuellenMonats() {
        when(repo.geltendZwischen(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1))).thenReturn(List.of(
                eintrag(1, "1200", FesteKostenRhythmus.JAEHRLICH, "2026-01-01", null),
                eintrag(2, "100", FesteKostenRhythmus.VIERTELJAEHRLICH, "2026-01-01", "2026-12-01"),
                eintrag(3, "50", FesteKostenRhythmus.MONATLICH, "2026-01-01", "2026-11-01")));

        assertThat(service.summe().jeMonatAktuell()).isEqualByComparingTo("133.33");
    }
}
