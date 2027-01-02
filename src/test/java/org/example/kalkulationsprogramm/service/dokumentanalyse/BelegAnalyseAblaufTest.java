package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentAnalyseTestAufbau.mitDaten;
import static org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentAnalyseTestAufbau.musterXml;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.service.PreisUebernahmeEvent;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdArtikelPosition;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.example.kalkulationsprogramm.service.textbezug.BelegEingeordnet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

/** Ein gespeicherter Beleg wird ausgelesen: Reihenfolge, Belegart, Preismeldung und Verhalten bei Fehlern. */
class BelegAnalyseAblaufTest {

    private static final KiAnbieterFehler ABGELEHNT = new KiAnbieterFehler("Anfrage abgelehnt.", 400, false);

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;

    @BeforeEach
    void setUp() {
        analyse = new DokumentAnalyseTestAufbau(ablage);
    }

    @Test
    @DisplayName("Reihenfolge: Bankverbindung, Geschäftsdaten, Beleg, Positionen, dann die Einordnung in die Kette")
    void reihenfolge() throws Exception {
        LieferantDokument beleg = analyse.belegMitPdf(40L, null);
        analyse.kiAntwortet("{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}");

        LieferantGeschaeftsdokument daten = analyse.analysiere(beleg);

        assertThat(beleg.getGeschaeftsdaten()).isSameAs(daten);
        var ablauf = inOrder(analyse.bankverbindungen, analyse.geschaeftsdaten, analyse.dokumente, analyse.positionen,
                analyse.ereignisse);
        ablauf.verify(analyse.bankverbindungen).gleicheAb(same(daten), same(beleg), isNull());
        ablauf.verify(analyse.geschaeftsdaten).saveAndFlush(same(daten));
        ablauf.verify(analyse.dokumente).saveAndFlush(same(beleg));
        ablauf.verify(analyse.positionen).ersetzePositionen(same(daten), eq(LieferantDokumentTyp.LIEFERSCHEIN), any());
        ablauf.verify(analyse.ereignisse).publishEvent(new BelegEingeordnet(40L));
        verify(analyse.positionen, never()).meldeAuslesenGescheitert(any());
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(nullValues = "-", value = {
            "RE-1, RECHNUNG", "re 1, RECHNUNG", "Rechnung 1, RECHNUNG", "AB-1, AUFTRAGSBESTAETIGUNG",
            "Auftrags-Nr 1, AUFTRAGSBESTAETIGUNG", "LS-1, LIEFERSCHEIN", "Lieferung 1, LIEFERSCHEIN",
            "AN-1, ANGEBOT", "Angebot 1, ANGEBOT", "4711, -" })
    @DisplayName("Belegart nicht erkannt: sie wird aus der Nummer abgeleitet")
    void belegartAusNummer(String nummer, LieferantDokumentTyp erwartet) throws Exception {
        LieferantDokument beleg = analyse.belegMitPdf(41L, null);
        analyse.kiAntwortet("{\"dokumentNummer\":\"" + nummer + "\"}");

        analyse.analysiere(beleg);

        assertThat(beleg.getTyp()).isEqualTo(erwartet);
    }

    @Test
    @DisplayName("Eine feste Belegart bleibt, auch wenn die KI eine andere erkennt")
    void festeBelegartBleibt() throws Exception {
        LieferantDokument beleg = analyse.belegMitPdf(42L, LieferantDokumentTyp.LIEFERSCHEIN);
        analyse.kiAntwortet("{\"dokumentTyp\":\"RECHNUNG\",\"dokumentNummer\":\"RE-1\",\"betragBrutto\":119}");

        analyse.analysiere(beleg);

        assertThat(beleg.getTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
    }

    @Test
    @DisplayName("Ausdrücklich übergebene Datei wird gelesen statt der abgelegten; den Dateityp bestimmt der Beleg")
    void uebergebeneDatei() throws Exception {
        LieferantDokument beleg = analyse.belegMitPdf(43L, null);
        Path andere = analyse.datei("andere-datei.tmp", new byte[] { 4, 2 });
        analyse.kiAntwortet("{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}");

        analyse.analysiere(beleg, andere);

        assertThat(analyse.kiAufrufe).singleElement().satisfies(aufruf -> {
            assertThat(aufruf.datei()).containsExactly(4, 2);
            assertThat(aufruf.mimeType()).isEqualTo("application/pdf");
        });
    }

    @Nested
    @DisplayName("Fehler")
    class Fehler {

        @Test
        @DisplayName("KI antwortet nicht: neuer Beleg wird leer zur Prüfung gespeichert, Positionen gelten als nicht gelesen")
        void kiAntwortetNicht() throws Exception {
            LieferantDokument beleg = analyse.belegMitPdf(44L, null);
            analyse.kiAntwortet(ABGELEHNT);

            LieferantGeschaeftsdokument daten = analyse.analysiere(beleg);

            assertThat(daten.getDatenquelle()).isEqualTo("AI_FAILED");
            assertThat(daten.getManuellePruefungErforderlich()).isTrue();
            verify(analyse.geschaeftsdaten).saveAndFlush(same(daten));
            verify(analyse.positionen).ersetzePositionen(same(daten), isNull(), isNull());
            verify(analyse.positionen, never()).meldeAuslesenGescheitert(any());
        }

        @Test
        @DisplayName("Speichern scheitert: kein Fehler nach außen, das Auslesen gilt als gescheitert")
        void speichernScheitert() throws Exception {
            LieferantDokument beleg = analyse.belegMitPdf(45L, null);
            analyse.kiAntwortet("{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}");
            doThrow(new IllegalStateException("Datenbank weg")).when(analyse.geschaeftsdaten).saveAndFlush(any());

            assertThat(analyse.analysiere(beleg)).isNull();

            verify(analyse.positionen).meldeAuslesenGescheitert(45L);
        }

        @Test
        @DisplayName("Beleg mit Nummer, aber ohne Lieferant: das Auslesen gilt als gescheitert")
        void ohneLieferant() throws Exception {
            LieferantDokument beleg = analyse.belegMitPdf(46L, null);
            beleg.setLieferant(null);
            analyse.kiAntwortet("{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}");

            assertThat(analyse.analysiere(beleg)).isNull();

            verify(analyse.positionen).meldeAuslesenGescheitert(46L);
        }

        @Test
        @DisplayName("Beleg nicht mehr da: gemeldet wird nur beim direkten Auslesen, nicht beim erneuten über die ID")
        void belegNichtMehrDa() {
            LieferantDokument beleg = analyse.beleg(47L, null, "beleg.pdf");
            when(analyse.dokumente.findById(47L)).thenReturn(Optional.empty());

            assertThat(analyse.reanalysiere(47L)).isNull();
            verifyNoInteractions(analyse.positionen);

            assertThat(analyse.analysiere(beleg)).isNull();
            verify(analyse.positionen).meldeAuslesenGescheitert(47L);
        }
    }

    @Test
    @DisplayName("Erneut auslesen über die ID aktualisiert die vorhandenen Geschäftsdaten")
    void erneutUeberId() throws Exception {
        LieferantDokument beleg = analyse.belegMitPdf(48L, LieferantDokumentTyp.LIEFERSCHEIN);
        LieferantGeschaeftsdokument vorhanden = mitDaten(beleg, "LS-1", null);
        analyse.kiAntwortet("{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-2\"}");

        assertThat(analyse.reanalysiere(48L)).isSameAs(vorhanden);

        assertThat(vorhanden.getDokumentNummer()).isEqualTo("LS-2");
    }

    /** Preise aus KI-Belegen prüft {@code DokumentAnalyseServiceTest}. */
    @Nested
    @DisplayName("Preise aus E-Rechnungen")
    class Preise {

        private List<PreisUebernahmeEvent> preismeldungen() {
            ArgumentCaptor<Object> ereignisse = ArgumentCaptor.forClass(Object.class);
            verify(analyse.ereignisse, org.mockito.Mockito.atLeast(0)).publishEvent(ereignisse.capture());
            return ereignisse.getAllValues().stream().filter(PreisUebernahmeEvent.class::isInstance)
                    .map(PreisUebernahmeEvent.class::cast).toList();
        }

        private void zugferdMit(String typeCode) {
            ZugferdDaten daten = new ZugferdDaten();
            daten.setRechnungsnummer("RE-1");
            daten.setBetrag(new BigDecimal("119.00"));
            daten.setGeschaeftsdokumentart("Rechnung");
            daten.setTypeCode(typeCode);
            daten.setArtikelPositionen(List.of(new ZugferdArtikelPosition("A-1", "Flachstahl", BigDecimal.ONE, "Stk",
                    new BigDecimal("100.00"), "kg", new BigDecimal("100.00"))));
            when(analyse.zugferd.extract(any(), any())).thenReturn(daten);
        }

        @Test
        @DisplayName("ZUGFeRD mit ausgewiesener Belegart meldet die Preise")
        void zugferd() throws Exception {
            LieferantDokument beleg = analyse.belegMitPdf(50L, null);
            zugferdMit("380");

            analyse.analysiere(beleg);

            assertThat(preismeldungen()).singleElement().satisfies(meldung -> {
                assertThat(meldung.lieferant()).isSameAs(beleg.getLieferant());
                assertThat(meldung.quelle()).isEqualTo(PreisQuelle.RECHNUNG);
                assertThat(meldung.belegnummer()).isEqualTo("RE-1");
                assertThat(meldung.positionen()).containsExactly(
                        new PreisUebernahmeService.Position("A-1", new BigDecimal("100.00"), "kg", "Stk"));
            });
        }

        @ParameterizedTest(name = "TypeCode {0}")
        @CsvSource(nullValues = "-", value = { "-", "381", "270", "999" })
        @DisplayName("Ohne ausgewiesene Belegart oder ohne Preisbeleg kein Preis, auch wenn „Rechnung“ angezeigt wird")
        void zugferdOhnePreis(String typeCode) throws Exception {
            LieferantDokument beleg = analyse.belegMitPdf(51L, null);
            zugferdMit(typeCode);

            analyse.analysiere(beleg);

            assertThat(beleg.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(preismeldungen()).isEmpty();
        }

        @Test
        @DisplayName("Reine XML (CII) meldet die Preise, die nicht verwertbare XML nicht")
        void xml() throws Exception {
            when(analyse.zugferd.extractLineItems(any())).thenReturn(List.of(new ZugferdArtikelPosition("A-1",
                    "Flachstahl", BigDecimal.ONE, "Stk", new BigDecimal("24.50"), "Stk", new BigDecimal("24.50"))));
            LieferantDokument gut = analyse.beleg(52L, null, "gut.xml");
            analyse.datei("gut.xml", musterXml("xrechnung-cii.xml"));
            LieferantDokument leer = analyse.beleg(53L, null, "leer.xml");
            analyse.datei("leer.xml", "<Invoice><TypeCode>380</TypeCode></Invoice>");
            analyse.kiAntwortet(ABGELEHNT);

            analyse.analysiere(gut);
            analyse.analysiere(leer);

            assertThat(preismeldungen()).singleElement()
                    .satisfies(meldung -> assertThat(meldung.belegnummer()).isEqualTo("RE-2026-0814"));
        }

        @Test
        @DisplayName("Auslesen ohne Speichern meldet keinen Preis")
        void ohneSpeichern() throws Exception {
            zugferdMit("380");

            analyse.liesOhneSpeichern(analyse.pdf("beleg.pdf", 1), "beleg.pdf");

            verifyNoInteractions(analyse.ereignisse);
        }
    }
}
