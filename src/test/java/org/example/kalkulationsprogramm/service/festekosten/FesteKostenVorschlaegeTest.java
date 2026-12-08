package org.example.kalkulationsprogramm.service.festekosten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenVorschlaegeDto;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenVorschlaegeDto.Vorschlag;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.example.kalkulationsprogramm.repository.FesteKostenRepository;
import org.junit.jupiter.api.Test;

class FesteKostenVorschlaegeTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private final BwaUploadRepository uploads = mock(BwaUploadRepository.class);
    private final FesteKostenRepository festeKosten = mock(FesteKostenRepository.class);
    private final Clock uhr = Clock.fixed(ZonedDateTime.of(2026, 12, 8, 10, 0, 0, 0, ZONE).toInstant(), ZONE);
    private final FesteKostenVorschlaege vorschlaege = new FesteKostenVorschlaege(uploads, festeKosten, uhr);

    private static BwaUpload susa(long id, Integer monat) {
        BwaUpload b = new BwaUpload();
        b.setId(id);
        b.setJahr(2026);
        b.setMonat(monat);
        b.setDokumentArt(BwaDokumentArt.SUMMEN_SALDEN);
        b.setKontenrahmen(BwaKontenrahmen.SKR03);
        return b;
    }

    private static void zeile(BwaUpload bwa, String konto, String bezeichnung, String kumuliert, BwaKostengruppe gruppe) {
        BwaPosition p = new BwaPosition();
        p.setBwaUpload(bwa);
        p.setKontonummer(konto);
        p.setBezeichnung(bezeichnung);
        p.setBetragKumuliert(kumuliert == null ? null : new BigDecimal(kumuliert));
        p.setKostengruppe(gruppe);
        bwa.getPositionen().add(p);
    }

    @Test
    void ohneSummenUndSaldenlisteKeineQuelle() {
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of());
        when(uploads.findZaehlendeMitZeilen(2025)).thenReturn(List.of());

        FesteKostenVorschlaegeDto dto = vorschlaege.vorschlaege();

        assertThat(dto.quelle()).isNull();
        assertThat(dto.vorschlaege()).isEmpty();
    }

    @Test
    void neuesteBwaDesJahresFiltertUndBenenntLesbar() {
        BwaUpload okt = susa(3, 10);
        BwaUpload nov = susa(4, 11);
        zeile(nov, "4210", "MIETE", "11000.00", BwaKostengruppe.RAUM);
        zeile(nov, "4360", "VERSICHERUNGEN", "3300.00", BwaKostengruppe.VERSICHERUNG_BEITRAG);
        zeile(nov, "4920", "TELEFON", "550.00", BwaKostengruppe.BUERO_TELEFON);
        zeile(nov, "4970", "NEBENKOSTEN DES GELDVERKEHRS", "0.00", BwaKostengruppe.ZINSEN_BANK);
        zeile(nov, "8921", "VERWENDUNG VON GEGENSTÄNDEN", "100.00", BwaKostengruppe.FAHRZEUG);
        zeile(nov, "4510", "KFZ-STEUER", "-50.00", BwaKostengruppe.FAHRZEUG);
        zeile(nov, "4520", "KFZ-VERSICHERUNGEN", "2200.00", BwaKostengruppe.FAHRZEUG);
        zeile(nov, "4390", "SONSTIGE ABGABEN", null, BwaKostengruppe.VERSICHERUNG_BEITRAG);
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of(nov, okt));
        when(uploads.findMitPositionen(4L)).thenReturn(Optional.of(nov));
        when(festeKosten.uebernommeneKonten()).thenReturn(List.of("4520"));

        FesteKostenVorschlaegeDto dto = vorschlaege.vorschlaege();

        assertThat(dto.quelle()).isEqualTo(new FesteKostenVorschlaegeDto.Quelle(2026, 11));
        assertThat(dto.vorschlaege()).extracting(Vorschlag::kontonummer).containsExactly("4210", "4360", "4920");
        Vorschlag miete = dto.vorschlaege().getFirst();
        assertThat(miete.bezeichnung()).isEqualTo("Miete");
        assertThat(miete.kostengruppe()).isEqualTo("RAUM");
        assertThat(miete.betragBisher()).isEqualByComparingTo("11000.00");
        assertThat(miete.monate()).isEqualTo(11);
        assertThat(miete.betragJeMonat()).isEqualByComparingTo("1000.00");
        assertThat(miete.meistMitRechnung()).isFalse();
        assertThat(dto.vorschlaege().get(2).meistMitRechnung()).isTrue();
    }

    @Test
    void ohneBwaImAktuellenJahrNimmtDasVorjahrUndJahreswerteZaehlenAlsZwoelf() {
        BwaUpload jahr = susa(9, null);
        jahr.setJahr(2025);
        zeile(jahr, "4210", "MIETE", "12000.00", BwaKostengruppe.RAUM);
        when(uploads.findZaehlendeMitZeilen(2026)).thenReturn(List.of());
        when(uploads.findZaehlendeMitZeilen(2025)).thenReturn(List.of(jahr));
        when(uploads.findMitPositionen(9L)).thenReturn(Optional.of(jahr));
        when(festeKosten.uebernommeneKonten()).thenReturn(List.of());

        FesteKostenVorschlaegeDto dto = vorschlaege.vorschlaege();

        assertThat(dto.quelle()).isEqualTo(new FesteKostenVorschlaegeDto.Quelle(2025, 12));
        assertThat(dto.vorschlaege().getFirst().betragJeMonat()).isEqualByComparingTo("1000.00");
    }
}
