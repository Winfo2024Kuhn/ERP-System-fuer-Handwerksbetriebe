package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhase;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verrechnungslohn: Stunden-Block (Soll, Urlaub, interne Quote, Krankheitsphasen, Zeitkonto-Versionen). */
class VerrechnungslohnStundenTest extends VerrechnungslohnTestAufbau {

    // ==================== Regressionen: Stunden-Block ====================

    @Test
    void mitarbeiterOhneZeitkontoBekommtWerktagsSollStattNullStunden() {
        // Bug: ohne Zeitkonto lieferte der Stunden-Block 0 verkaeufliche Stunden,
        // waehrend der Lohn-Block denselben Mitarbeiter mit 2080 h ansetzte.
        // Der Stundensatz schoss dadurch nach oben.
        Mitarbeiter ma = mitarbeiter(7L, "Max", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        ma.setStundenlohn(new BigDecimal("25.00"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(eq(7L), any(), any())).thenReturn(List.of());

        VerrechnungslohnErgebnisDto dto = service.berechne(Year.now().getValue());

        VerrechnungslohnErgebnisDto.MitarbeiterStundenZeile zeile = dto.getStundenzeilen().get(0);
        assertThat(zeile.isSollIstDefault()).isTrue();
        // ca. 250-262 Werktage x 8 h
        assertThat(zeile.getSollstunden()).isGreaterThan(new BigDecimal("1900"));
        assertThat(zeile.getVerkaeuflicheStunden()).isGreaterThan(BigDecimal.ZERO);
        assertThat(dto.getVerkaeuflicheStundenGesamt()).isGreaterThan(BigDecimal.ZERO);
        assertThat(dto.getDatenLuecken())
                .anyMatch(l -> l.getProblem().contains("Keine Arbeitszeiten hinterlegt"));
    }

    @Test
    void vierTageWocheBewertetUrlaubstagMitVollenAchtStunden() {
        // Bug: stundenProTag teilte fix durch 5. Bei 4x8h kamen 6,4 h je
        // Urlaubstag heraus statt 8 h -- der Urlaub wurde zu niedrig bewertet.
        Mitarbeiter ma = mitarbeiter(8L, "Erika", "Musterfrau");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        ma.setJahresUrlaub(25);
        ZeitkontoVersion zk = zeitkontoFuer(ma);
        zk.setFreitagStunden(new BigDecimal("0.00"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(eq(8L), any(), any())).thenReturn(List.of(zk));

        VerrechnungslohnErgebnisDto dto = service.berechne(Year.now().getValue());

        // 25 Urlaubstage x 8 h (32 h / 4 Arbeitstage), nicht 25 x 6,4 h = 160
        VerrechnungslohnErgebnisDto.MitarbeiterStundenZeile zeile = dto.getStundenzeilen().get(0);
        assertThat(zeile.getUrlaubsstunden()).isEqualByComparingTo("200.00");
        assertThat(zeile.isUrlaubIstDefault()).isTrue();
    }

    @Test
    void gespeicherteInterneQuoteSteuertDieInternenStunden() {
        Mitarbeiter ma = mitarbeiter(9L, "Otto", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        ZeitkontoVersion zk = zeitkontoFuer(ma);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(eq(9L), any(), any())).thenReturn(List.of(zk));

        VerrechnungslohnErgebnisDto standard = service.berechne(Year.now().getValue());
        stand(20);
        VerrechnungslohnErgebnisDto mitZwanzig = service.berechne(Year.now().getValue());

        assertThat(standard.getEinstellungen().getInterneQuoteProzent()).isEqualTo(5);
        assertThat(mitZwanzig.getEinstellungen().getInterneQuoteProzent()).isEqualTo(20);

        BigDecimal soll = mitZwanzig.getStundenzeilen().get(0).getSollstunden();
        assertThat(mitZwanzig.getStundenzeilen().get(0).getInterneStunden())
                .isEqualByComparingTo(soll.multiply(new BigDecimal("0.20")).setScale(2, java.math.RoundingMode.HALF_UP));
        // mehr interne Stunden => weniger verkaeufliche Stunden
        assertThat(mitZwanzig.getVerkaeuflicheStundenGesamt())
                .isLessThan(standard.getVerkaeuflicheStundenGesamt());
    }

    // ==================== Task 13: Krankheitsphasen im Verrechnungslohn ====================

    @Test
    void krankengeldPhaseKlammertKalendertageUndAnteiligeLohnkostenAus() {
        // Langzeitfall: Krankengeld 01.03.2024-30.06.2024 (122 Kalendertage,
        // davon 86 Werktage). Das Jahressoll sinkt um genau die Werktagsstunden
        // dieses Zeitraums, die Lohnkosten werden anteilig gekuerzt, und die
        // Krankheitsstunden zeigen nur noch die Lohnfortzahlungs-Tage.
        Mitarbeiter ma = mitarbeiter(20L, "Klaus", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        ZeitkontoVersion zk = zeitkontoFuer(ma);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(eq(20L), any(), any())).thenReturn(List.of(zk));
        when(lohnabrechnungRepository.sumBruttolohnByMitarbeiterIdAndJahr(20L, 2024))
                .thenReturn(new BigDecimal("48000.00"));
        when(lohnabrechnungRepository.countByMitarbeiterIdAndJahr(20L, 2024)).thenReturn(12L);

        LangzeitkrankmeldungPhase krankengeld = new LangzeitkrankmeldungPhase();
        krankengeld.setTyp(LangzeitkrankmeldungPhaseTyp.KRANKENGELD);
        krankengeld.setVonDatum(LocalDate.of(2024, 3, 1));
        krankengeld.setBisDatum(LocalDate.of(2024, 6, 30));
        when(phaseRepository.findImZeitraum(eq(20L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(krankengeld));

        // Vorausgegangene Lohnfortzahlungs-Wochen bleiben im Abzug -- 48 h,
        // klar unterscheidbar vom KRANKHEITSTAGE_DEFAULT-Fallback (64 h).
        when(abwesenheitRepository.sumStundenOhnePhasenTypen(
                eq(20L), eq(AbwesenheitsTyp.KRANKHEIT), eq(LocalDate.of(2024, 1, 1)), eq(LocalDate.of(2024, 12, 31)),
                eq(List.of(LangzeitkrankmeldungPhaseTyp.KRANKENGELD, LangzeitkrankmeldungPhaseTyp.WIEDEREINGLIEDERUNG))))
                .thenReturn(new BigDecimal("48.00"));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        VerrechnungslohnErgebnisDto.MitarbeiterStundenZeile stdZeile = dto.getStundenzeilen().get(0);
        assertThat(stdZeile.getAusgeklammerteTage()).isEqualTo(122);
        assertThat(stdZeile.getAusgeklammerteStunden()).isEqualByComparingTo("688.00");
        // Jahressoll ohne Ausklammerung waere 2096.00 h (262 Werktage x 8h in 2024).
        assertThat(stdZeile.getSollstunden()).isEqualByComparingTo("1408.00");
        assertThat(stdZeile.getKrankheitsstunden()).isEqualByComparingTo("48.00");
        assertThat(stdZeile.isKrankheitIstDefault()).isFalse();

        VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile lohnZeile = dto.getLohnzeilen().get(0);
        assertThat(lohnZeile.getAusgeklammerteTage()).isEqualTo(122);
        // (366 - 122) / 366 = 2/3, HALF_UP auf 4 Nachkommastellen. Der Faktor
        // wird trotzdem berechnet und gemeldet (fuer die UI) -- er fliesst nur
        // bei dieser Quelle (LOHNABRECHNUNG) nicht in die Gesamtkosten ein,
        // siehe naechster Test.
        assertThat(lohnZeile.getAnwesenheitsFaktor()).isEqualByComparingTo("0.6667");
        // Nachbesserung Abschnitt 2, Befund 1: das Brutto stammt hier aus
        // echten Lohnabrechnungen (Quelle LOHNABRECHNUNG) -- der Betrieb hat
        // waehrend des Krankengeldbezugs tatsaechlich weniger gezahlt, der
        // Ausfall steckt also schon in den 48000. Der anwesenheitsFaktor darf
        // hier NICHT zusaetzlich kuerzen (das waere eine doppelte Kuerzung).
        // Roter Testlauf vor dem Fix hat 32001.60 geliefert (48000 x 0.6667).
        assertThat(lohnZeile.getQuelle()).isEqualTo(VerrechnungslohnErgebnisDto.LohnQuelle.LOHNABRECHNUNG);
        assertThat(lohnZeile.getGesamtkosten()).isEqualByComparingTo("48000.00");
    }

    @Test
    void hochgerechnetesBruttoWirdBeiKrankengeldWeiterhinUeberDenAnwesenheitsfaktorGekuerzt() {
        // Gegenstueck zum vorigen Test: bei einer hochgerechneten Quelle (hier
        // STAMMSTUNDENLOHN, mangels Lohnabrechnungen) kennt das Brutto den
        // Krankheitsausfall NICHT -- der anwesenheitsFaktor muss hier weiter
        // greifen. Ohne diesen Test wuerde eine zu grosse Korrektur von
        // Befund 1 (Faktor ueberall abschalten) unbemerkt durchrutschen.
        Mitarbeiter ma = mitarbeiter(22L, "Sven", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        ma.setStundenlohn(new BigDecimal("20.00"));
        ZeitkontoVersion zk = zeitkontoFuer(ma);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(eq(22L), any(), any())).thenReturn(List.of(zk));
        when(lohnabrechnungRepository.sumBruttolohnByMitarbeiterIdAndJahr(22L, 2024)).thenReturn(BigDecimal.ZERO);
        when(lohnabrechnungRepository.countByMitarbeiterIdAndJahr(22L, 2024)).thenReturn(0L);
        when(stundenlohnRepository.findFirstByMitarbeiterIdAndGueltigAbLessThanEqualOrderByGueltigAbDesc(eq(22L), any(LocalDate.class)))
                .thenReturn(Optional.empty());

        LangzeitkrankmeldungPhase krankengeld = new LangzeitkrankmeldungPhase();
        krankengeld.setTyp(LangzeitkrankmeldungPhaseTyp.KRANKENGELD);
        krankengeld.setVonDatum(LocalDate.of(2024, 3, 1));
        krankengeld.setBisDatum(LocalDate.of(2024, 6, 30));
        when(phaseRepository.findImZeitraum(eq(22L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(krankengeld));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile lohnZeile = dto.getLohnzeilen().get(0);
        assertThat(lohnZeile.getQuelle()).isEqualTo(VerrechnungslohnErgebnisDto.LohnQuelle.STAMMSTUNDENLOHN);
        // Brutto = 20 EUR x 2080 h (40h-Woche x 52) = 41600.00, unabhaengig von
        // der Krankengeldphase -- die Kuerzung passiert erst ueber den Faktor.
        assertThat(lohnZeile.getBruttoJahr()).isEqualByComparingTo("41600.00");
        // 41600 x 0.6667 = 27734.72
        assertThat(lohnZeile.getAnwesenheitsFaktor()).isEqualByComparingTo("0.6667");
        assertThat(lohnZeile.getGesamtkosten()).isEqualByComparingTo("27734.72");
    }

    @Test
    void geschaeftsfuehrerKalkulatorischerLohnWirdBeiKrankengeldUeberDenAnwesenheitsfaktorGekuerzt() {
        // Nachbesserung Abschnitt 2, Befund 2: berechneStundenZeile kuerzt das
        // Jahressoll fuer JEDEN aktiven Mitarbeiter, auch den Geschaeftsfuehrer.
        // Bliebe seine Lohnseite ungekuerzt, sink en die Stunden waehrend die
        // Kosten stehen bleiben -- der Stundensatz schoesse nach oben. Dieser
        // Test war zuvor nicht vorhanden: der Reviewer konnte den Faktor im
        // GF-Zweig entfernen, ohne dass ein Test rot wurde.
        Mitarbeiter gf = mitarbeiter(23L, "Peter", "Mustermann");
        gf.setIstGeschaeftsfuehrer(true);
        gf.setBeschaeftigungsart(Beschaeftigungsart.GF_SV_FREI);
        gf.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(gf));

        LangzeitkrankmeldungPhase krankengeld = new LangzeitkrankmeldungPhase();
        krankengeld.setTyp(LangzeitkrankmeldungPhaseTyp.KRANKENGELD);
        krankengeld.setVonDatum(LocalDate.of(2024, 3, 1));
        krankengeld.setBisDatum(LocalDate.of(2024, 6, 30));
        when(phaseRepository.findImZeitraum(eq(23L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(krankengeld));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile lohnZeile = dto.getLohnzeilen().get(0);
        assertThat(lohnZeile.getQuelle()).isEqualTo(VerrechnungslohnErgebnisDto.LohnQuelle.KALKULATORISCH);
        assertThat(lohnZeile.getAusgeklammerteTage()).isEqualTo(122);
        assertThat(lohnZeile.getAnwesenheitsFaktor()).isEqualByComparingTo("0.6667");
        // 5000 x 12 = 60000, x 0.6667 = 40002.00
        assertThat(lohnZeile.getBruttoJahr()).isEqualByComparingTo("60000");
        assertThat(lohnZeile.getGesamtkosten()).isEqualByComparingTo("40002.00");
    }

    @Test
    void normalerKrankheitstagOhneLangzeitkrankmeldungWirdWeiterhinVollGezaehlt() {
        // Der Normalfall (kein Langzeitkrankmeldung-Bezug ueberhaupt): die neue
        // Query sumStundenOhnePhasenTypen ersetzt die alte Summierung. Ein
        // impliziter Pfad ueber die nullable Phase haette solche Tage per
        // INNER JOIN stillschweigend rausgeworfen (siehe kriterien.md) -- hier
        // wird sichergestellt, dass ein ganz normaler Krankheitstag ohne jeden
        // Phasenbezug trotzdem voll durchgereicht wird, nicht durch den
        // KRANKHEITSTAGE_DEFAULT-Fallback ersetzt.
        Mitarbeiter ma = mitarbeiter(21L, "Petra", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        ZeitkontoVersion zk = zeitkontoFuer(ma);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(eq(21L), any(), any())).thenReturn(List.of(zk));
        // Kein Bezug zu einer Langzeitkrankmeldung -- phaseRepository liefert
        // ueber den Default-Stub aus @BeforeEach eine leere Liste.
        when(abwesenheitRepository.sumStundenOhnePhasenTypen(
                eq(21L), eq(AbwesenheitsTyp.KRANKHEIT), any(LocalDate.class), any(LocalDate.class), anyList()))
                .thenReturn(new BigDecimal("8.00"));

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        VerrechnungslohnErgebnisDto.MitarbeiterStundenZeile zeile = dto.getStundenzeilen().get(0);
        assertThat(zeile.getAusgeklammerteTage()).isEqualTo(0);
        assertThat(zeile.getAusgeklammerteStunden()).isEqualByComparingTo("0.00");
        assertThat(zeile.getKrankheitsstunden()).isEqualByComparingTo("8.00");
        assertThat(zeile.isKrankheitIstDefault()).isFalse();
    }

    @Test
    void jahreswechselUndHeutigerSchalterVeraendernHistorischesSollNicht() {
        Mitarbeiter ma = mitarbeiter(101L, "Max", "Mustermann");
        ma.setStundenlohn(new BigDecimal("25"));
        ma.setFuehrtZeitkonto(false);
        ma.setJahresUrlaub(10);
        ZeitkontoVersion alt = zeitkontoFuer(ma);
        alt.setGueltigBis(LocalDate.of(2024, 6, 30));
        ZeitkontoVersion neu = zeitkontoFuer(ma);
        neu.setGueltigVon(LocalDate.of(2024, 7, 1));
        neu.setMontagStunden(new BigDecimal("4"));
        neu.setDienstagStunden(new BigDecimal("4"));
        neu.setMittwochStunden(new BigDecimal("4"));
        neu.setDonnerstagStunden(new BigDecimal("4"));
        neu.setFreitagStunden(new BigDecimal("4"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(101L, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31)))
                .thenReturn(List.of(alt, neu));

        var dto = service.berechne(2024);
        assertThat(dto.getStundenzeilen().getFirst().getSollstunden()).isEqualByComparingTo("1568.00");
        assertThat(dto.getStundenzeilen().getFirst().getUrlaubsstunden()).isEqualByComparingTo("59.80");
        BigDecimal lohn = BigDecimal.valueOf(40 * 182 + 20 * 184).multiply(BigDecimal.valueOf(52 * 25))
                .divide(BigDecimal.valueOf(366), 2, java.math.RoundingMode.HALF_UP);
        assertThat(dto.getLohnzeilen().getFirst().getBruttoJahr()).isEqualByComparingTo(lohn);
        verify(zeitkontoVersionRepository, times(1)).findImZeitraum(101L, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31));
        verify(zeitkontoVersionRepository, never()).findAm(any(), any());
        verify(zeitkontoVersionRepository, never()).save(any());
    }

    @Test
    void lueckeWirdNurAnFehlendenTagenKalkulatorischErgaenzt() {
        Mitarbeiter ma = mitarbeiter(103L, "Max", "Mustermann");
        ZeitkontoVersion v = zeitkontoFuer(ma);
        v.setGueltigVon(LocalDate.of(2024, 1, 2));
        v.setMontagStunden(new BigDecimal("4"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(zeitkontoVersionRepository.findImZeitraum(eq(103L), any(), any())).thenReturn(List.of(v));
        var dto = service.berechne(2024);
        // 262 Werktage * 8, 52 gültige Montage je 4 Stunden weniger;
        // der fehlende 1. Januar erhält den kenntlich gemachten 8h-Default.
        assertThat(dto.getStundenzeilen().getFirst().getSollstunden()).isEqualByComparingTo("1888.00");
        assertThat(dto.getStundenzeilen().getFirst().isSollIstDefault()).isTrue();
        assertThat(dto.getDatenLuecken()).anyMatch(l -> l.getProblem().contains("kalkulatorisch"));
        verify(zeitkontoVersionRepository, never()).save(any());
    }
}
