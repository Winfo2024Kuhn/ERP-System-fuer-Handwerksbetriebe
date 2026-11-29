package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Feste Kontenbereiche SKR03/SKR04 → Kostengruppe. Je Bereich der erste und letzte Wert,
 * dazu die Grenzen zu den Bereichen, die nie gespeichert werden.
 */
class KontenrahmenZuordnungTest {

    @ParameterizedTest(name = "SKR03 {0} → {1}")
    @CsvSource({
            // Raum
            "4200, RAUM", "4210, RAUM", "4299, RAUM", "2375, RAUM",
            // Steuern/Abgaben ohne Ertragsteuer
            "4300, SONSTIGES", "4319, SONSTIGES", "4330, SONSTIGES", "4359, SONSTIGES",
            // Versicherungen & Beiträge
            "4360, VERSICHERUNG_BEITRAG", "4380, VERSICHERUNG_BEITRAG", "4399, VERSICHERUNG_BEITRAG",
            "4400, SONSTIGES", "4499, SONSTIGES",
            // Fahrzeuge
            "4500, FAHRZEUG", "4510, FAHRZEUG", "4570, FAHRZEUG", "4599, FAHRZEUG",
            // Werbung, Reisen
            "4600, WERBUNG", "4650, WERBUNG", "4659, WERBUNG",
            "4660, REISE", "4699, REISE",
            // Warenabgabe
            "4700, SONSTIGES", "4779, SONSTIGES", "4790, SONSTIGES", "4799, SONSTIGES",
            // Reparaturen, Leasing technische Anlagen
            "4800, INSTANDHALTUNG_WERKZEUG", "4806, INSTANDHALTUNG_WERKZEUG", "4819, INSTANDHALTUNG_WERKZEUG",
            // Abschreibungen
            "4820, ABSCHREIBUNG", "4830, ABSCHREIBUNG", "4855, ABSCHREIBUNG", "4899, ABSCHREIBUNG",
            // Verschiedene Kosten
            "4900, SONSTIGES", "4908, SONSTIGES",
            "4910, BUERO_TELEFON", "4920, BUERO_TELEFON", "4930, BUERO_TELEFON", "4944, BUERO_TELEFON",
            "4945, SONSTIGES",
            "4950, BERATUNG", "4955, BERATUNG", "4959, BERATUNG",
            "4960, INSTANDHALTUNG_WERKZEUG", "4969, INSTANDHALTUNG_WERKZEUG",
            "4970, ZINSEN_BANK", "4979, ZINSEN_BANK",
            "4980, INSTANDHALTUNG_WERKZEUG", "4985, INSTANDHALTUNG_WERKZEUG", "4989, INSTANDHALTUNG_WERKZEUG",
            // Zinsen
            "2100, ZINSEN_BANK", "2110, ZINSEN_BANK", "2149, ZINSEN_BANK"
    })
    void skr03(String konto, BwaKostengruppe gruppe) {
        assertThat(KontenrahmenZuordnung.kostengruppe(konto, BwaKontenrahmen.SKR03)).contains(gruppe);
    }

    @ParameterizedTest(name = "SKR03 {0} wird nie gespeichert")
    @ValueSource(strings = {
            "0027", "0480", "1200", "1576",          // Anlagen, Bank, Vorsteuer
            "1800", "1850", "1890", "1899",          // Privat
            "2000", "2099", "2150", "2200", "2280", "2300", "2374", "2376", "2400", "2999", // neutral, Ertragsteuern
            "3000", "3100", "3400", "3999",          // Wareneingang, Fremdleistungen
            "4000", "4099",                          // Material
            "4100", "4120", "4130", "4138", "4140", "4199", // Löhne, Sozialabgaben
            "4320", "4329",                          // Gewerbesteuer
            "4780", "4789",                          // Fremdarbeiten Vertrieb
            "4909",                                  // Fremdleistungen
            "4946", "4948", "4949",                  // freiwillige Sozialleistungen, Vergütung Mitunternehmer
            "4990", "4999",                          // kalkulatorische Kosten
            "8000", "8400", "8999",                  // Erlöse
            "9000", "9999"
    })
    void skr03NichtSpeichern(String konto) {
        assertThat(KontenrahmenZuordnung.kostengruppe(konto, BwaKontenrahmen.SKR03)).isEmpty();
    }

    @ParameterizedTest(name = "SKR04 {0} → {1}")
    @CsvSource({
            "6200, ABSCHREIBUNG", "6220, ABSCHREIBUNG", "6260, ABSCHREIBUNG", "6299, ABSCHREIBUNG",
            "6300, SONSTIGES", "6302, SONSTIGES", "6304, SONSTIGES",
            "6305, RAUM", "6310, RAUM", "6325, RAUM", "6359, RAUM",
            "6360, SONSTIGES", "6389, SONSTIGES",
            "6400, VERSICHERUNG_BEITRAG", "6420, VERSICHERUNG_BEITRAG", "6449, VERSICHERUNG_BEITRAG",
            "6450, INSTANDHALTUNG_WERKZEUG", "6495, INSTANDHALTUNG_WERKZEUG", "6499, INSTANDHALTUNG_WERKZEUG",
            "6500, FAHRZEUG", "6520, FAHRZEUG", "6599, FAHRZEUG",
            "6600, WERBUNG", "6640, WERBUNG", "6649, WERBUNG",
            "6650, REISE", "6699, REISE",
            "6700, SONSTIGES", "6779, SONSTIGES", "6790, SONSTIGES", "6799, SONSTIGES",
            "6800, BUERO_TELEFON", "6805, BUERO_TELEFON", "6815, BUERO_TELEFON", "6820, BUERO_TELEFON",
            "6821, SONSTIGES",
            "6825, BERATUNG", "6830, BERATUNG", "6834, BERATUNG",
            "6835, INSTANDHALTUNG_WERKZEUG", "6845, INSTANDHALTUNG_WERKZEUG", "6854, INSTANDHALTUNG_WERKZEUG",
            "6855, ZINSEN_BANK", "6859, ZINSEN_BANK",
            "6860, SONSTIGES", "6879, SONSTIGES",
            "7300, ZINSEN_BANK", "7310, ZINSEN_BANK", "7399, ZINSEN_BANK",
            "7650, SONSTIGES", "7679, SONSTIGES", "7680, RAUM", "7685, FAHRZEUG", "7699, SONSTIGES"
    })
    void skr04(String konto, BwaKostengruppe gruppe) {
        assertThat(KontenrahmenZuordnung.kostengruppe(konto, BwaKontenrahmen.SKR04)).contains(gruppe);
    }

    @ParameterizedTest(name = "SKR04 {0} wird nie gespeichert")
    @ValueSource(strings = {
            "0100", "1800", "1999",                  // Anlagen, Bank
            "2000", "2100", "2199", "2999",          // Eigenkapital, Privat
            "4000", "4400", "4999",                  // Erlöse
            "5000", "5900", "5999",                  // Material, Fremdleistungen
            "6000", "6010", "6020", "6110", "6120", "6199", // Personal
            "6303",                                  // Fremdleistungen
            "6390", "6399",                          // Spenden
            "6780", "6789",                          // Fremdarbeiten Vertrieb
            "6822", "6823", "6824",                  // freiwillige Sozialleistungen, Mitunternehmer
            "6880", "6899",                          // Kursdifferenzen, Anlagenabgang
            "6900", "6930", "6970", "6999",          // Verluste, Forderungsverluste, kalkulatorisch
            "7000", "7299", "7400", "7600", "7610", "7649", // Erträge, Ertragsteuern
            "7700", "8000", "9000"
    })
    void skr04NichtSpeichern(String konto) {
        assertThat(KontenrahmenZuordnung.kostengruppe(konto, BwaKontenrahmen.SKR04)).isEmpty();
    }

    @ParameterizedTest(name = "Privatanteil {0} {1} mindert {2}")
    @CsvSource({
            // Verwendung von Gegenständen für Zwecke außerhalb des Unternehmens (Kfz, Telefon)
            "8921, SKR03, FAHRZEUG", "8924, SKR03, FAHRZEUG", "8922, SKR03, BUERO_TELEFON", "8918, SKR03, BUERO_TELEFON",
            "4645, SKR04, FAHRZEUG", "4639, SKR04, FAHRZEUG", "4646, SKR04, BUERO_TELEFON", "4638, SKR04, BUERO_TELEFON"
    })
    void privatanteilKfzUndTelefonMindertDieKostengruppe(String konto, BwaKontenrahmen rahmen, BwaKostengruppe gruppe) {
        assertThat(KontenrahmenZuordnung.kostengruppe(konto, rahmen)).contains(gruppe);
    }

    @ParameterizedTest(name = "SKR03 {0}: übrige Erlöse bleiben draußen")
    @ValueSource(strings = {"8920", "8923", "8925", "8919", "8906"})
    void andereVerwendungskontenSKR03BleibenDraussen(String konto) {
        assertThat(KontenrahmenZuordnung.kostengruppe(konto, BwaKontenrahmen.SKR03)).isEmpty();
    }

    @ParameterizedTest(name = "SKR04 {0}: übrige Erlöse bleiben draußen")
    @ValueSource(strings = {"4640", "4637", "4630", "4644", "4647"})
    void andereVerwendungskontenSKR04BleibenDraussen(String konto) {
        assertThat(KontenrahmenZuordnung.kostengruppe(konto, BwaKontenrahmen.SKR04)).isEmpty();
    }

    @Test
    void ohneKontenrahmenWirdNichtsZugeordnet() {
        assertThat(KontenrahmenZuordnung.kostengruppe("4360", BwaKontenrahmen.UNBEKANNT)).isEmpty();
        assertThat(KontenrahmenZuordnung.kostengruppe("4360", null)).isEmpty();
    }

    @ParameterizedTest(name = "Kontonummer \"{0}\" ist keine Sachkonto-Nummer")
    @ValueSource(strings = {"", " ", "43", "436", "43600", "10000", "70001", "43a0", "-4360", "4360.0"})
    void nurVierstelligeSachkonten(String konto) {
        // Personenkonten (Debitoren/Kreditoren, 5-stellig) und Unsinn werden nie gespeichert.
        assertThat(KontenrahmenZuordnung.kostengruppe(konto, BwaKontenrahmen.SKR03)).isEmpty();
    }

    @Test
    void nullKontoWirdNichtGespeichert() {
        assertThat(KontenrahmenZuordnung.kostengruppe(null, BwaKontenrahmen.SKR03)).isEmpty();
    }

    @Test
    void fuehrendeNullenUndLeerzeichenZaehlenNicht() {
        assertThat(KontenrahmenZuordnung.kostengruppe(" 4360 ", BwaKontenrahmen.SKR03))
                .contains(BwaKostengruppe.VERSICHERUNG_BEITRAG);
    }
}
