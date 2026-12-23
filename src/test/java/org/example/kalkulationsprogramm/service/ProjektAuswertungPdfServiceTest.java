package org.example.kalkulationsprogramm.service;

import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfDesignPruefung;
import org.example.kalkulationsprogramm.service.pdf.PdfFarben;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-Tests für ProjektAuswertungPdfService.
 *
 * Prüft das erzeugte PDF und das Fehlverhalten bei leerem Ergebnis. Gruppieren und Sortieren
 * prüft RegieberichtGruppierungTest.
 */
@ExtendWith(MockitoExtension.class)
class ProjektAuswertungPdfServiceTest {

    @Mock
    private ZeitbuchungRepository zeitbuchungRepository;

    @Mock
    private PdfFirmenDesign pdfFirmenDesign;

    @InjectMocks
    private ProjektAuswertungPdfService service;

    // ─── Hilfs-Factories ─────────────────────────────────────────────────────

    private Mitarbeiter mitarbeiter(String vorname, String nachname, Qualifikation qualifikation) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setQualifikation(qualifikation);
        return m;
    }

    private Zeitbuchung buchungMitMitarbeiter(Mitarbeiter m) {
        Zeitbuchung b = new Zeitbuchung();
        b.setMitarbeiter(m);
        b.setStartZeit(LocalDateTime.of(2026, 4, 7, 8, 0));
        b.setEndeZeit(LocalDateTime.of(2026, 4, 7, 12, 0));
        return b;
    }

    // ─── generatePdf – Fehlverhalten ─────────────────────────────────────────

    @Nested
    @DisplayName("generatePdf – Validierung")
    class GeneratePdfValidierungTests {

        @Test
        @DisplayName("Keine Buchungen im Zeitraum → RuntimeException")
        void keineBuchungen() {
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of());

            assertThatThrownBy(() -> service.generatePdf(1L, null, null, "datum", "asc", "arbeitsgang"))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Keine Buchungen");
        }

        @Test
        @DisplayName("Filter auf einen Mitarbeiter ohne Buchungen im Projekt → RuntimeException (Issue #269)")
        void mitarbeiterFilterOhneTreffer() {
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of(
                    buchungMitMitarbeiter(mitarbeiter("Max", "Mustermann", Qualifikation.MEISTER))));

            assertThatThrownBy(() -> service.generatePdf(1L, null, null, Long.MAX_VALUE, "datum", "asc", "arbeitsgang"))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("Keine Buchungen");
        }
    }

    // ─── generatePdf – Kopfbereich & Verbindlichkeitshinweis ─────────────────

    @Nested
    @DisplayName("generatePdf – Logo und Verbindlichkeitshinweis")
    class GeneratePdfKopfUndHinweisTests {

        private Path erzeugt;

        private Zeitbuchung vollstaendigeBuchung() {
            Kunde k = new Kunde();
            k.setName("Mustermann GmbH");

            Projekt p = new Projekt();
            p.setBauvorhaben("Musterbau Halle 1");
            p.setKundenId(k);
            p.setAuftragsnummer("A-2026-001");

            Zeitbuchung b = buchungMitMitarbeiter(
                    mitarbeiter("Max", "Mustermann", Qualifikation.MEISTER));
            b.setProjekt(p);

            Arbeitsgang ag = new Arbeitsgang();
            ag.setBeschreibung("Montage");
            b.setArbeitsgang(ag);
            return b;
        }

        @AfterEach
        void cleanUp() throws Exception {
            if (erzeugt != null) {
                Files.deleteIfExists(erzeugt);
            }
        }

        /** Liest den Text aller Seiten des PDFs aus. */
        private String extrahiereText(Path pdf) throws Exception {
            try (PdfReader reader = new PdfReader(pdf.toString())) {
                PdfTextExtractor extractor = new PdfTextExtractor(reader);
                StringBuilder sb = new StringBuilder();
                for (int seite = 1; seite <= reader.getNumberOfPages(); seite++) {
                    sb.append(extractor.getTextFromPage(seite)).append('\n');
                }
                return sb.toString();
            }
        }

        @Test
        @DisplayName("Buchung ohne Startzeit bricht den Bericht nicht ab und zählt 0 Stunden")
        void buchungOhneStartzeit() throws Exception {
            Zeitbuchung ohneStart = vollstaendigeBuchung();
            ohneStart.setMitarbeiter(mitarbeiter("Erika", "Beispiel", Qualifikation.MEISTER));
            ohneStart.setStartZeit(null);
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of(ohneStart, vollstaendigeBuchung()));
            when(pdfFirmenDesign.laden()).thenReturn(PdfDesign.aus(null, null, "Musterbetrieb GmbH"));

            erzeugt = service.generatePdf(1L, null, null, "datum", "asc", "arbeitsgang");

            assertThat(extrahiereText(erzeugt))
                    .containsSubsequence("Max Mustermann", "Erika Beispiel")
                    .contains("4.00 h");
        }

        @Test
        @DisplayName("Firmenlogo kommt aus dem Firmendesign")
        void logoWirdGeladen() throws Exception {
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of(vollstaendigeBuchung()));
            when(pdfFirmenDesign.laden()).thenReturn(
                    PdfDesign.aus(null, PdfDesignPruefung.testLogo(), "Musterbetrieb GmbH"));

            erzeugt = service.generatePdf(1L, null, null, "datum", "asc", "arbeitsgang");

            verify(pdfFirmenDesign).laden();
            assertThat(PdfDesignPruefung.anzahlBilder(Files.readAllBytes(erzeugt))).isEqualTo(1);
        }

        @Test
        @DisplayName("Mit Firmenfarbe: Titel, Tabellenkopf, Summen und Kurzhinweis in dieser Farbe")
        void firmenfarbe() throws Exception {
            Zeitbuchung zweite = vollstaendigeBuchung();
            zweite.setStartZeit(LocalDateTime.of(2026, 4, 8, 8, 0));
            zweite.setEndeZeit(LocalDateTime.of(2026, 4, 8, 9, 0));
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of(vollstaendigeBuchung(), zweite));
            when(pdfFirmenDesign.laden()).thenReturn(PdfDesign.aus("#1d4ed8", null, "Musterbetrieb GmbH"));
            Color blau = new Color(0x1d, 0x4e, 0xd8);

            erzeugt = service.generatePdf(1L, null, null, "datum", "asc", "arbeitsgang");
            byte[] pdf = Files.readAllBytes(erzeugt);

            assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, blau)).isTrue();
            assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, PdfFarben.hell(blau))).isTrue();
            assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, PdfFarben.STANDARD_AKZENT)).isFalse();
            assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, new Color(159, 18, 57))).isFalse();
            assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, new Color(254, 242, 242))).isFalse();
        }

        @Test
        @DisplayName("Ohne Firmenfarbe bleibt das bisherige Rot")
        void ohneFirmenfarbe() throws Exception {
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of(vollstaendigeBuchung()));
            when(pdfFirmenDesign.laden()).thenReturn(PdfDesign.aus(null, null, null));

            erzeugt = service.generatePdf(1L, null, null, "datum", "asc", "arbeitsgang");

            assertThat(PdfDesignPruefung.enthaeltFarbe(Files.readAllBytes(erzeugt), PdfFarben.STANDARD_AKZENT))
                    .isTrue();
        }

        @Test
        @DisplayName("Fehlendes Logo → PDF wird trotzdem erzeugt")
        void ohneLogoTrotzdemPdf() throws Exception {
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of(vollstaendigeBuchung()));
            when(pdfFirmenDesign.laden()).thenReturn(PdfDesign.aus(null, null, null));

            erzeugt = service.generatePdf(1L, null, null, "datum", "asc", "arbeitsgang");

            assertThat(Files.size(erzeugt)).isPositive();
        }

        @Test
        @DisplayName("PDF enthält den Verbindlichkeitshinweis zur Lohnabrechnung")
        void hinweisImPdf() throws Exception {
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of(vollstaendigeBuchung()));
            when(pdfFirmenDesign.laden()).thenReturn(PdfDesign.aus(null, null, null));

            erzeugt = service.generatePdf(1L, null, null, "datum", "asc", "arbeitsgang");

            assertThat(extrahiereText(erzeugt))
                    .contains("Verbindlichkeit der ausgewiesenen Zeiten")
                    .contains("Lohnabrechnung");
        }

        @Test
        @DisplayName("Gruppen alphabetisch, absteigend nach Dauer sortiert, mit Zwischen- und Gesamtsummen")
        void gruppenSortierungUndSummen() throws Exception {
            Zeitbuchung lang = vollstaendigeBuchung(); // Montage, 4 h, Meister
            Zeitbuchung kurz = vollstaendigeBuchung();
            kurz.setMitarbeiter(mitarbeiter("Erika", "Mustermann", Qualifikation.FACHARBEITER));
            kurz.setEndeZeit(LocalDateTime.of(2026, 4, 7, 9, 30));
            Zeitbuchung ohneAngaben = new Zeitbuchung();
            ohneAngaben.setProjekt(lang.getProjekt());
            ohneAngaben.setStartZeit(LocalDateTime.of(2026, 4, 9, 7, 0));
            Arbeitsgang abdichten = new Arbeitsgang();
            abdichten.setBeschreibung("Abdichten");
            ohneAngaben.setArbeitsgang(abdichten);
            when(zeitbuchungRepository.findByProjektId(1L)).thenReturn(List.of(kurz, lang, ohneAngaben));
            when(pdfFirmenDesign.laden()).thenReturn(PdfDesign.aus(null, null, null));

            erzeugt = service.generatePdf(1L, null, null, "dauer", "desc", "arbeitsgang");

            String text;
            try (org.apache.pdfbox.pdmodel.PDDocument doc = org.apache.pdfbox.Loader.loadPDF(erzeugt.toFile())) {
                text = new org.apache.pdfbox.text.PDFTextStripper().getText(doc).replaceAll("\\s++", " ");
            }
            assertThat(text).contains("Gruppiert nach: Arbeitsgang")
                    .contains("Bauvorhaben: Musterbau Halle 1", "Kunde: Mustermann GmbH", "Auftrag: A-2026-001");
            assertThat(text).containsSubsequence("Unbekannt – Abdichten – 09.04.26 07:00", "Summe Abdichten 0.00 h",
                    "Max Mustermann Meister Montage – 07.04.26 08:00 12:00", "Erika Mustermann", "09:30",
                    "Summe Meisterstunden 4.00 h", "Summe Facharbeiterstunden 1.50 h", "Summe Montage 5.50 h",
                    "Summe Meisterstunden: 4.00 h", "Summe Facharbeiterstunden: 1.50 h", "Gesamtstunden: 5.50 h",
                    "Verbindlichkeit der ausgewiesenen Zeiten");
        }
    }
}
