package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.BwaPositionDto;
import org.example.kalkulationsprogramm.dto.BwaPositionRequest;
import org.example.kalkulationsprogramm.repository.BwaPositionRepository;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BwaPositionServiceTest {

    private BwaUploadRepository uploads;
    private BwaPositionRepository positionen;
    private BwaPositionService service;
    private BwaUpload bwa;

    @BeforeEach
    void setUp() {
        uploads = mock(BwaUploadRepository.class);
        positionen = mock(BwaPositionRepository.class);
        service = new BwaPositionService(uploads, positionen);
        bwa = new BwaUpload();
        bwa.setId(7L);
        when(uploads.findById(7L)).thenReturn(Optional.of(bwa));
        when(positionen.save(any(BwaPosition.class))).thenAnswer(a -> {
            BwaPosition p = a.getArgument(0);
            if (p.getId() == null) {
                p.setId(70L);
            }
            return p;
        });
    }

    private static BwaPositionRequest req(String konto, String text, String monat, String kum, String gruppe) {
        return new BwaPositionRequest(konto, text, monat == null ? null : new BigDecimal(monat),
                kum == null ? null : new BigDecimal(kum), gruppe);
    }

    @Test
    void legtHandzeileAn() {
        BwaPositionDto dto = service.anlegen(7L, req(" 4360 ", "  Betriebshaftpflicht  ", null, "1200.00",
                "VERSICHERUNG_BEITRAG"));

        assertThat(dto.getId()).isEqualTo(70L);
        assertThat(dto.getKontonummer()).isEqualTo("4360");
        assertThat(dto.getBezeichnung()).isEqualTo("Betriebshaftpflicht");
        assertThat(dto.getBetragKumuliert()).isEqualByComparingTo("1200.00");
        assertThat(dto.getQuelle()).isEqualTo(BwaLeseQuelle.HAND);
        assertThat(dto.isManuellGeaendert()).isTrue();
        assertThat(dto.getKostengruppeName()).isEqualTo("Versicherungen & Beiträge");
    }

    @Test
    void kontonummerDarfLeerSein() {
        BwaPositionDto dto = service.anlegen(7L, req(null, "Kammerbeitrag", "50", null, "VERSICHERUNG_BEITRAG"));
        assertThat(dto.getKontonummer()).isEmpty();
    }

    @Test
    void aendernMarkiertAlsVonHandGeaendert() {
        BwaPosition p = new BwaPosition();
        p.setId(70L);
        p.setBwaUpload(bwa);
        p.setQuelle(BwaLeseQuelle.LOKAL);
        p.setKostengruppe(BwaKostengruppe.SONSTIGES);
        when(positionen.findByIdAndBwaUploadId(70L, 7L)).thenReturn(Optional.of(p));

        BwaPositionDto dto = service.aendern(7L, 70L, req("4970", "Bankgebühren", "-5.5", "120", "ZINSEN_BANK"));

        assertThat(dto.isManuellGeaendert()).isTrue();
        assertThat(dto.getQuelle()).isEqualTo(BwaLeseQuelle.LOKAL);
        assertThat(dto.getBetragMonat()).isEqualByComparingTo("-5.50");
        assertThat(dto.getKostengruppe()).isEqualTo(BwaKostengruppe.ZINSEN_BANK);
    }

    @Test
    void zeileEinerAnderenBwaGibt404() {
        when(positionen.findByIdAndBwaUploadId(70L, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.aendern(7L, 70L, req("", "x", "1", null, "SONSTIGES")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service.loeschen(7L, 70L)).isInstanceOf(ResponseStatusException.class);
        verify(positionen, never()).delete(any());
    }

    @Test
    void unbekannteBwaGibt404() {
        when(uploads.findById(8L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.anlegen(8L, req("", "x", "1", null, "SONSTIGES")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void loeschtZeile() {
        BwaPosition p = new BwaPosition();
        p.setId(70L);
        p.setBwaUpload(bwa);
        bwa.getPositionen().add(p);
        when(positionen.findByIdAndBwaUploadId(70L, 7L)).thenReturn(Optional.of(p));

        service.loeschen(7L, 70L);

        assertThat(bwa.getPositionen()).isEmpty();
        verify(positionen).delete(p);
    }

    @Test
    void pruefungen() {
        assertThatThrownBy(() -> service.anlegen(7L, req("", "x", null, null, "SONSTIGES")))
                .hasMessageContaining("Bitte einen Betrag eintragen.");
        assertThatThrownBy(() -> service.anlegen(7L, req("", "  ", "1", null, "SONSTIGES")))
                .hasMessageContaining("Bitte eine Bezeichnung eintragen.");
        assertThatThrownBy(() -> service.anlegen(7L, req("", "x".repeat(201), "1", null, "SONSTIGES")))
                .hasMessageContaining("höchstens 200 Zeichen");
        assertThatThrownBy(() -> service.anlegen(7L, req("12345678901", "x", "1", null, "SONSTIGES")))
                .hasMessageContaining("höchstens 10 Ziffern");
        assertThatThrownBy(() -> service.anlegen(7L, req("'; DROP TABLE bwa_position; --", "x", "1", null, "SONSTIGES")))
                .hasMessageContaining("höchstens 10 Ziffern");
        assertThatThrownBy(() -> service.anlegen(7L, req("", "x", "10000000.01", null, "SONSTIGES")))
                .hasMessageContaining("zwischen -10.000.000 und 10.000.000");
        assertThatThrownBy(() -> service.anlegen(7L, req("", "x", null, "-10000000.01", "SONSTIGES")))
                .hasMessageContaining("zwischen -10.000.000 und 10.000.000");
        assertThatThrownBy(() -> service.anlegen(7L, req("", "x", "1", null, "LOEHNE")))
                .hasMessageContaining("Bitte eine Kostengruppe wählen.");
        assertThatThrownBy(() -> service.anlegen(7L, req("", "x", "1", null, null)))
                .hasMessageContaining("Bitte eine Kostengruppe wählen.");
        assertThatThrownBy(() -> service.anlegen(7L, null)).hasMessageContaining("Bitte eine Bezeichnung eintragen.");
        verify(positionen, never()).save(any());
    }

    @Test
    void xssBleibtReinerText() {
        BwaPositionDto dto = service.anlegen(7L, req("", "<script>alert(1)</script>", "1", null, "SONSTIGES"));
        // Gespeichert und ausgeliefert als Text; die Oberfläche zeigt ihn nur als Text an.
        assertThat(dto.getBezeichnung()).isEqualTo("<script>alert(1)</script>");
    }
}
