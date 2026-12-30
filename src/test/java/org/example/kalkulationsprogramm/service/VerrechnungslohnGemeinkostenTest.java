package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Verrechnungslohn: Gemeinkosten aus Belegen (Kostenstellen-Aufteilung, Mischbelege). */
class VerrechnungslohnGemeinkostenTest extends VerrechnungslohnTestAufbau {

    // ==================== Regression: Gemeinkosten ====================

    @Test
    void belegMitKostenstellenSplitZaehltNichtZusaetzlichUeberSeineDirekteKostenstelle() {
        // Bug: am PC bleibt beim Anlegen eines Splits die direkte
        // Beleg.kostenstelle stehen. Der Beleg floss dadurch doppelt in die
        // Gemeinkosten -- einmal voll, einmal anteilig.
        Kostenstelle ks = new Kostenstelle();
        ks.setId(50L);
        ks.setBezeichnung("Werkstattmiete");

        Beleg beleg = new Beleg();
        beleg.setId(500L);
        beleg.setKostenstelle(ks);
        beleg.setBetragNetto(new BigDecimal("1000.00"));

        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(List.of(beleg));
        // vollstaendig aufgeteilt: 1000 von 1000
        when(belegKostenstellenAnteilRepository.summiereAufgeteilteBetraegeProBelegImZeitraum(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{500L, new BigDecimal("1000.00")}));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("0.00");
    }

    @Test
    void belegOhneSplitFliesstWeiterhinInDieGemeinkosten() {
        Kostenstelle ks = new Kostenstelle();
        ks.setId(51L);
        ks.setBezeichnung("Telefon");

        Beleg beleg = new Beleg();
        beleg.setId(501L);
        beleg.setKostenstelle(ks);
        beleg.setBetragNetto(new BigDecimal("240.00"));

        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(List.of(beleg));
        when(belegKostenstellenAnteilRepository.summiereAufgeteilteBetraegeProBelegImZeitraum(any(), any()))
                .thenReturn(Collections.emptyList());

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("240.00");
        assertThat(dto.getGemeinkostenZeilen()).hasSize(1);
    }

    @Test
    void teilweiseAufgeteilterBelegVerliertDenNichtAufgeteiltenRestNicht() {
        // Regression: der erste Doppelzaehlungs-Fix hat den ganzen Beleg verworfen,
        // sobald irgendein Anteil existierte. Bei 60 % Aufteilung gingen so 40 %
        // der Gemeinkosten ersatzlos verloren -- der Stundensatz fiel zu niedrig aus.
        Kostenstelle ks = new Kostenstelle();
        ks.setId(53L);
        ks.setBezeichnung("Strom");

        Beleg beleg = new Beleg();
        beleg.setId(503L);
        beleg.setKostenstelle(ks);
        beleg.setBetragNetto(new BigDecimal("1000.00"));

        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(List.of(beleg));
        // nur 600 von 1000 aufgeteilt
        when(belegKostenstellenAnteilRepository.summiereAufgeteilteBetraegeProBelegImZeitraum(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{503L, new BigDecimal("600.00")}));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        // die restlichen 400 bleiben auf der direkten Kostenstelle
        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("400.00");
        assertThat(dto.getGemeinkostenZeilen()).hasSize(1);
        assertThat(dto.getGemeinkostenZeilen().get(0).getBetragAutomatisch()).isEqualByComparingTo("400.00");
    }

    @Test
    void vertraegtLeereSummeAusDerAufteilungsAbfrage() {
        // SUM(...) liefert null, wenn kein Anteil einen berechneten Betrag hat.
        Kostenstelle ks = new Kostenstelle();
        ks.setId(54L);
        ks.setBezeichnung("Versicherung");

        Beleg beleg = new Beleg();
        beleg.setId(504L);
        beleg.setKostenstelle(ks);
        beleg.setBetragNetto(new BigDecimal("500.00"));

        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(List.of(beleg));
        when(belegKostenstellenAnteilRepository.summiereAufgeteilteBetraegeProBelegImZeitraum(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{504L, null}));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("500.00");
    }

    @Test
    void beiEinemSplitGiltDieAufteilungUndNichtMehrDieDirekteKostenstelle() {
        // Bewusste Regel: der Split ist die zuletzt getroffene Zuordnung.
        // Liegt er auf einer Nicht-Fixkosten-Kostenstelle oder in einem anderen
        // Streckungsjahr, faellt der Beleg komplett aus den Gemeinkosten --
        // die veraltete direkte Kostenstelle darf ihn nicht zurueckholen.
        Kostenstelle fix = new Kostenstelle();
        fix.setId(52L);
        fix.setBezeichnung("Werkstattmiete");

        Beleg beleg = new Beleg();
        beleg.setId(502L);
        beleg.setKostenstelle(fix);
        beleg.setBetragNetto(new BigDecimal("800.00"));

        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(List.of(beleg));
        // Voll aufgeteilt, aber der Anteil wird von der Fixkosten-Jahres-Query
        // nicht geliefert (z.B. weil er auf einer Nicht-Fixkosten-Kostenstelle
        // liegt oder in ein anderes Streckungsjahr faellt).
        when(belegKostenstellenAnteilRepository.summiereAufgeteilteBetraegeProBelegImZeitraum(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{502L, new BigDecimal("800.00")}));
        when(belegKostenstellenAnteilRepository.findAktiveFixkostenAnteileImJahr(2024))
                .thenReturn(Collections.emptyList());

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("0.00");
        assertThat(dto.getGemeinkostenZeilen()).isEmpty();
    }

    @Test
    void mischbelegBringtNurDenFirmenanteilInDieGemeinkosten() {
        // Supermarkt-Bon ueber 100 EUR, davon 40 EUR Buerokaffee fuer die Firma.
        // Vorher floss der volle Betrag in die Gemeinkosten -- der private
        // Wocheneinkauf trieb den Stundensatz hoch.
        Kostenstelle ks = new Kostenstelle();
        ks.setId(55L);
        ks.setBezeichnung("Bueromaterial");

        Beleg beleg = new Beleg();
        beleg.setId(505L);
        beleg.setKostenstelle(ks);
        beleg.setBetragNetto(new BigDecimal("100.00"));
        beleg.setBetragBrutto(new BigDecimal("119.00"));
        beleg.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
        beleg.setBetragFirmaNetto(new BigDecimal("40.00"));
        beleg.setBetragFirmaBrutto(new BigDecimal("47.60"));

        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(List.of(beleg));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("40.00");
    }

    @Test
    void vollstaendigerBelegZaehltWeiterhinKomplett() {
        Kostenstelle ks = new Kostenstelle();
        ks.setId(56L);
        ks.setBezeichnung("Telefon");

        Beleg beleg = new Beleg();
        beleg.setId(506L);
        beleg.setKostenstelle(ks);
        beleg.setBetragNetto(new BigDecimal("100.00"));
        beleg.setAufteilungsModus(BelegAufteilungsModus.VOLLSTAENDIG);

        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(List.of(beleg));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("100.00");
    }

    @Test
    void mischbelegMitAufteilungZaehltRestUndAnteilZusammenGenauDenFirmenanteil() {
        // 100 EUR Bon, 40 EUR Firma, davon 25 EUR bereits auf eine andere
        // Kostenstelle aufgeteilt. Erwartung: 25 (Anteil) + 15 (Rest) = 40 --
        // exakt der Firmenanteil, kein Cent mehr, kein Cent weniger.
        Kostenstelle direkt = new Kostenstelle();
        direkt.setId(57L);
        direkt.setBezeichnung("Bueromaterial");
        Kostenstelle ausSplit = new Kostenstelle();
        ausSplit.setId(58L);
        ausSplit.setBezeichnung("Werkstatt");

        Beleg beleg = new Beleg();
        beleg.setId(507L);
        beleg.setKostenstelle(direkt);
        beleg.setBetragNetto(new BigDecimal("100.00"));
        beleg.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
        beleg.setBetragFirmaNetto(new BigDecimal("40.00"));

        BelegKostenstellenAnteil anteil = new BelegKostenstellenAnteil();
        anteil.setBeleg(beleg);
        anteil.setKostenstelle(ausSplit);
        anteil.setAbsoluterBetrag(new BigDecimal("25.00"));
        anteil.setStreckungJahre(1);
        anteil.setStreckungStartJahr(2024);
        anteil.berechneAnteil(new BigDecimal("40.00"), new BigDecimal("40.00"));

        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(List.of(beleg));
        when(belegKostenstellenAnteilRepository.summiereAufgeteilteBetraegeProBelegImZeitraum(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{507L, new BigDecimal("25.00")}));
        when(belegKostenstellenAnteilRepository.findAktiveFixkostenAnteileImJahr(2024))
                .thenReturn(List.of(anteil));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        assertThat(dto.getGemeinkostenGesamt()).isEqualByComparingTo("40.00");
        assertThat(dto.getGemeinkostenZeilen()).hasSize(2);
    }

    /** Auch eine ältere Gutschrift, deren Anteil noch ohne Minus gespeichert ist, senkt die laufenden Kosten. */
    @Test
    void lieferantenGutschriftSenktDieGemeinkosten() {
        Kostenstelle ks = new Kostenstelle();
        ks.setId(60L);
        ks.setBezeichnung("Werkzeug");
        when(anteilRepository.findAktiveFixkostenAnteileImJahr(2024)).thenReturn(List.of(
                lieferantenanteil(ks, LieferantDokumentTyp.RECHNUNG, "1000.00"),
                lieferantenanteil(ks, LieferantDokumentTyp.GUTSCHRIFT, "-200.00"),
                lieferantenanteil(ks, LieferantDokumentTyp.GUTSCHRIFT, "50.00")));

        assertThat(service.berechne(2024).getGemeinkostenGesamt()).isEqualByComparingTo("750.00");
    }

    private static LieferantDokumentProjektAnteil lieferantenanteil(Kostenstelle ks, LieferantDokumentTyp typ,
            String betrag) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setTyp(typ);
        LieferantDokumentProjektAnteil anteil = new LieferantDokumentProjektAnteil();
        anteil.setDokument(dokument);
        anteil.setKostenstelle(ks);
        anteil.setBerechneterBetrag(new BigDecimal(betrag));
        return anteil;
    }
}
