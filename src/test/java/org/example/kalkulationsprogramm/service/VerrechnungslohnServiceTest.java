package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.example.kalkulationsprogramm.service.verrechnungslohn.StundensatzEinstellungenService;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Verrechnungslohn: Modus (Hochrechnung/rückwirkend), Lohnsumme, Selbstkosten und Verkaufspreis je Stunde.
 * BG-Satz, Sozialversicherung, Stunden, Gemeinkosten und Übernehmen stehen in eigenen Testklassen
 * ({@code Verrechnungslohn*Test}); der gemeinsame Aufbau in {@link VerrechnungslohnTestAufbau}.
 */
class VerrechnungslohnServiceTest extends VerrechnungslohnTestAufbau {

    // ==================== berechne(): Modus-Logik ====================

    @Test
    void berechneOhneMitarbeiterUndOhneGemeinkostenLiefertNullSelbstkosten() {
        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getJahr()).isEqualTo(2024);
        assertThat(dto.getModus()).isEqualTo(VerrechnungslohnErgebnisDto.Modus.RUECKWIRKEND);
        assertThat(dto.getLohnsummeGesamt()).isEqualByComparingTo("0");
        assertThat(dto.getVerkaeuflicheStundenGesamt()).isEqualByComparingTo("0");
        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("0");
        assertThat(dto.getSelbstkostenProStunde()).isEqualByComparingTo("0");
    }

    @Test
    void berechneFuerLaufendesJahrSetztModusHochrechnung() {
        VerrechnungslohnErgebnisDto dto = service.berechne(Year.now().getValue());
        assertThat(dto.getModus()).isEqualTo(VerrechnungslohnErgebnisDto.Modus.HOCHRECHNUNG);
    }

    @Test
    void berechneFuerZukuenftigesJahrSetztModusHochrechnung() {
        VerrechnungslohnErgebnisDto dto = service.berechne(Year.now().getValue() + 1);
        assertThat(dto.getModus()).isEqualTo(VerrechnungslohnErgebnisDto.Modus.HOCHRECHNUNG);
    }

    // ==================== berechne(): GF-Sonderbehandlung ====================

    @Test
    void geschaeftsfuehrerKalkulatorischerLohnFliesstVollInLohnsumme() {
        Mitarbeiter gf = mitarbeiter(1L, "Max", "Mustermann");
        gf.setIstGeschaeftsfuehrer(true);
        gf.setBeschaeftigungsart(Beschaeftigungsart.GF_SV_FREI);
        gf.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        gf.setGeldwertVorteilMonat(new BigDecimal("500.00"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(gf));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        // 5000*12 (kalk) + 500*12 (geldwert) = 66000, keine SV (GF_SV_FREI)
        assertThat(dto.getLohnsummeGesamt()).isEqualByComparingTo("66000.00");
        assertThat(dto.getLohnzeilen()).hasSize(1);
        VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile zeile = dto.getLohnzeilen().get(0);
        assertThat(zeile.isIstGeschaeftsfuehrer()).isTrue();
        assertThat(zeile.getBruttoJahr()).isEqualByComparingTo("60000");
        assertThat(zeile.getGeldwerterVorteilJahr()).isEqualByComparingTo("6000");
        assertThat(zeile.getAgAnteilSv()).isEqualByComparingTo("0");
        assertThat(zeile.getQuelle()).isEqualTo(VerrechnungslohnErgebnisDto.LohnQuelle.KALKULATORISCH);
    }

    // ==================== berechne(): RUECKWIRKEND mit Lohnabrechnungen ====================

    @Test
    void rueckwirkendNutztLohnabrechnungBruttoSumme() {
        Mitarbeiter ma = mitarbeiter(2L, "Erika", "Musterfrau");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(lohnabrechnungRepository.sumBruttolohnByMitarbeiterIdAndJahr(2L, 2024))
                .thenReturn(new BigDecimal("36000.00"));
        when(lohnabrechnungRepository.countByMitarbeiterIdAndJahr(2L, 2024)).thenReturn(12L);

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getLohnzeilen()).hasSize(1);
        VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile z = dto.getLohnzeilen().get(0);
        assertThat(z.getBruttoJahr()).isEqualByComparingTo("36000.00");
        assertThat(z.getQuelle()).isEqualTo(VerrechnungslohnErgebnisDto.LohnQuelle.LOHNABRECHNUNG);
        assertThat(z.isBruttoIstDefault()).isFalse();
    }

    @Test
    void rueckwirkendOhneLohnabrechnungenLegtDatenLueckeAnUndFaelltAufStammlohnZurueck() {
        Mitarbeiter ma = mitarbeiter(3L, "Hans", "Beispiel");
        ma.setStundenlohn(new BigDecimal("25.00"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(lohnabrechnungRepository.sumBruttolohnByMitarbeiterIdAndJahr(3L, 2024)).thenReturn(BigDecimal.ZERO);
        when(lohnabrechnungRepository.countByMitarbeiterIdAndJahr(3L, 2024)).thenReturn(0L);
        when(stundenlohnRepository.findFirstByMitarbeiterIdAndGueltigAbLessThanEqualOrderByGueltigAbDesc(eq(3L), any(LocalDate.class)))
                .thenReturn(Optional.empty());

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        // Je eine Luecke fuer fehlende Lohnabrechnungen, fehlende Zeitbuchungen
        // und das nicht hinterlegte Arbeitszeitmodell (kein Zeitkonto gemockt).
        assertThat(dto.getDatenLuecken()).hasSize(3);
        assertThat(dto.getDatenLuecken()).anyMatch(l -> l.getProblem().contains("Keine Lohnabrechnungen"));
        assertThat(dto.getDatenLuecken()).anyMatch(l -> l.getProblem().contains("Keine Zeitbuchungen"));
        assertThat(dto.getDatenLuecken()).anyMatch(l -> l.getProblem().contains("Keine Arbeitszeiten hinterlegt"));
        // Die Art steuert den „Beheben“-Link der Oberfläche.
        assertThat(dto.getDatenLuecken()).extracting(VerrechnungslohnErgebnisDto.DatenLuecke::getArt)
                .containsExactly(VerrechnungslohnErgebnisDto.LueckenArt.LOHNABRECHNUNGEN_FEHLEN,
                        VerrechnungslohnErgebnisDto.LueckenArt.ARBEITSZEITEN_FEHLEN,
                        VerrechnungslohnErgebnisDto.LueckenArt.ZEITBUCHUNGEN_FEHLEN);
        assertThat(dto.getDatenLuecken()).allMatch(l -> l.getMitarbeiterId().equals(3L)
                && l.getMitarbeiterName().equals("Hans Beispiel"));
        // 25 EUR × 2080h = 52000
        assertThat(dto.getLohnzeilen().get(0).getBruttoJahr()).isEqualByComparingTo("52000.00");
        assertThat(dto.getLohnzeilen().get(0).getQuelle())
                .isEqualTo(VerrechnungslohnErgebnisDto.LohnQuelle.STAMMSTUNDENLOHN);
    }

    // ==================== berechne(): Gemeinkosten ====================

    @Test
    void selbstkostenProStundeBeruecksichtigenLohnUndGemeinkostenUndStunden() {
        Mitarbeiter ma = mitarbeiter(5L, "Otto", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.GF_SV_FREI);
        ma.setIstGeschaeftsfuehrer(true);
        ma.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        // Zeitkonto 40h Wochenstunden → 2080h Soll, abzüglich 5% intern + Default Krank 8d × 8h = 64
        ZeitkontoVersion zk = zeitkontoFuer(ma);
        when(zeitkontoVersionRepository.findImZeitraum(eq(5L), any(), any())).thenReturn(List.of(zk));

        VerrechnungslohnErgebnisDto dto = service.berechne(Year.now().getValue());

        assertThat(dto.getLohnsummeGesamt()).isEqualByComparingTo("60000.00");
        assertThat(dto.getVerkaeuflicheStundenGesamt()).isGreaterThan(BigDecimal.ZERO);
        BigDecimal selbst = dto.getLohnsummeGesamt()
                .add(dto.getGemeinkostenGesamt())
                .divide(dto.getVerkaeuflicheStundenGesamt(), 2, java.math.RoundingMode.HALF_UP);
        assertThat(dto.getSelbstkostenProStunde()).isEqualByComparingTo(selbst);
    }

    @Test
    void systemMitarbeiterWirdVorAllenBerechnungenAusgeschlossen() {
        Mitarbeiter system = mitarbeiter(102L, "Max", "Mustermann");
        system.setArt(MitarbeiterArt.SYSTEM);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(system));
        var dto = service.berechne(2024);
        assertThat(dto.getLohnzeilen()).isEmpty();
        assertThat(dto.getStundenzeilen()).isEmpty();
        org.mockito.Mockito.verifyNoInteractions(zeitkontoVersionRepository, phaseRepository);
    }

    // ==================== Stundensatz: Zusatzkosten, Wagnis, Gewinn ====================

    @Test
    void verkaufspreisAusSelbstkostenPlusWagnisUndGewinnMitZusatzkosten() {
        Mitarbeiter ma = mitarbeiter(5L, "Otto", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.GF_SV_FREI);
        ma.setIstGeschaeftsfuehrer(true);
        ma.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(eq(5L), any(), any())).thenReturn(List.of(zeitkontoFuer(ma)));
        org.example.kalkulationsprogramm.domain.StundensatzZusatzkosten rundfunk =
                new org.example.kalkulationsprogramm.domain.StundensatzZusatzkosten();
        rundfunk.setId(1L);
        rundfunk.setBezeichnung("Rundfunkbeitrag");
        rundfunk.setBetragJahr(new BigDecimal("220.32"));
        Abteilung montage = abteilung(2L, "Montage");
        when(einstellungen.abteilungen()).thenReturn(List.of(montage));
        when(einstellungen.lade(anyInt())).thenReturn(new StundensatzEinstellungenService.Stand(5,
                new BigDecimal("20.00"), new BigDecimal("3.00"), true, Map.of(2L, new BigDecimal("4.50")),
                Map.of(), List.of(rundfunk)));

        VerrechnungslohnErgebnisDto dto = service.berechne(Year.now().getValue());

        assertThat(dto.getZusatzkostenGesamt()).isEqualByComparingTo("220.32");
        assertThat(dto.getZusatzkosten()).extracting(VerrechnungslohnErgebnisDto.Zusatzkosten::getBezeichnung)
                .containsExactly("Rundfunkbeitrag");
        BigDecimal selbst = dto.getLohnsummeGesamt().add(dto.getGemeinkostenGesamt()).add(dto.getZusatzkostenGesamt())
                .divide(dto.getVerkaeuflicheStundenGesamt(), 2, java.math.RoundingMode.HALF_UP);
        assertThat(dto.getSelbstkostenProStunde()).isEqualByComparingTo(selbst);
        BigDecimal wagnis = selbst.multiply(new BigDecimal("0.03")).setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal gewinn = selbst.multiply(new BigDecimal("0.20")).setScale(2, java.math.RoundingMode.HALF_UP);
        assertThat(dto.getWagnisEuroProStunde()).isEqualByComparingTo(wagnis);
        assertThat(dto.getGewinnEuroProStunde()).isEqualByComparingTo(gewinn);
        assertThat(dto.getVerkaufspreisProStunde()).isEqualByComparingTo(selbst.add(wagnis).add(gewinn));
        assertThat(dto.getEinstellungen().isGespeichert()).isTrue();
        assertThat(dto.getEinstellungen().getWagnisProzent()).isEqualByComparingTo("3.00");
        assertThat(dto.getAbteilungen()).singleElement().satisfies(a -> {
            assertThat(a.getName()).isEqualTo("Montage");
            assertThat(a.getAufschlagEuro()).isEqualByComparingTo("4.50");
        });
        assertThat(dto.getGemeinkostenQuelle()).isEqualTo(VerrechnungslohnErgebnisDto.GemeinkostenQuelle.BELEGE);
    }

    @Test
    void ohneStundenIstAllesNull() {
        VerrechnungslohnErgebnisDto dto = service.berechne(2024);
        assertThat(dto.getSelbstkostenProStunde()).isEqualByComparingTo("0");
        assertThat(dto.getVerkaufspreisProStunde()).isEqualByComparingTo("0");
        assertThat(dto.getEinstellungen().isGespeichert()).isFalse();
    }
}
