package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.PositionsZiel;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LieferantDokumentZuordnungServiceTest {

    @Mock private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Mock private LieferantDokumentProjektAnteilRepository projektAnteilRepository;
    @Mock private LieferantDokumentPositionRepository positionRepository;
    @Mock private ProjektRepository projektRepository;
    @Mock private KostenstelleRepository kostenstelleRepository;
    @Mock private ProjektDokumentRepository projektDokumentRepository;
    @Mock private FrontendUserProfileRepository frontendUserProfileRepository;

    private LieferantDokumentZuordnungService service;
    private LieferantGeschaeftsdokument gd;
    private Projekt projektA;
    private Projekt projektB;
    private Kostenstelle lager;

    @BeforeEach
    void setUp() {
        service = new LieferantDokumentZuordnungService(geschaeftsdokumentRepository, projektAnteilRepository,
                positionRepository, projektRepository, kostenstelleRepository, projektDokumentRepository,
                frontendUserProfileRepository);

        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(10L);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        gd = new LieferantGeschaeftsdokument();
        gd.setId(10L);
        gd.setDokument(dokument);
        gd.setDokumentNummer("RE-4711");
        gd.setDokumentDatum(LocalDate.of(2026, 9, 1));
        gd.setBetragNetto(new BigDecimal("1100.00"));
        gd.setBetragBrutto(new BigDecimal("1309.00"));
        when(geschaeftsdokumentRepository.findById(10L)).thenReturn(Optional.of(gd));

        projektA = projekt(1L, "BV Mustermann");
        projektB = projekt(2L, "BV Musterfrau");
        lager = new Kostenstelle();
        lager.setId(9L);
        lager.setBezeichnung("Lager");
        when(projektRepository.findById(1L)).thenReturn(Optional.of(projektA));
        when(projektRepository.findById(2L)).thenReturn(Optional.of(projektB));
        when(kostenstelleRepository.findById(9L)).thenReturn(Optional.of(lager));
        when(projektRepository.findById(99L)).thenReturn(Optional.empty());
        when(projektAnteilRepository.findByDokumentId(10L)).thenReturn(List.of());
    }

    private static Projekt projekt(Long id, String name) {
        Projekt p = new Projekt();
        p.setId(id);
        p.setBauvorhaben(name);
        return p;
    }

    private LieferantDokumentPosition position(long id, PositionsArt art, String betrag) {
        LieferantDokumentPosition p = new LieferantDokumentPosition();
        p.setId(id);
        p.setGeschaeftsdokument(gd);
        p.setPositionNr((int) id);
        p.setPositionsArt(art);
        p.setBezeichnung("Position " + id);
        p.setGesamtpreisNetto(betrag != null ? new BigDecimal(betrag) : null);
        return p;
    }

    private List<LieferantDokumentPosition> rechnungMitFracht() {
        // 700 + 300 Ware, 100 Fracht = 1100 netto
        List<LieferantDokumentPosition> positionen = List.of(
                position(1, PositionsArt.WARE, "700"),
                position(2, PositionsArt.WARE, "300"),
                position(3, PositionsArt.NEBENKOSTEN, "100"));
        when(positionRepository.findByGeschaeftsdokumentId(10L)).thenReturn(positionen);
        return positionen;
    }

    private static DokumentPositionenDto.AufteilungRequest request(PositionsZiel... ziele) {
        return new DokumentPositionenDto.AufteilungRequest(List.of(ziele), List.of());
    }

    @Nested
    class NachPositionen {

        @SuppressWarnings("unchecked")
        @Test
        void speichertBetraegeUndMerktZiele() {
            List<LieferantDokumentPosition> positionen = rechnungMitFracht();

            int anzahl = service.speichereNachPositionen(10L, new DokumentPositionenDto.AufteilungRequest(
                    List.of(new PositionsZiel(1L, 1L, null, null), new PositionsZiel(2L, null, 9L, null)),
                    List.of(new DokumentPositionenDto.ZielDetail(null, 9L, "Lagerware", 3))), null);

            assertThat(anzahl).isEqualTo(2);
            assertThat(positionen.get(0).getProjekt()).isSameAs(projektA);
            assertThat(positionen.get(1).getKostenstelle()).isSameAs(lager);
            assertThat(positionen.get(2).getProjekt()).isNull();

            ArgumentCaptor<List<LieferantDokumentProjektAnteil>> captor = ArgumentCaptor.forClass(List.class);
            verify(projektAnteilRepository).saveAll(captor.capture());
            List<LieferantDokumentProjektAnteil> anteile = captor.getValue();
            // Projekt brutto: 70 % von 1309
            assertThat(anteile.get(0).getBerechneterBetrag()).isEqualByComparingTo("916.30");
            // Kostenstelle netto: 30 % von 1100, mit Streckung und Beschreibung
            assertThat(anteile.get(1).getBerechneterBetrag()).isEqualByComparingTo("330.00");
            assertThat(anteile.get(1).getStreckungJahre()).isEqualTo(3);
            assertThat(anteile.get(1).getBeschreibung()).isEqualTo("Lagerware");
            // Positionsaufteilung darf nicht wieder gelöscht werden
            verify(positionRepository, never()).entferneZuordnungen(anyLong());
        }

        @Test
        void offenePositionVerhindertSpeichern() {
            rechnungMitFracht();

            assertThatThrownBy(() -> service.speichereNachPositionen(10L,
                    request(new PositionsZiel(1L, 1L, null, null)), null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Eine Position hat noch kein Projekt.");
            verify(projektAnteilRepository, never()).saveAll(anyList());
        }

        @Test
        void fremdePositionWirdAbgelehnt() {
            rechnungMitFracht();

            assertThatThrownBy(() -> service.speichereNachPositionen(10L,
                    request(new PositionsZiel(1L, 1L, null, null), new PositionsZiel(2L, 1L, null, null),
                            new PositionsZiel(555L, 1L, null, null)), null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("gehört nicht zu diesem Dokument");
        }

        @Test
        void projektUndKostenstelleZugleichAbgelehnt() {
            rechnungMitFracht();

            assertThatThrownBy(() -> service.speichereNachPositionen(10L,
                    request(new PositionsZiel(1L, 1L, 9L, null), new PositionsZiel(2L, 1L, null, null)), null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void unbekanntesProjekt() {
            rechnungMitFracht();

            assertThatThrownBy(() -> service.speichereNachPositionen(10L,
                    request(new PositionsZiel(1L, 99L, null, null), new PositionsZiel(2L, 1L, null, null)), null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Projekt nicht gefunden");
            verify(projektAnteilRepository, never()).saveAll(anyList());
        }

        @Test
        void ohnePreiseNichtSpeicherbar() {
            when(positionRepository.findByGeschaeftsdokumentId(10L))
                    .thenReturn(List.of(position(1, PositionsArt.WARE, null)));

            assertThatThrownBy(() -> service.speichereNachPositionen(10L,
                    request(new PositionsZiel(1L, 1L, null, null)), null))
                    .hasMessageContaining("keine Preise");
        }

        @Test
        void ohnePositionenNichtSpeicherbar() {
            when(positionRepository.findByGeschaeftsdokumentId(10L)).thenReturn(List.of());

            assertThatThrownBy(() -> service.speichereNachPositionen(10L, request(), null))
                    .hasMessageContaining("noch keine Positionen");
        }

        @SuppressWarnings("unchecked")
        @Test
        void zuschlagMitBezugWirdGemerktUndNurDortVerbucht() {
            // Issue #242: Fracht (Pos. 3) gehört nur zur Lagerware (Pos. 2).
            List<LieferantDokumentPosition> positionen = rechnungMitFracht();

            service.speichereNachPositionen(10L, request(new PositionsZiel(1L, 1L, null, null),
                    new PositionsZiel(2L, null, 9L, null), new PositionsZiel(3L, null, null, List.of(2L))), null);

            assertThat(positionen.get(2).getBezugPositionIds()).containsExactly(2L);
            ArgumentCaptor<List<LieferantDokumentProjektAnteil>> captor = ArgumentCaptor.forClass(List.class);
            verify(projektAnteilRepository).saveAll(captor.capture());
            // Projekt brutto: 700 von 1100 netto → 833,00 von 1309; Lager netto: 300 + 100 Fracht
            assertThat(captor.getValue().get(0).getBerechneterBetrag()).isEqualByComparingTo("833.00");
            assertThat(captor.getValue().get(1).getBerechneterBetrag()).isEqualByComparingTo("400.00");
        }

        @Test
        void gespeicherterBezugGiltOhneNeueAngabe() {
            List<LieferantDokumentPosition> positionen = rechnungMitFracht();
            positionen.get(2).getBezugPositionIds().add(2L);

            var vorschau = service.vorschau(10L, List.of(new PositionsZiel(1L, 1L, null, null),
                    new PositionsZiel(2L, null, 9L, null)));

            assertThat(vorschau.nebenkostenMitBezug()).isEqualByComparingTo("100");
            assertThat(vorschau.ziele()).extracting(z -> z.betragNetto().toPlainString())
                    .containsExactly("700.00", "400.00");
            assertThat(vorschau.ziele().get(1).nebenkostenMitBezug()).isEqualByComparingTo("100");
        }

        @Test
        void leererBezugVerteiltWiederAufAlle() {
            List<LieferantDokumentPosition> positionen = rechnungMitFracht();
            positionen.get(2).getBezugPositionIds().add(2L);

            var vorschau = service.vorschau(10L, List.of(new PositionsZiel(1L, 1L, null, null),
                    new PositionsZiel(2L, null, 9L, null), new PositionsZiel(3L, null, null, List.of())));

            assertThat(vorschau.nebenkostenMitBezug()).isEqualByComparingTo("0");
            assertThat(vorschau.ziele()).extracting(z -> z.betragNetto().toPlainString())
                    .containsExactly("770.00", "330.00");
            // Nur die Vorschau – der gespeicherte Bezug bleibt.
            assertThat(positionen.get(2).getBezugPositionIds()).containsExactly(2L);
        }

        @Test
        void warenpositionKannKeinenBezugHaben() {
            rechnungMitFracht();

            assertThatThrownBy(() -> service.vorschau(10L, List.of(new PositionsZiel(1L, 1L, null, List.of(2L)))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Nur Nebenkosten und Rabatte können zu einzelnen Positionen gehören.");
        }

        @Test
        void bezugNurAufWareDiesesBelegs() {
            rechnungMitFracht();

            assertThatThrownBy(() -> service.vorschau(10L, List.of(new PositionsZiel(3L, null, null, List.of(3L)))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Ein Zuschlag kann nur zu Warenpositionen dieses Belegs gehören.");
            assertThatThrownBy(() -> service.vorschau(10L, List.of(new PositionsZiel(3L, null, null, List.of(555L)))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Ein Zuschlag kann nur zu Warenpositionen dieses Belegs gehören.");
            // Leere Liste an Ware ist harmlos (nichts zu merken).
            var vorschau = service.vorschau(10L, List.of(new PositionsZiel(1L, 1L, null, List.of())));
            assertThat(vorschau.nichtZugeordnet()).isEqualTo(1);
        }

        @Test
        void vorschauOhneSpeichern() {
            rechnungMitFracht();

            var vorschau = service.vorschau(10L, List.of(new PositionsZiel(1L, 1L, null, null)));

            assertThat(vorschau.nichtZugeordnet()).isEqualTo(1);
            assertThat(vorschau.speicherbar()).isFalse();
            assertThat(vorschau.hinweis()).contains("noch kein Projekt");
            assertThat(vorschau.nebenkosten()).isEqualByComparingTo("100");
            assertThat(vorschau.ziele()).singleElement()
                    .satisfies(z -> assertThat(z.anteilProzent()).isEqualByComparingTo("100.00"));
            verify(projektAnteilRepository, never()).saveAll(anyList());
        }

        @Test
        void uebersichtMitAbweichungUndZiel() {
            List<LieferantDokumentPosition> positionen = rechnungMitFracht();
            positionen.get(0).setProjekt(projektA);
            projektA.setAuftragsnummer("2026/11/09600");
            Kunde kunde = new Kunde();
            kunde.setName("Max Mustermann");
            projektA.setKundenId(kunde);
            gd.setBetragNetto(new BigDecimal("1200.00"));

            var uebersicht = service.positionsUebersicht(10L);

            assertThat(uebersicht.auslesbar()).isTrue();
            assertThat(uebersicht.summePositionen()).isEqualByComparingTo("1100");
            assertThat(uebersicht.abweichung()).isEqualByComparingTo("100.00");
            assertThat(uebersicht.abweichungAuffaellig()).isTrue();
            assertThat(uebersicht.nachPositionenAufgeteilt()).isTrue();
            assertThat(uebersicht.positionen().getFirst().projektName()).isEqualTo("BV Mustermann");
            assertThat(uebersicht.positionen().getFirst().projektAuftragsnummer()).isEqualTo("2026/11/09600");
            assertThat(uebersicht.positionen().getFirst().projektKunde()).isEqualTo("Max Mustermann");
            // Positionen ohne Projekt haben keine Projektangaben
            assertThat(uebersicht.positionen().get(1).projektAuftragsnummer()).isNull();
            assertThat(uebersicht.positionen().get(1).projektKunde()).isNull();
            assertThat(uebersicht.positionen().getFirst().bezugPositionIds()).isEmpty();
        }

        @Test
        void unbekanntesDokument() {
            assertThatThrownBy(() -> service.positionsUebersicht(12345L)).isInstanceOf(NoSuchElementException.class);
            assertThatThrownBy(() -> service.positionsUebersicht(-1L)).isInstanceOf(NoSuchElementException.class);
            assertThatThrownBy(() -> service.positionsUebersicht(null)).isInstanceOf(NoSuchElementException.class);
        }
    }

    @Nested
    class ProzentUndBetrag {

        @Test
        void hebtPositionsaufteilungAuf() {
            int anzahl = service.speichereAnteile(10L, List.of(
                    new LieferantDokumentZuordnungService.Anteil(1L, null, null, new BigDecimal("60"), null, null),
                    new LieferantDokumentZuordnungService.Anteil(2L, null, null, new BigDecimal("40"), null, null)),
                    null);

            assertThat(anzahl).isEqualTo(2);
            verify(positionRepository).entferneZuordnungen(10L);
        }

        @Test
        void pruefungVorDemLoeschen() {
            assertThatThrownBy(() -> service.speichereAnteile(10L, List.of(
                    new LieferantDokumentZuordnungService.Anteil(99L, null, new BigDecimal("10"), null, null, null)),
                    null)).hasMessageContaining("Projekt nicht gefunden");
            verify(projektAnteilRepository, never()).deleteAll(anyList());
        }

        @Test
        void ungueltigeAnteile() {
            assertThatThrownBy(() -> service.speichereAnteile(10L, List.of(
                    new LieferantDokumentZuordnungService.Anteil(1L, null, BigDecimal.TEN, BigDecimal.TEN, null, null)),
                    null)).hasMessage("Nur Prozent oder Betrag angeben");
            assertThatThrownBy(() -> service.speichereAnteile(10L, List.of(
                    new LieferantDokumentZuordnungService.Anteil(1L, null, null, new BigDecimal("101"), null, null)),
                    null)).hasMessageContaining("zwischen 0 und 100");
            assertThatThrownBy(() -> service.speichereAnteile(10L, List.of(
                    new LieferantDokumentZuordnungService.Anteil(1L, null, new BigDecimal("2000"), null, null, null)),
                    null)).hasMessageContaining("Rechnungsbetrag");
            assertThatThrownBy(() -> service.speichereAnteile(10L, List.of(
                    new LieferantDokumentZuordnungService.Anteil(null, 9L, null, BigDecimal.TEN, null, 21)),
                    null)).hasMessageContaining("Streckung");
        }

        @Test
        void aufhebenLoeschtAuchPositionsziele() {
            service.hebeZuordnungAuf(10L);

            verify(positionRepository).entferneZuordnungen(10L);
            verify(geschaeftsdokumentRepository).save(gd);
            assertThat(gd.getLagerbestellung()).isFalse();
        }
    }

    @Test
    void pdfKopieVerlaesstNieDasAnhangVerzeichnis() throws Exception {
        java.nio.file.Path basis = java.nio.file.Files.createTempDirectory("zuordnung-test");
        try {
            setzeFeld("attachmentDir", basis.resolve("anhaenge").toString());
            setzeFeld("uploadDir", basis.resolve("projekte").toString());
            // Datei außerhalb des Anhang-Verzeichnisses, auf die ein manipulierter Name zeigt
            java.nio.file.Files.writeString(basis.resolve("geheim.pdf"), "%PDF");
            var lieferant = new org.example.kalkulationsprogramm.domain.Lieferanten();
            lieferant.setId(4L);
            var email = new org.example.kalkulationsprogramm.domain.Email();
            email.setLieferant(lieferant);
            var anhang = new org.example.kalkulationsprogramm.domain.EmailAttachment();
            anhang.setEmail(email);
            anhang.setStoredFilename("../../geheim.pdf");
            gd.getDokument().setAttachment(anhang);

            service.speichereAnteile(10L, List.of(
                    new LieferantDokumentZuordnungService.Anteil(1L, null, null, new BigDecimal("100"), null, null)),
                    null);

            verify(projektDokumentRepository, never()).save(org.mockito.ArgumentMatchers.any());
        } finally {
            try (var dateien = java.nio.file.Files.walk(basis)) {
                dateien.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    private void setzeFeld(String name, Object wert) throws Exception {
        var feld = LieferantDokumentZuordnungService.class.getDeclaredField(name);
        feld.setAccessible(true);
        feld.set(service, wert);
    }

    @Test
    void auffaelligeAbweichung() {
        assertThat(LieferantDokumentZuordnungService.istAuffaellig(new BigDecimal("0.80"), new BigDecimal("10"))).isFalse();
        assertThat(LieferantDokumentZuordnungService.istAuffaellig(new BigDecimal("5"), new BigDecimal("1000"))).isFalse();
        assertThat(LieferantDokumentZuordnungService.istAuffaellig(new BigDecimal("15"), new BigDecimal("1000"))).isTrue();
        assertThat(LieferantDokumentZuordnungService.istAuffaellig(null, null)).isFalse();
    }

    @Nested
    class NachMengeGeteilt {

        private DokumentPositionenDto.PositionsZiel geteilt(long id, DokumentPositionenDto.Teilmenge... teile) {
            return new PositionsZiel(id, null, null, null, List.of(teile));
        }

        private DokumentPositionenDto.Teilmenge projekt(long id, String menge) {
            return new DokumentPositionenDto.Teilmenge(id, null, new BigDecimal(menge));
        }

        private List<LieferantDokumentPosition> rechnungMitMengen() {
            List<LieferantDokumentPosition> positionen = rechnungMitFracht();
            positionen.get(0).setMenge(new BigDecimal("10.000"));
            positionen.get(0).setMengeneinheit("Stk");
            return positionen;
        }

        private void lehntAb(String meldung, PositionsZiel ziel) {
            assertThatThrownBy(() -> service.vorschau(10L, List.of(ziel, new PositionsZiel(2L, 1L, null, null))))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage(meldung);
        }

        @Test
        void speichertTeilmengenUndDenBelegbetrag() {
            var positionen = rechnungMitMengen();

            service.speichereNachPositionen(10L, request(geteilt(1, projekt(1, "3"), projekt(2, "7")),
                    new PositionsZiel(2L, null, 9L, null)), null);

            assertThat(positionen.get(0).getProjekt()).isNull();
            assertThat(positionen.get(0).zielanteile()).extracting(z -> z.projektId() + ":" + z.menge())
                    .containsExactlyInAnyOrder("1:3", "2:7");
            assertThat(positionen.get(1).getKostenstelle()).isSameAs(lager);
            var uebersicht = service.positionsUebersicht(10L);
            assertThat(uebersicht.nachPositionenAufgeteilt()).isTrue();
            assertThat(uebersicht.positionen().get(0).projektId()).isNull();
            assertThat(uebersicht.positionen().get(0).aufteilung())
                    .extracting(DokumentPositionenDto.PositionsAnteil::projektName)
                    .containsExactlyInAnyOrder("BV Mustermann", "BV Musterfrau");
            assertThat(uebersicht.positionen().get(1).aufteilung()).isEmpty();
        }

        @Test
        void einZielMitGanzerMengeStehtDirektAnDerPosition() {
            var positionen = rechnungMitMengen();

            service.speichereNachPositionen(10L, request(geteilt(1, projekt(1, "10")),
                    new PositionsZiel(2L, 1L, null, null)), null);

            assertThat(positionen.get(0).getProjekt()).isSameAs(projektA);
            assertThat(service.positionsUebersicht(10L).positionen().get(0).aufteilung()).isEmpty();
        }

        @Test
        void prueftDieTeilmengen() {
            rechnungMitMengen();

            lehntAb("Die Teilmengen müssen zusammen 10 Stk ergeben.", geteilt(1, projekt(1, "3"), projekt(2, "6.999")));
            lehntAb("Jede Teilmenge muss größer als 0 sein.", geteilt(1, projekt(1, "0"), projekt(2, "10")));
            lehntAb("Eine Teilmenge darf höchstens drei Nachkommastellen haben.",
                    geteilt(1, projekt(1, "3.0001"), projekt(2, "6.9999")));
            lehntAb("Jedes Projekt und jede Kostenstelle darf bei einer Position nur einmal vorkommen.",
                    geteilt(1, projekt(1, "3"), projekt(1, "7")));
            lehntAb("Eine Teilmenge gehört entweder zu einem Projekt oder zu einer Kostenstelle.",
                    geteilt(1, new DokumentPositionenDto.Teilmenge(1L, 9L, BigDecimal.TEN)));
            lehntAb("Diese Position hat keine Menge und lässt sich nicht teilen.",
                    geteilt(2, projekt(1, "1"), projekt(2, "1")));
            lehntAb("Nur Warenpositionen lassen sich nach Menge teilen.", geteilt(3, projekt(1, "1")));
            lehntAb("Eine Position hat entweder ein Ziel oder Teilmengen.",
                    new PositionsZiel(1L, 1L, null, null, List.of(projekt(2, "10"))));
        }

        @Test
        void geteilteGutschriftBleibtInDerSummeGenau() {
            var positionen = rechnungMitMengen();
            gd.getDokument().setTyp(LieferantDokumentTyp.GUTSCHRIFT);
            gd.setBetragNetto(new BigDecimal("-1100.00"));
            gd.setBetragBrutto(new BigDecimal("-1309.00"));
            positionen.forEach(p -> p.setGesamtpreisNetto(p.getGesamtpreisNetto().negate()));
            positionen.get(0).setMenge(new BigDecimal("-10"));

            var vorschau = service.vorschau(10L, List.of(geteilt(1, projekt(1, "3.333"), projekt(2, "6.667")),
                    new PositionsZiel(2L, 1L, null, null)));

            assertThat(vorschau.speicherbar()).isTrue();
            assertThat(vorschau.ziele().stream().map(DokumentPositionenDto.ZielBetrag::betragBrutto)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("1309.00");
        }
    }
}
