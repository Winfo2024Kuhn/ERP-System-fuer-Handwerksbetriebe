package org.example.kalkulationsprogramm.service.kostenstellen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.KostenstellenTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstelleAuswertungDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstelleKennzahlenDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungenSeiteDto;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Filter;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.JahresSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.LieferantSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.MonatsSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sicht;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sortierung;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Summe;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Zeile;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class KostenstellenAuswertungServiceTest {

    private static final Sicht SICHT = new Sicht(EnumSet.allOf(LieferantDokumentTyp.class), true);

    @Mock private KostenstelleRepository kostenstelleRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private LieferantDokumentZugriffService zugriffService;
    @Mock private BelegZugriff belegService;
    @Mock private Authentication auth;

    @InjectMocks private KostenstellenAuswertungService service;

    private static Kostenstelle kostenstelle(Long id, String name, boolean aktiv) {
        Kostenstelle ks = new Kostenstelle();
        ks.setId(id);
        ks.setBezeichnung(name);
        ks.setTyp(KostenstellenTyp.GEMEINKOSTEN);
        ks.setBeschreibung("Autos und Anhänger");
        ks.setAktiv(aktiv);
        return ks;
    }

    private static KostenstellenBuchungsAnfrage anfrage(String jahr, String lieferantId, int page, int size) {
        return KostenstellenBuchungsAnfrage.von(
                new KostenstellenBuchungsAnfrage.Eingabe(jahr, null, null, lieferantId, null, null), page, size);
    }

    private static Zeile zeile(String quelle, long id, Long dokumentId, Long belegId, int jahre, boolean hatDatei) {
        return new Zeile(quelle, id, LocalDate.of(2026, 3, 14), 5L, "Muster GmbH", "RE-4711", "Reifen",
                new BigDecimal("300.00"), new BigDecimal("100.00"), 50, jahre, 2025, dokumentId == null ? null
                        : "RECHNUNG", dokumentId, belegId, "Rechnung.PDF", null, hatDatei);
    }

    // ---------- Rechte ----------

    @Test
    void sichtOhneAnmeldungIstLeer() {
        when(zugriffService.sichtbareTypen(null, auth)).thenReturn(Optional.empty());

        assertThat(service.sicht(null, auth)).isEmpty();
        verifyNoInteractions(belegService);
    }

    @Test
    void sichtMitUndOhneBelegrecht() {
        var typen = EnumSet.of(LieferantDokumentTyp.RECHNUNG);
        when(zugriffService.sichtbareTypen("t", auth)).thenReturn(Optional.of(typen));
        Mitarbeiter max = new Mitarbeiter();
        when(belegService.aufrufer("t", auth)).thenReturn(max, max, null);
        when(belegService.darfSehen(max)).thenReturn(true, false);

        assertThat(service.sicht("t", auth)).contains(new Sicht(typen, true));
        assertThat(service.sicht("t", auth)).contains(new Sicht(typen, false));
        // angemeldet, aber kein Mitarbeiter hinterlegt: keine Belege
        assertThat(service.sicht("t", auth)).contains(new Sicht(typen, false));
    }

    // ---------- Übersicht aller Kostenstellen ----------

    @Test
    void auswertungListetAlleAktivenKostenstellenAuchOhneBuchungen() {
        when(kostenstelleRepository.findByAktivTrueOrderBySortierungAsc())
                .thenReturn(List.of(kostenstelle(5L, "Fuhrpark", true), kostenstelle(7L, "Werkstatt", true)));
        when(kostenstelleRepository.jahresSummenJeKostenstelle(SICHT, 2026, 3)).thenReturn(List.of(
                new JahresSumme(5L, new BigDecimal("150.00"), new BigDecimal("40.00"), 2),
                new JahresSumme(99L, new BigDecimal("1.00"), BigDecimal.ZERO, 1))); // gelöschte Kostenstelle

        List<KostenstelleAuswertungDto> liste = service.auswertung(2026, 3, SICHT);

        assertThat(liste).containsExactly(
                new KostenstelleAuswertungDto(5L, "Fuhrpark", "GEMEINKOSTEN", "Autos und Anhänger", false, false,
                        new BigDecimal("150.00"), new BigDecimal("40.00"), 2),
                new KostenstelleAuswertungDto(7L, "Werkstatt", "GEMEINKOSTEN", "Autos und Anhänger", false, false,
                        BigDecimal.ZERO, BigDecimal.ZERO, 0));
    }

    // ---------- Kennzahlen ----------

    @Test
    void kennzahlenMitZwoelfMonatenVorjahrUndLieferanten() {
        when(kostenstelleRepository.findById(12L)).thenReturn(Optional.of(kostenstelle(12L, "Fuhrpark", false)));
        when(kostenstelleRepository.summiereBuchungen(SICHT, Filter.zeitraum(12L, 2026, 3)))
                .thenReturn(new Summe(14, new BigDecimal("1234.50")));
        when(kostenstelleRepository.summiereBuchungen(SICHT, Filter.zeitraum(12L, 2025, 3)))
                .thenReturn(new Summe(9, new BigDecimal("980.00")));
        when(kostenstelleRepository.monatsSummen(SICHT, 12L, 2026)).thenReturn(List.of(
                new MonatsSumme(3, new BigDecimal("100.00"), new BigDecimal("80.00")),
                new MonatsSumme(11, new BigDecimal("7.00"), BigDecimal.ZERO)));
        when(kostenstelleRepository.groessteLieferanten(SICHT, Filter.zeitraum(12L, 2026, 3), 5)).thenReturn(List.of(
                new LieferantSumme(5L, "Muster GmbH", new BigDecimal("800.00"), 6),
                new LieferantSumme(null, null, new BigDecimal("12.00"), 1)));
        when(kostenstelleRepository.zaehleBuchungenOhneDatum(SICHT, 12L)).thenReturn(2L);

        KostenstelleKennzahlenDto k = service.kennzahlen(12L, new KostenstellenBuchungsAnfrage.Zeitraum(2026, 3),
                SICHT);

        // gelöschte Kostenstellen bleiben lesbar
        assertThat(k.kostenstelle()).isEqualTo(new KostenstelleKennzahlenDto.Kostenstelle(12L, "Fuhrpark",
                "GEMEINKOSTEN", "Autos und Anhänger", false));
        assertThat(k.jahr()).isEqualTo(2026);
        assertThat(k.monat()).isEqualTo(3);
        assertThat(k.summe()).isEqualByComparingTo("1234.50");
        assertThat(k.summeVorjahr()).isEqualByComparingTo("980.00");
        assertThat(k.anzahl()).isEqualTo(14);
        assertThat(k.anzahlOhneDatum()).isEqualTo(2);
        assertThat(k.monate()).hasSize(12).extracting(KostenstelleKennzahlenDto.Monat::monat)
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
        assertThat(k.monate().get(2))
                .isEqualTo(new KostenstelleKennzahlenDto.Monat(3, new BigDecimal("100.00"), new BigDecimal("80.00")));
        assertThat(k.monate().get(0)).isEqualTo(new KostenstelleKennzahlenDto.Monat(1, BigDecimal.ZERO,
                BigDecimal.ZERO));
        assertThat(k.monate().get(10).summe()).isEqualByComparingTo("7.00");
        assertThat(k.lieferanten()).containsExactly(
                new KostenstelleKennzahlenDto.Lieferant(5L, "Muster GmbH", new BigDecimal("800.00"), 6),
                new KostenstelleKennzahlenDto.Lieferant(null, null, new BigDecimal("12.00"), 1));
    }

    @Test
    void kennzahlenOhneJahrNurKostenstelleUndBuchungenOhneDatum() {
        when(kostenstelleRepository.findById(12L)).thenReturn(Optional.of(kostenstelle(12L, "Fuhrpark", true)));
        when(kostenstelleRepository.zaehleBuchungenOhneDatum(SICHT, 12L)).thenReturn(2L);

        KostenstelleKennzahlenDto k = service.kennzahlen(12L, new KostenstellenBuchungsAnfrage.Zeitraum(null, null),
                SICHT);

        assertThat(k.kostenstelle().bezeichnung()).isEqualTo("Fuhrpark");
        assertThat(k.jahr()).isNull();
        assertThat(k.monat()).isNull();
        assertThat(k.summe()).isNull();
        assertThat(k.summeVorjahr()).isNull();
        assertThat(k.anzahl()).isNull();
        assertThat(k.anzahlOhneDatum()).isEqualTo(2);
        assertThat(k.monate()).isEmpty();
        assertThat(k.lieferanten()).isEmpty();
        verify(kostenstelleRepository, never()).summiereBuchungen(any(), any());
        verify(kostenstelleRepository, never()).monatsSummen(any(), org.mockito.ArgumentMatchers.anyLong(), anyInt());
    }

    @Test
    void unbekannteKostenstelleGibt404() {
        when(kostenstelleRepository.findById(any())).thenReturn(Optional.empty());

        for (long id : new long[] { 0L, -1L, Long.MAX_VALUE }) {
            assertThatThrownBy(() -> service.kennzahlen(id, new KostenstellenBuchungsAnfrage.Zeitraum(2026, null),
                    SICHT)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                        assertThat(e.getReason()).isEqualTo("Diese Kostenstelle gibt es nicht mehr.");
                    });
            assertThatThrownBy(() -> service.buchungen(id, anfrage(null, null, 0, 25), SICHT))
                    .isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> service.export(id, anfrage(null, null, 0, 25), SICHT))
                    .isInstanceOf(ResponseStatusException.class);
        }
        verify(kostenstelleRepository, never()).findeBuchungen(any(), any(), any(), anyInt(), anyInt());
    }

    // ---------- Buchungsliste ----------

    @Test
    void buchungenSeiteMitGesamtSummeUndAbbildung() {
        when(kostenstelleRepository.findById(12L)).thenReturn(Optional.of(kostenstelle(12L, "Fuhrpark", true)));
        Filter filter = new Filter(12L, 2026, null, null, 5L, null);
        when(kostenstelleRepository.findeBuchungen(SICHT, filter, Sortierung.DATUM_AB, 50, 25)).thenReturn(List.of(
                zeile("LIEFERANT_DOKUMENT", 812, 77L, null, 3, true),
                zeile("BELEG_SPLIT", 9, null, 31L, 1, true),
                zeile("BELEG_DIREKT", 31, null, 32L, 1, false)));
        when(kostenstelleRepository.summiereBuchungen(SICHT, filter))
                .thenReturn(new Summe(140, new BigDecimal("12345.67")));
        Lieferanten muster = new Lieferanten();
        muster.setLieferantenname("Muster GmbH");
        when(lieferantenRepository.findById(5L)).thenReturn(Optional.of(muster));

        KostenstellenBuchungenSeiteDto seite = service.buchungen(12L, anfrage("2026", "5", 2, 25), SICHT);

        assertThat(seite.gesamt()).isEqualTo(140);
        assertThat(seite.summe()).isEqualByComparingTo("12345.67");
        assertThat(seite.seite()).isEqualTo(2);
        assertThat(seite.seitenGroesse()).isEqualTo(25);
        assertThat(seite.lieferantName()).isEqualTo("Muster GmbH");
        assertThat(seite.eintraege()).hasSize(3);

        KostenstellenBuchungDto dok = seite.eintraege().get(0);
        assertThat(dok).isEqualTo(new KostenstellenBuchungDto("LIEFERANT_DOKUMENT-812", "LIEFERANT_DOKUMENT",
                LocalDate.of(2026, 3, 14), 5L, "Muster GmbH", "RE-4711", "Reifen", new BigDecimal("300.00"),
                new BigDecimal("100.00"), 50.0, 3, 2025, "RECHNUNG", 77L, null,
                "/api/lieferant-dokumente/77/download", "Rechnung.PDF", "application/pdf"));

        KostenstellenBuchungDto split = seite.eintraege().get(1);
        assertThat(split.schluessel()).isEqualTo("BELEG_SPLIT-9");
        assertThat(split.dateiUrl()).isEqualTo("/api/buchhaltung/belege/31/datei");
        // nicht über mehrere Jahre verteilt: beide Felder leer
        assertThat(split.streckungJahre()).isNull();
        assertThat(split.streckungStartJahr()).isNull();
        assertThat(split.dokumentTyp()).isNull();

        KostenstellenBuchungDto direkt = seite.eintraege().get(2);
        assertThat(direkt.schluessel()).isEqualTo("BELEG_DIREKT-31");
        assertThat(direkt.belegId()).isEqualTo(32L);
        assertThat(direkt.dateiUrl()).isNull();
    }

    @Test
    void unbekannterLieferantIstKeinFehler() {
        when(kostenstelleRepository.findById(12L)).thenReturn(Optional.of(kostenstelle(12L, "Fuhrpark", true)));
        when(kostenstelleRepository.findeBuchungen(any(), any(), any(), anyInt(), anyInt())).thenReturn(List.of());
        when(kostenstelleRepository.summiereBuchungen(any(), any())).thenReturn(new Summe(0, BigDecimal.ZERO));
        when(lieferantenRepository.findById(Long.MAX_VALUE)).thenReturn(Optional.empty());

        KostenstellenBuchungenSeiteDto seite = service.buchungen(12L,
                anfrage(null, String.valueOf(Long.MAX_VALUE), 0, 25), SICHT);

        assertThat(seite.eintraege()).isEmpty();
        assertThat(seite.gesamt()).isZero();
        assertThat(seite.lieferantName()).isNull();
    }

    @Test
    void ohneLieferantFilterWirdKeinLieferantGesucht() {
        when(kostenstelleRepository.findById(12L)).thenReturn(Optional.of(kostenstelle(12L, "Fuhrpark", true)));
        when(kostenstelleRepository.findeBuchungen(any(), any(), any(), anyInt(), anyInt())).thenReturn(List.of());
        when(kostenstelleRepository.summiereBuchungen(any(), any())).thenReturn(new Summe(0, BigDecimal.ZERO));

        assertThat(service.buchungen(12L, anfrage(null, null, 0, 25), SICHT).lieferantName()).isNull();
        verifyNoInteractions(lieferantenRepository);
    }

    @Test
    void mimeTypAusAnhangOderEndung() {
        when(kostenstelleRepository.findById(12L)).thenReturn(Optional.of(kostenstelle(12L, "Fuhrpark", true)));
        when(kostenstelleRepository.summiereBuchungen(any(), any())).thenReturn(new Summe(4, BigDecimal.TEN));
        when(kostenstelleRepository.findeBuchungen(any(), any(), any(), anyInt(), anyInt())).thenReturn(List.of(
                mitDatei("foto.JPG", null), mitDatei("scan.pdf", "Application/PDF; charset=binary"),
                mitDatei("ohne-endung", " "), mitDatei(null, null), mitDatei("seite.html", null)));

        assertThat(service.buchungen(12L, anfrage(null, null, 0, 25), SICHT).eintraege())
                .extracting(KostenstellenBuchungDto::mimeType)
                .containsExactly("image/jpeg", "application/pdf", null, null, null);
    }

    private static Zeile mitDatei(String name, String mime) {
        return new Zeile("BELEG_DIREKT", 1, LocalDate.of(2026, 1, 1), null, null, null, null, BigDecimal.ONE,
                BigDecimal.ONE, 100, 1, 2026, null, null, 1L, name, mime, true);
    }

    // ---------- Export ----------

    @Test
    void exportNimmtAlleTrefferBisZurObergrenzeUndBenenntDieDatei() {
        when(kostenstelleRepository.findById(12L)).thenReturn(Optional.of(kostenstelle(12L, "Büro & Öl", true)));
        Filter filter = new Filter(12L, 2026, null, null, null, null);
        when(kostenstelleRepository.findeBuchungen(eq(SICHT), eq(filter), eq(Sortierung.DATUM_AB), eq(0), eq(10_000)))
                .thenReturn(List.of(zeile("LIEFERANT_DOKUMENT", 812, 77L, null, 3, true)));

        KostenstellenAuswertungService.ExportDatei datei = service.export(12L, anfrage("2026", null, 7, 3), SICHT);

        assertThat(datei.dateiname()).isEqualTo("Kostenstelle-Buero_Oel-2026.csv");
        String csv = new String(datei.inhalt(), StandardCharsets.UTF_8);
        assertThat(csv).contains("\"14.03.2026\";\"Muster GmbH\";\"RE-4711\";\"Reifen\";\"Lieferantenrechnung\";"
                + "\"300,00\";\"100,00\";\"50\";\"3\"");
        assertThat(service.export(12L, anfrage(null, null, 0, 25), SICHT).dateiname())
                .isEqualTo("Kostenstelle-Buero_Oel-alle.csv");
    }
}
