package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaTyp;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
import org.example.kalkulationsprogramm.dto.BwaAendernRequest;
import org.example.kalkulationsprogramm.dto.BwaHandRequest;
import org.example.kalkulationsprogramm.dto.BwaUploadDto;
import org.example.kalkulationsprogramm.repository.BwaPositionRepository;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BwaServiceTest {

    private BwaUploadRepository uploads;
    private BwaPositionRepository positionen;
    private BwaDateiZugriff dateien;
    private BwaService service;

    @BeforeEach
    void setUp() {
        uploads = mock(BwaUploadRepository.class);
        positionen = mock(BwaPositionRepository.class);
        dateien = mock(BwaDateiZugriff.class);
        service = new BwaService(uploads, positionen, dateien);
        when(uploads.save(any(BwaUpload.class))).thenAnswer(a -> {
            BwaUpload b = a.getArgument(0);
            if (b.getId() == null) {
                b.setId(99L);
            }
            return b;
        });
    }

    private static BwaUpload bwa(Long id, Integer monat, BwaDokumentArt art) {
        BwaUpload b = new BwaUpload();
        b.setId(id);
        b.setJahr(2026);
        b.setMonat(monat);
        b.setTyp(BwaTyp.MONATLICH);
        b.setDokumentArt(art);
        b.setHerkunft(BwaHerkunft.EMAIL);
        return b;
    }

    @Test
    void listeMitSummeUndAnzahlAusEinerSammelabfrage() {
        BwaUpload susa = bwa(7L, 9, BwaDokumentArt.SUMMEN_SALDEN);
        SteuerberaterKontakt kanzlei = new SteuerberaterKontakt();
        kanzlei.setName("Steuerkanzlei Mustermann");
        susa.setSteuerberater(kanzlei);
        BwaUpload auswertung = bwa(8L, 9, BwaDokumentArt.AUSWERTUNG);
        when(uploads.findByJahrSortiert(2026)).thenReturn(List.of(susa, auswertung));
        when(positionen.summenJeBwa(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{7L, 3L, new BigDecimal("4200.00")}));

        List<BwaUploadDto> liste = service.fuerJahr(2026);

        assertThat(liste).extracting(BwaUploadDto::getId).containsExactly(7L, 8L);
        assertThat(liste.get(0).getAnzahlZeilen()).isEqualTo(3);
        assertThat(liste.get(0).getSummeKosten()).isEqualByComparingTo("4200.00");
        assertThat(liste.get(0).isZaehltFuerStundensatz()).isTrue();
        assertThat(liste.get(0).getSteuerberaterName()).isEqualTo("Steuerkanzlei Mustermann");
        assertThat(liste.get(0).getPdfUrl()).isEqualTo("/api/bwa/7/pdf");
        assertThat(liste.get(0).getPositionen()).isEmpty();
        assertThat(liste.get(1).getAnzahlZeilen()).isZero();
        assertThat(liste.get(1).isZaehltFuerStundensatz()).isFalse();
    }

    @Test
    void leeresJahrFragtKeineSummenAb() {
        when(uploads.findByJahrSortiert(2020)).thenReturn(List.of());

        assertThat(service.fuerJahr(2020)).isEmpty();
        verify(positionen, never()).summenJeBwa(anyCollection());
    }

    @Test
    void detailSortiertZeilenNachKostengruppeUndKonto() {
        BwaUpload b = bwa(7L, 9, BwaDokumentArt.SUMMEN_SALDEN);
        b.getPositionen().add(zeile(b, 1L, "4930", BwaKostengruppe.BUERO_TELEFON, "10.00"));
        b.getPositionen().add(zeile(b, 2L, "4520", BwaKostengruppe.FAHRZEUG, "20.00"));
        b.getPositionen().add(zeile(b, 3L, "4510", BwaKostengruppe.FAHRZEUG, "30.00"));
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(b));

        BwaUploadDto dto = service.mitZeilen(7L);

        assertThat(dto.getPositionen()).extracting(p -> p.getKontonummer()).containsExactly("4510", "4520", "4930");
        assertThat(dto.getPositionen().getFirst().getKostengruppeName()).isEqualTo("Fahrzeuge");
        assertThat(dto.getSummeKosten()).isEqualByComparingTo("60.00");
        assertThat(dto.getAnzahlZeilen()).isEqualTo(3);
    }

    static BwaPosition zeile(BwaUpload b, Long id, String konto, BwaKostengruppe gruppe, String betrag) {
        BwaPosition p = new BwaPosition();
        p.setId(id);
        p.setBwaUpload(b);
        p.setKontonummer(konto);
        p.setBezeichnung("Konto " + konto);
        p.setBetragKumuliert(new BigDecimal(betrag));
        p.setKostengruppe(gruppe);
        p.setQuelle(BwaLeseQuelle.LOKAL);
        return p;
    }

    @Test
    void unbekannteBwaGibt404() {
        when(uploads.findMitPositionen(5L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.mitZeilen(5L))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void handBwaWirdAlsZaehlendeLeereBwaAngelegt() {
        BwaUploadDto dto = service.legeVonHandAn(new BwaHandRequest(2026, 9));

        assertThat(dto.getId()).isEqualTo(99L);
        assertThat(dto.getHerkunft()).isEqualTo(BwaHerkunft.HAND);
        assertThat(dto.getDokumentArt()).isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
        assertThat(dto.getLeseQuelle()).isEqualTo(BwaLeseQuelle.HAND);
        assertThat(dto.getPdfUrl()).isNull();
        assertThat(dto.getTyp()).isEqualTo(BwaTyp.MONATLICH);
    }

    @Test
    void handBwaFuerJahreswerte() {
        BwaUploadDto dto = service.legeVonHandAn(new BwaHandRequest(2025, null));
        assertThat(dto.getMonat()).isNull();
        assertThat(dto.getTyp()).isEqualTo(BwaTyp.JAEHRLICH);
    }

    @Test
    void handBwaAbgelehntWennSchonEineZaehlendeDaIst() {
        when(uploads.existsByJahrAndMonatAndDokumentArt(2026, 9, BwaDokumentArt.SUMMEN_SALDEN)).thenReturn(true);
        assertThatThrownBy(() -> service.legeVonHandAn(new BwaHandRequest(2026, 9)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Für 9/2026 gibt es schon eine BWA. Bitte die Zeilen dort ergänzen.");

        when(uploads.existsByJahrAndMonatIsNullAndDokumentArt(2025, BwaDokumentArt.SUMMEN_SALDEN)).thenReturn(true);
        assertThatThrownBy(() -> service.legeVonHandAn(new BwaHandRequest(2025, null)))
                .hasMessageContaining("Für 2025 gibt es schon eine BWA. Bitte die Zeilen dort ergänzen.");
    }

    @Test
    void handBwaPrueftJahrUndMonat() {
        assertThatThrownBy(() -> service.legeVonHandAn(new BwaHandRequest(1999, 1)))
                .hasMessageContaining("Bitte ein Jahr zwischen 2000 und 2100 angeben.");
        assertThatThrownBy(() -> service.legeVonHandAn(new BwaHandRequest(null, 1)))
                .hasMessageContaining("Bitte ein Jahr zwischen 2000 und 2100 angeben.");
        assertThatThrownBy(() -> service.legeVonHandAn(new BwaHandRequest(2026, 13)))
                .hasMessageContaining("Der Monat muss zwischen 1 und 12 liegen.");
        assertThatThrownBy(() -> service.legeVonHandAn(new BwaHandRequest(2026, 0)))
                .hasMessageContaining("Der Monat muss zwischen 1 und 12 liegen.");
    }

    @Test
    void aendernSetztJahrMonatUndArt() {
        BwaUpload b = bwa(7L, 9, BwaDokumentArt.UNBEKANNT);
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(b));

        BwaUploadDto dto = service.aendere(7L, new BwaAendernRequest(2025, null, "SUMMEN_SALDEN"));

        assertThat(dto.getJahr()).isEqualTo(2025);
        assertThat(dto.getMonat()).isNull();
        assertThat(dto.getTyp()).isEqualTo(BwaTyp.JAEHRLICH);
        assertThat(dto.getDokumentArt()).isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
        assertThat(dto.isZaehltFuerStundensatz()).isTrue();
    }

    @Test
    void aendernAufEinenMonatMitZaehlenderBwaWirdAbgelehnt() {
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(bwa(7L, 9, BwaDokumentArt.SUMMEN_SALDEN)));
        when(uploads.existsByJahrAndMonatAndDokumentArtAndIdNot(2026, 10, BwaDokumentArt.SUMMEN_SALDEN, 7L)).thenReturn(true);

        assertThatThrownBy(() -> service.aendere(7L, new BwaAendernRequest(2026, 10, "SUMMEN_SALDEN")))
                .hasMessageContaining("Für 10/2026 gibt es schon eine BWA. Bitte die Zeilen dort ergänzen.");
        verify(uploads, never()).save(any());
    }

    @Test
    void aendernOhneNeuenZeitraumPrueftKeinDoppel() {
        BwaUpload b = bwa(7L, 9, BwaDokumentArt.SUMMEN_SALDEN);
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(b));
        when(uploads.save(any(BwaUpload.class))).thenAnswer(a -> a.getArgument(0));

        service.aendere(7L, new BwaAendernRequest(b.getJahr(), 9, "SUMMEN_SALDEN"));

        verify(uploads, never()).existsByJahrAndMonatAndDokumentArtAndIdNot(any(), any(), any(), any());
        verify(uploads).save(b);
    }

    @Test
    void aendernMitUnbekannterArt() {
        when(uploads.findMitPositionen(7L)).thenReturn(Optional.of(bwa(7L, 9, BwaDokumentArt.UNBEKANNT)));
        for (String art : new String[]{null, "", "'; DROP TABLE bwa_upload; --", "<script>alert(1)</script>"}) {
            assertThatThrownBy(() -> service.aendere(7L, new BwaAendernRequest(2026, 9, art)))
                    .hasMessageContaining("Bitte eine gültige Art wählen.");
        }
    }

    @Test
    void loeschenNimmtHochgeladeneDateiMit() {
        BwaUpload b = bwa(7L, 9, BwaDokumentArt.SUMMEN_SALDEN);
        b.setHerkunft(BwaHerkunft.HOCHGELADEN);
        when(uploads.findById(7L)).thenReturn(Optional.of(b));

        service.loesche(7L);

        verify(uploads).delete(b);
        verify(dateien).loescheHochgeladene(b);
    }

    @Test
    void loeschenUnbekannterBwaGibt404() {
        when(uploads.findById(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.loesche(7L)).isInstanceOf(ResponseStatusException.class);
        verify(uploads, never()).delete(any());
    }
}
