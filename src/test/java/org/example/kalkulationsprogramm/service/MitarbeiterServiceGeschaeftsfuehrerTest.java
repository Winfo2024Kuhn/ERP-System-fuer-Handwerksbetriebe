package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.KrankenkasseRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterDokumentRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterNotizRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterStundenlohnRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verrechnungslohn-Rechner Bauabschnitt 1: GF-Felder muessen nur dann
 * persistiert werden, wenn die Person als Geschaeftsfuehrer markiert ist,
 * und sie muessen plausibel sein (kalkulatorischer Lohn Pflicht und nicht
 * negativ; Geldwert-Vorteil optional, aber wenn gesetzt nicht negativ).
 */
class MitarbeiterServiceGeschaeftsfuehrerTest {

    private MitarbeiterRepository mitarbeiterRepository;
    private MitarbeiterService service;

    @BeforeEach
    void setUp() {
        mitarbeiterRepository = mock(MitarbeiterRepository.class);
        service = new MitarbeiterService(
                mitarbeiterRepository,
                mock(MitarbeiterDokumentRepository.class),
                mock(MitarbeiterNotizRepository.class),
                mock(AbteilungRepository.class),
                mock(KrankenkasseRepository.class),
                mock(MitarbeiterStundenlohnRepository.class),
                mock(org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn.class)
        , mock(ApplicationEventPublisher.class));
        when(mitarbeiterRepository.save(any(Mitarbeiter.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private MitarbeiterErstellenDto basisDto() {
        MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
        dto.setMitLohnfeldern(true);
        dto.setVorname("Max");
        dto.setNachname("Mustermann");
        return dto;
    }

    @Test
    void gfFlagTrueOhneKalkulatorischenLohnWirdAbgewiesen() {
        MitarbeiterErstellenDto dto = basisDto();
        dto.setIstGeschaeftsfuehrer(true);
        // kalkulatorischerLohnMonat fehlt absichtlich

        assertThatThrownBy(() -> service.save(null, dto, MitarbeiterService.Rechte.ADMIN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Kalkulatorischer Lohn");
    }

    @Test
    void gfFlagTrueMitNegativemLohnWirdAbgewiesen() {
        MitarbeiterErstellenDto dto = basisDto();
        dto.setIstGeschaeftsfuehrer(true);
        dto.setKalkulatorischerLohnMonat(new BigDecimal("-100.00"));

        assertThatThrownBy(() -> service.save(null, dto, MitarbeiterService.Rechte.ADMIN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nicht negativ");
    }

    @Test
    void gfFlagTrueMitNegativemGeldwertVorteilWirdAbgewiesen() {
        MitarbeiterErstellenDto dto = basisDto();
        dto.setIstGeschaeftsfuehrer(true);
        dto.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        dto.setGeldwertVorteilMonat(new BigDecimal("-50.00"));

        assertThatThrownBy(() -> service.save(null, dto, MitarbeiterService.Rechte.ADMIN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Geldwerte Vorteile");
    }

    @Test
    void gfFlagTrueMitGueltigenWertenPersistiert() {
        MitarbeiterErstellenDto dto = basisDto();
        dto.setIstGeschaeftsfuehrer(true);
        dto.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        dto.setGeldwertVorteilMonat(new BigDecimal("500.00"));

        MitarbeiterDto result = service.save(null, dto, MitarbeiterService.Rechte.ADMIN);

        assertThat(result.getIstGeschaeftsfuehrer()).isTrue();
        assertThat(result.getKalkulatorischerLohnMonat()).isEqualByComparingTo("5000.00");
        assertThat(result.getGeldwertVorteilMonat()).isEqualByComparingTo("500.00");
    }

    @Test
    void gfFlagFalseSetztKalkLohnUndGeldwertVorteilAufNull() {
        // Bestand: Mitarbeiter ist aktuell GF mit Werten.
        Mitarbeiter bestand = new Mitarbeiter();
        bestand.setId(1L);
        bestand.setIstGeschaeftsfuehrer(true);
        bestand.setKalkulatorischerLohnMonat(new BigDecimal("4000.00"));
        bestand.setGeldwertVorteilMonat(new BigDecimal("300.00"));
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(bestand));

        MitarbeiterErstellenDto dto = basisDto();
        dto.setIstGeschaeftsfuehrer(false);
        dto.setKalkulatorischerLohnMonat(new BigDecimal("4000.00")); // wird ignoriert
        dto.setGeldwertVorteilMonat(new BigDecimal("300.00"));       // wird ignoriert

        MitarbeiterDto result = service.save(1L, dto, MitarbeiterService.Rechte.ADMIN);

        assertThat(result.getIstGeschaeftsfuehrer()).isFalse();
        assertThat(result.getKalkulatorischerLohnMonat()).isNull();
        assertThat(result.getGeldwertVorteilMonat()).isNull();
    }

    @Test
    void gfFlagNullDefaultsAufFalseUndKeineValidierung() {
        MitarbeiterErstellenDto dto = basisDto();
        // istGeschaeftsfuehrer = null → wie false, keine Validierung
        dto.setKalkulatorischerLohnMonat(null);

        MitarbeiterDto result = service.save(null, dto, MitarbeiterService.Rechte.ADMIN);

        assertThat(result.getIstGeschaeftsfuehrer()).isFalse();
        assertThat(result.getKalkulatorischerLohnMonat()).isNull();
    }

    // ==================== Produktive Stunden pro Woche (Fachregel 11) ====================

    private MitarbeiterErstellenDto gfDto(String stundenProWoche) {
        MitarbeiterErstellenDto dto = basisDto();
        dto.setIstGeschaeftsfuehrer(true);
        dto.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        dto.setProduktiveStundenProWoche(stundenProWoche == null ? null : new BigDecimal(stundenProWoche));
        return dto;
    }

    @Test
    void gfSpeichertProduktiveStundenProWoche() {
        MitarbeiterDto result = service.save(null, gfDto("30.5"), MitarbeiterService.Rechte.ADMIN);

        assertThat(result.getProduktiveStundenProWoche()).isEqualByComparingTo("30.50");
    }

    @Test
    void gfOhneAngabeBleibtLeer() {
        MitarbeiterDto result = service.save(null, gfDto(null), MitarbeiterService.Rechte.ADMIN);

        assertThat(result.getProduktiveStundenProWoche()).isNull();
    }

    @Test
    void gfMitStundenAusserhalbVon0Bis80WirdAbgewiesen() {
        for (String wert : java.util.List.of("-1", "80.01", "1000000")) {
            assertThatThrownBy(() -> service.save(null, gfDto(wert), MitarbeiterService.Rechte.ADMIN))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                    .hasMessageContaining("Die Stunden pro Woche müssen zwischen 0 und 80 liegen.");
        }
        assertThat(service.save(null, gfDto("0"), MitarbeiterService.Rechte.ADMIN).getProduktiveStundenProWoche()).isEqualByComparingTo("0");
        assertThat(service.save(null, gfDto("80"), MitarbeiterService.Rechte.ADMIN).getProduktiveStundenProWoche()).isEqualByComparingTo("80");
    }

    @Test
    void nichtGfSetztProduktiveStundenAufNull() {
        Mitarbeiter bestand = new Mitarbeiter();
        bestand.setId(1L);
        bestand.setIstGeschaeftsfuehrer(true);
        bestand.setProduktiveStundenProWoche(new BigDecimal("30.00"));
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(bestand));

        MitarbeiterErstellenDto dto = basisDto();
        dto.setIstGeschaeftsfuehrer(false);
        dto.setProduktiveStundenProWoche(new BigDecimal("999")); // wird ignoriert, auch ungültig

        MitarbeiterDto result = service.save(1L, dto, MitarbeiterService.Rechte.ADMIN);

        assertThat(result.getProduktiveStundenProWoche()).isNull();
        assertThat(bestand.getProduktiveStundenProWoche()).isNull();
    }

    // ==================== Lohnfelder nur für Admins ====================

    @Test
    void ohneLohnRechtBleibenAlleLohnfelderStehen() {
        Mitarbeiter bestand = new Mitarbeiter();
        bestand.setId(1L);
        bestand.setStundenlohn(new BigDecimal("18.50"));
        bestand.setIstGeschaeftsfuehrer(true);
        bestand.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        bestand.setGeldwertVorteilMonat(new BigDecimal("300.00"));
        bestand.setProduktiveStundenProWoche(new BigDecimal("30.00"));
        bestand.setLohnart(org.example.kalkulationsprogramm.domain.Lohnart.MONATSLOHN);
        bestand.setFesterMonatslohn(new BigDecimal("2500.00"));
        bestand.setKeineVerkaufbarenStunden(true);
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(bestand));

        // Formular eines Nicht-Admins: Lohnfelder kommen leer zurück (er hat sie nie gesehen).
        MitarbeiterErstellenDto dto = basisDto();
        dto.setNachname("Mustermann-Neu");

        service.save(1L, dto, MitarbeiterService.Rechte.KEINE);

        assertThat(bestand.getNachname()).isEqualTo("Mustermann-Neu");
        assertThat(bestand.getStundenlohn()).isEqualByComparingTo("18.50");
        assertThat(bestand.getIstGeschaeftsfuehrer()).isTrue();
        assertThat(bestand.getKalkulatorischerLohnMonat()).isEqualByComparingTo("5000.00");
        assertThat(bestand.getGeldwertVorteilMonat()).isEqualByComparingTo("300.00");
        assertThat(bestand.getProduktiveStundenProWoche()).isEqualByComparingTo("30.00");
        assertThat(bestand.getLohnart()).isEqualTo(org.example.kalkulationsprogramm.domain.Lohnart.MONATSLOHN);
        assertThat(bestand.getFesterMonatslohn()).isEqualByComparingTo("2500.00");
        assertThat(bestand.getKeineVerkaufbarenStunden()).isTrue();
    }

    @Test
    void ohneLohnRechtNeuanlageOhneLohnfelder() {
        MitarbeiterErstellenDto dto = gfDto("30");
        dto.setStundenlohn(new BigDecimal("99.00"));

        MitarbeiterDto result = service.save(null, dto, MitarbeiterService.Rechte.KEINE);

        assertThat(result.getIstGeschaeftsfuehrer()).isFalse();
        assertThat(result.getStundenlohn()).isNull();
        assertThat(result.getKalkulatorischerLohnMonat()).isNull();
        assertThat(result.getProduktiveStundenProWoche()).isNull();
    }
}
