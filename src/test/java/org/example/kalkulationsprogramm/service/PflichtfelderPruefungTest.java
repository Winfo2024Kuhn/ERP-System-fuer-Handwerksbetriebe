package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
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
}
