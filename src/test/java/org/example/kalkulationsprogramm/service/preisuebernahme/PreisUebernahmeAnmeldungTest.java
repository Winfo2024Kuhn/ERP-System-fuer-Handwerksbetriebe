package org.example.kalkulationsprogramm.service.preisuebernahme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.service.PreisUebernahmeEvent;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AnalyseMockBasis;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Anmeldung der Positionen eines Belegs bei der Preisübernahme. */
class PreisUebernahmeAnmeldungTest extends AnalyseMockBasis {

    /**
     * Der KI-Pfad hat lange gar keine Preise aktualisiert - der Aufruf war
     * auskommentiert. Diese Tests halten fest, dass die Positionen jetzt
     * tatsaechlich bei der Preisuebernahme angemeldet werden, und zwar
     * unveraendert.
     *
     * <p>Angemeldet, nicht geschrieben: Die Analyse veroeffentlicht nur noch ein
     * {@link PreisUebernahmeEvent}. Ausgefuehrt wird es erst nach dem Commit -
     * geprueft wird hier also der Inhalt der Meldung.
     */
    @Nested
    class PreisuebernahmeAusKiAnalyse {

        private final ObjectMapper echterMapper = JsonMapper.builderWithJackson2Defaults().build();

        @Test
        void reichtStueckpreisPositionenUnveraendertWeiter() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [
                      {"externeArtikelnummer": "HLH-42", "einzelpreis": "62,00",
                       "preiseinheit": "Stück", "mengeneinheit": "Stück"}
                    ]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.RECHNUNG, null, null);

            PreisUebernahmeEvent event = gemeldetesEvent();
            assertThat(event.lieferant()).isSameAs(lieferant);
            assertThat(event.quelle()).isEqualTo(PreisQuelle.RECHNUNG);
            assertThat(event.positionen()).hasSize(1);
            PreisUebernahmeService.Position position = event.positionen().getFirst();
            assertThat(position.externeArtikelnummer()).isEqualTo("HLH-42");
            // Komma-Dezimaltrennzeichen aus dem deutschen PDF muss ankommen.
            assertThat(position.einzelpreis()).isEqualByComparingTo("62.00");
            assertThat(position.preiseinheit()).isEqualTo("Stück");
        }

        @Test
        void reichtDasBelegdatumWeiter() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "A-1", "einzelpreis": 10.00}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.RECHNUNG,
                    java.time.LocalDate.of(2026, 3, 14), null);

            java.util.Date datum = gemeldetesEvent().dokumentDatum();

            assertThat(datum).isNotNull();
            assertThat(datum.toInstant()
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate())
                    .isEqualTo(java.time.LocalDate.of(2026, 3, 14));
        }

        /**
         * Ohne Belegnummer laesst sich spaeter nicht mehr sagen, aus welcher
         * Rechnung ein Preis stammt.
         */
        @Test
        void reichtDieBelegnummerWeiter() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "A-1", "einzelpreis": 10.00}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.RECHNUNG, null,
                    "RE-2026-0815");

            assertThat(gemeldetesEvent().belegnummer()).isEqualTo("RE-2026-0815");
        }

        @Test
        void meldetFehlendePreiseinheitAlsNullStattSieZuRaten() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "X-1", "einzelpreis": 18.50}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.RECHNUNG, null, null);

            PreisUebernahmeEvent event = gemeldetesEvent();
            assertThat(event.positionen().getFirst().preiseinheit()).isNull();
            assertThat(event.positionen().getFirst().mengeneinheit()).isNull();
        }

        @Test
        void buchtAngebotspositionenAlsAngebotsquelle() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "A-1", "einzelpreis": 10.00}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.ANGEBOT, null, null);

            assertThat(gemeldetesEvent().quelle()).isEqualTo(PreisQuelle.ANGEBOT_EMAIL);
        }

        /**
         * Kataloge, Preislisten und Rechnungszusammenstellungen stuft die KI als
         * SONSTIG ein. Dort stehen zwar Zahlen neben Artikelnummern - in die
         * Kalkulation gehoeren sie aber nicht.
         */
        @Test
        void schreibtKeinePreiseAusNichtGeschaeftsdokumenten() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "KAT-1", "einzelpreis": 99.00}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.SONSTIG, null, null);

            verifyNoInteractions(eventPublisher);
        }

        /**
         * Bei nicht erkanntem Typ - etwa wenn die KI-Antwort nicht parsebar war und
         * nur ein Ersatzobjekt entstand - darf ebenfalls nichts geschrieben werden.
         */
        @Test
        void schreibtKeinePreiseBeiUnerkanntemDokumenttyp() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "A-1", "einzelpreis": 10.00}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, null, null, null);

            verifyNoInteractions(eventPublisher);
        }

        /** Eine Gutschrift nennt den erstatteten Betrag, nicht den Einkaufspreis. */
        @Test
        void schreibtKeinePreiseAusGutschriften() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "A-1", "einzelpreis": 4.00}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.GUTSCHRIFT, null, null);

            verifyNoInteractions(eventPublisher);
        }

        /** Ein Lieferschein fuehrt Listen- statt Nettopreise. */
        @Test
        void schreibtKeinePreiseAusLieferscheinen() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "A-1", "einzelpreis": 10.00}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.LIEFERSCHEIN, null, null);

            verifyNoInteractions(eventPublisher);
        }

        @Test
        void ruehrtOhneLieferantNichtsAn() throws Exception {
            String json = """
                    {"artikelPositionen": [{"externeArtikelnummer": "A-1", "einzelpreis": 10.00}]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, null, LieferantDokumentTyp.RECHNUNG, null, null);

            verifyNoInteractions(eventPublisher);
        }

        @Test
        void kommtMitFehlendenUndUnlesbarenFeldernZurecht() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            String json = """
                    {"artikelPositionen": [
                      {"externeArtikelnummer": null, "einzelpreis": "keine Zahl"},
                      {"externeArtikelnummer": "  ", "einzelpreis": 5.00}
                    ]}
                    """;

            invokeVerarbeiteArtikelPositionen(json, lieferant, LieferantDokumentTyp.RECHNUNG, null, null);

            // Aussortiert wird erst im PreisUebernahmeService - hier darf nichts knallen.
            var positionen = gemeldetesEvent().positionen();
            assertThat(positionen).hasSize(2);
            assertThat(positionen.getFirst().externeArtikelnummer()).isNull();
            assertThat(positionen.getFirst().einzelpreis()).isNull();
        }

        @Test
        void ignoriertAntwortOhneArtikelPositionen() throws Exception {
            Lieferanten lieferant = new Lieferanten();
            lieferant.setLieferantenname("Musterlieferant");

            invokeVerarbeiteArtikelPositionen("{\"dokumentTyp\": \"RECHNUNG\"}", lieferant,
                    LieferantDokumentTyp.RECHNUNG, null, null);

            verifyNoInteractions(eventPublisher);
        }

        private void invokeVerarbeiteArtikelPositionen(String json, Lieferanten lieferant,
                LieferantDokumentTyp typ, java.time.LocalDate dokumentDatum, String belegnummer)
                throws Exception {
            kette.preisAnmeldung().verarbeiteArtikelPositionen(echterMapper.readTree(json), lieferant, typ, dokumentDatum, belegnummer);
        }

        /** Das einzige veroeffentlichte Event - alles andere waere ein Fehler. */
        private PreisUebernahmeEvent gemeldetesEvent() {
            ArgumentCaptor<PreisUebernahmeEvent> captor = ArgumentCaptor.forClass(PreisUebernahmeEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            return captor.getValue();
        }
    }
}
