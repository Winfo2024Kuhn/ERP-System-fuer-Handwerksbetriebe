package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Welche Angaben ein Beleg je Typ braucht, damit er nicht in „Zu prüfen“ landet. Geprüft am Ergebnis der
 * Analyse: Ohne eigenes Modell für „Gründlich“ entscheidet die Prüfung allein über die Marke.
 */
class PflichtfelderPruefungTest {

    @TempDir
    Path ablage;

    @ParameterizedTest(name = "{0}: {1} → zur Prüfung: {2}")
    @CsvSource(delimiter = '|', quoteCharacter = '~', value = {
            "RECHNUNG             | 'dokumentNummer':'1','betragBrutto':119       | false",
            "RECHNUNG             | 'dokumentNummer':'1','betragNetto':100        | false",
            "RECHNUNG             | 'dokumentNummer':'1'                          | true",
            "RECHNUNG             | 'betragBrutto':119                            | true",
            "RECHNUNG             | 'dokumentNummer':'1','betragBrutto':0         | false",
            "GUTSCHRIFT           | 'dokumentNummer':'1','betragNetto':-100       | false",
            "GUTSCHRIFT           | 'dokumentNummer':'1'                          | true",
            "GUTSCHRIFT           | 'betragNetto':-100                            | true",
            "ANGEBOT              | 'dokumentNummer':'1','betragNetto':100        | false",
            "ANGEBOT              | 'dokumentNummer':'1'                          | true",
            "ANGEBOT              | 'betragNetto':100                             | true",
            "AUFTRAGSBESTAETIGUNG | 'dokumentNummer':'1'                          | false",
            "AUFTRAGSBESTAETIGUNG | 'betragNetto':100                             | true",
            "LIEFERSCHEIN         | 'dokumentNummer':'1'                          | false",
            "LIEFERSCHEIN         | 'referenzNummer':'AB-1'                       | true",
            "WERKSTOFFZEUGNIS     | 'dokumentNummer':'1'                          | false",
            "WERKSTOFFZEUGNIS     | 'referenzNummer':'LS-1'                       | false",
            "WERKSTOFFZEUGNIS     | 'bestellnummer':'B-1'                         | true",
            "BELEG                | 'dokumentNummer':'1'                          | false",
            "BELEG                | 'betragBrutto':119                            | true",
            // Ohne erkannten Typ zählt nur die Nummer
            "RECHNUNG (Kopie)     | 'dokumentNummer':'1'                          | false",
            "QUITTUNG             | 'betragBrutto':119                            | true",
            // Eine „Nummer“ ohne Ziffer wird beim Lesen verworfen
            "LIEFERSCHEIN         | 'dokumentNummer':'telefonisch'                | true",
    })
    @DisplayName("Pflichtangaben je Belegart")
    void pflichtangaben(String typ, String felder, boolean zurPruefung) throws Exception {
        DokumentAnalyseTestAufbau analyse = new DokumentAnalyseTestAufbau(ablage);
        analyse.kiAntwortet("{\"dokumentTyp\":\"" + typ + "\"," + felder.replace('\'', '"') + "}");

        var daten = analyse.liesOhneSpeichern(analyse.pdf("beleg.pdf", 1), "beleg.pdf");

        assertThat(daten.getManuellePruefungErforderlich()).isEqualTo(zurPruefung);
        assertThat(analyse.kiAufrufe).hasSize(1);
    }

    /**
     * Händler-Werkszeugnisse (z. B. ein Begleitschreiben vor den Hersteller-Zeugnissen)
     * tragen oft keine eigene Nummer, aber die Lieferschein-Nr. – das reicht.
     */
    @Nested
    class WerkstoffzeugnisValidierung {

        private boolean validiere(LieferantGeschaeftsdokument gd, LieferantDokumentTyp typ) {
            return PflichtfelderPruefung.validiereGeschaeftsdaten(gd, typ);
        }

        @Test
        void zeugnisOhneEigeneNummerMitLieferscheinNummerIstVollstaendig() throws Exception {
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setReferenzNummer("90000001/01");

            assertThat(validiere(gd, LieferantDokumentTyp.WERKSTOFFZEUGNIS)).isTrue();
        }

        @Test
        void zeugnisOhneJedeNummerIstUnvollstaendig() throws Exception {
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setReferenzNummer(" ");

            assertThat(validiere(gd, LieferantDokumentTyp.WERKSTOFFZEUGNIS)).isFalse();
        }

        @Test
        void lieferscheinBrauchtWeiterSeineEigeneNummer() throws Exception {
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setReferenzNummer("AB-4711");

            assertThat(validiere(gd, LieferantDokumentTyp.LIEFERSCHEIN)).isFalse();
        }
    }
}
