package org.example.kalkulationsprogramm.service.textbezug;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BelegnummerImTextTest {

    private static boolean nennt(String text, String nummer) {
        return new BelegnummerImText(text, "RE-2026-0815").nennt(nummer);
    }

    @ParameterizedTest(name = "{0} nennt {1}")
    @CsvSource(delimiter = '|', value = {
            "Ursprünglicher Auftrag AU-2026-1234 | AU-2026-1234",
            "unser auftrag au-2026-1234 vom 01.07.2026 | AU-2026-1234",
            "Auftrag AU 2026 1234 | AU-2026-1234",
            "Auftrag AU_2026/1234. Vielen Dank | AU-2026-1234",
            "Auftrag AU - 2026 - 1234 | AU-2026-1234",
            "Auftrag AU20261234 | AU-2026-1234",
            "Auftrag AU-2026-1234 | AU20261234",
            "Lieferschein (LS12345), danke | LS-12345",
            "Lieferscheine: 12345, 12346 | 12345",
            "Lieferscheine: 12345, 12346 | 12346",
            "Lieferscheine: 12345,LS-12346 | 12345",
            "Auftrag-Nr.12345 | 12345",
            "Auftrag: 12345 | 12345",
            "Auftrag 12345: Geländer | 12345",
            "Auftrag 12345. | 12345",
            "Auftrag/Datum: AU-12345 / 01.07.2026 | AU-12345",
            "Auftrag/Datum: AU-12345/01.07.2026 | AU-12345",
            "vom 01.07.2026 / AU-12345 | AU-12345",
            "AU-12345 - Halle Nord | AU-12345",
            "RL 12 - 98700001/01 | RL 12 - 98700001/01",
            "Auftrag 99 2 01234 | 99-2-01234",
    })
    void findetGanzeNummer(String text, String nummer) {
        assertThat(nennt(text, nummer)).isTrue();
    }

    @ParameterizedTest(name = "{0} nennt nicht {1}")
    @CsvSource(delimiter = '|', value = {
            // Teiltreffer
            "Auftrag AU-12345-01 | AU-12345",
            "Auftrag AU-12345/2 | AU-12345",
            "Auftrag AU-12345 - 01 | AU-12345",
            "Auftrag AU-123456 | AU-12345",
            "Auftrag AU-12345a | AU-12345",
            "Auftrag XAU-12345 | AU-12345",
            "Auftrag 99-12345 | 12345",
            "Auftrag 99 - 12345 | 12345",
            "Auftrag AU-12345 | 12345",
            "Auftrag 12345.02 | 12345",
            "www.12345.example | 12345",
            // andere Zählung: Die Trennung gehört zur Nummer
            "Auftrag AU-1234 5 Stück | AU-12345",
            "Auftrag AU-1234 5 Stück | AU-1234/5",
            "Auftrag AU-12345 | AU-1234/5",
            "Auftrag AU-1234-5 | AU-12345",
            // Geldbetrag und Menge
            "Gesamt 12345,67 EUR | 12345",
            "Gesamt 12345.67 | 12345",
            "Gesamt 12345 € | 12345",
            "Gesamt 12345 EUR | 12345",
            "Gesamt EUR 12345 | 12345",
            "Menge 12.345 kg | 12345",
            // zu kurz oder Datum
            "Auftrag AU-1234 | AU-1234",
            "Auftrag 4711 | 4711",
            "vom 14.07.2026 | 14.07.2026",
            "vom 2026-07-14 | 2026-07-14",
            "Leistung 12/2026 | 12/2026",
            "Leistung 2026-12 | 2026-12",
            // Beschriftung meint keine Auftragsnummer
            "Kunden-Nr.: 12345 | 12345",
            "Kundennummer 12345 | 12345",
            "Ihre Kundennr. AU-12345 | AU-12345",
            "Kd.-Nr. 12345 | 12345",
            "Kd-Nr 12345 | 12345",
            "Debitor 12345 | 12345",
            "USt-IdNr.: DE 123456789 | 123456789",
            "USt-ID 123456789 | 123456789",
            "St.-Nr. 25712345 | 25712345",
            "Steuernummer: 257/123/45678 | 257/123/45678",
            "IBAN DE12 79000 12345 | 12345",
            "Konto 1234567 | 1234567",
            "BLZ 79050000 | 79050000",
            "Telefon 0931 12345 | 12345",
            "Tel.: 0931 12345 | 12345",
            "Fax 12345 | 12345",
            "HRB 12345 | 12345",
            "Artikel-Nr. 12345 | 12345",
            "Art.-Nr.: 12345 | 12345",
            "Rechnungs-Nr. 12345 | 12345",
            "Angebot 12345 | 12345",
    })
    void verwirftTeiltrefferUndAndereNummern(String text, String nummer) {
        assertThat(nennt(text, nummer)).isFalse();
    }

    @Test
    void suchtNieUeberZeilenumbrueche() {
        assertThat(nennt("Auftrag AU-2026-\n1234", "AU-2026-1234")).isFalse();
        assertThat(nennt("Auftrag AU\r\n12345", "AU-12345")).isFalse();
        assertThat(nennt("Auftrag\n12345", "12345")).isTrue();
        assertThat(nennt("99-\n12345", "12345")).isFalse();
    }

    @Test
    void unverdaechtigeFundstelleZaehltTrotzVerdaechtiger() {
        assertThat(nennt("Kunden-Nr. 12345\nZu Auftrag 12345", "12345")).isTrue();
        assertThat(nennt("Kunden-Nr. 10077 Auftrags-Nr. 12345", "12345")).isTrue();
        assertThat(nennt("Telefon 0931 5550 AU-12345", "AU-12345")).isTrue();
    }

    @ParameterizedTest(name = "{0} nennt {1}")
    @CsvSource(delimiter = '|', value = {
            "Auftrag 70001 | 70001",
            "Ihr Auftrag Nr. 70001 vom 01.07.2026 | 70001",
            "Auftragsnummer lautet 70001 | 70001",
            "Auftragsbestätigung 700012 Geländer | 700012",
            "AB 70001 | 70001",
            "AB-Nr.: 70001 | 70001",
            "LS 70001 | 70001",
            "Lieferschein vom 01.07.2026: 70001 | 70001",
            "Bestellung 70001 | 70001",
            "Kommission: 70001 | 70001",
            "Datum/Auftrag: 01.07.2026 / 70001 | 70001",
            "Kunden-Nr. 10077, Auftrag 70001 | 70001",
            // Aufzählung
            "Lieferscheine 70001, 70002 und 70003 | 70001",
            "Lieferscheine 70001, 70002 und 70003 | 70002",
            "Lieferscheine 70001, 70002 und 70003 | 70003",
            "Lieferscheine 70001,70002 | 70001",
            "Lieferscheine 70001,70002 | 70002",
            "Lieferscheine 70001 vom 01.07.2026, 70002 vom 03.07.2026 | 70002",
            "Lieferscheine LS-70001, 70002 | 70002",
            "Aufträge AU-70001; 70002 | 70002",
            "Lieferscheine 70001/70002 | 70001",
            "Lieferscheine 70001/70002 | 70002",
            "Lieferscheine 70001 / 70002 / 70003 | 70002",
            "Aufträge AU-70001,AU-70002 | AU-70001",
            // lange Nummern brauchen keine Beschriftung
            "Unser Zeichen 98700001 | 98700001",
            "Auftrag 2026-15 | 2026-15",
    })
    void kurzeReineZahlMitAuftragsBeschriftung(String text, String nummer) {
        assertThat(nennt(text, nummer)).isTrue();
    }

    @ParameterizedTest(name = "{0} nennt nicht {1}")
    @CsvSource(delimiter = '|', value = {
            "97070 Würzburg | 97070",
            "1 10023 Flachstahl 40x5 12 Stk | 10023",
            "Ihre Kundennummer lautet 10077 | 10077",
            "Ihre Kundennummer lautet 10077123 | 10077123",
            "Menge 12345 Stück | 12345",
            "Gewicht 12345 kg | 12345",
            "T 0931 12345 | 12345",
            "T 0931 12345678 | 12345678",
            "Durchwahl 12345 | 12345",
            "Titel 12345 | 12345",
            "Preis ab 12345 | 12345",
            "Auftraggeber 12345 | 12345",
            "Auftragswert 12345 | 12345",
            "Auftrag 12345 Stück | 12345",
            "Auftrag 70001 Max Mustermann 12345 | 12345",
            "Auftrag 70001 12345 Flachstahl | 12345",
            "Lieferschein 70001, 97070 Würzburg | 97070",
            "Kunden-Nr./Auftrag: 10077 / 70001 | 10077",
            "Auftrag 70001, Kunden-Nr. 10077 | 10077",
            "Auftrag 70001, Kunden-Nr. 10077, 10078 | 10078",
            // Jahreszahl und danach eine Menge
            "Zeitraum 2026 15 Tage | 2026-15",
            "Auftrag 2026 15 Tage | 2026-15",
            "Im Jahr 2026 1234 Teile | 2026-1234",
            // Beträge und Teile längerer Nummern
            "Auftrag 12345,6 | 12345",
            "Auftrag 12345,67 EUR | 12345",
            "Auftrag 12345,- | 12345",
            "Unser Zeichen 70001/70002 | 70001",
            "Auftrag 70001/01 | 70001",
            "Auftrag 99/70001 | 70001",
    })
    void kurzeReineZahlOhneAuftragsBeschriftung(String text, String nummer) {
        assertThat(nennt(text, nummer)).isFalse();
    }

    @Test
    void beschriftungInDerZeileDarueberNurWennEindeutig() {
        assertThat(nennt("Ihre Auftrags-Nr.:\n70001", "70001")).isTrue();
        assertThat(nennt("Lieferscheine:\r\n70001, 70002", "70002")).isTrue();
        assertThat(nennt("Auftrag Datum\n70001 01.07.2026", "70001")).isTrue();

        assertThat(nennt("Kunden-Nr.\n10077", "10077")).isFalse();
        assertThat(nennt("Kunden-Nr.\n10077123", "10077123")).isFalse();
        assertThat(nennt("Auftrag Kunden-Nr.\n70001 10077", "70001")).isFalse();
        assertThat(nennt("Auftrag Lieferschein\n70001 80001", "70001")).isFalse();
        assertThat(nennt("Auftrag 70001\n10023", "10023")).isFalse();
        assertThat(nennt("Vielen Dank für Ihren Auftrag\n10023 Flachstahl", "10023")).isFalse();
        assertThat(nennt("Auftrag\nLieferadresse\n97070", "97070")).isFalse();
    }

    @Test
    void nummerMitBuchstabenBrauchtKeineBeschriftung() {
        assertThat(nennt("Kunden-Nr. Auftrag\nAU-2026-1234", "AU-2026-1234")).isTrue();
        assertThat(nennt("5 t AU-12345", "AU-12345")).isTrue();
    }

    @Test
    void eigeneRechnungsnummerZaehltNie() {
        assertThat(nennt("Nr. RE-2026-0815", "RE-2026-0815")).isFalse();
        var text = new BelegnummerImText("Nummer RE 2026-0815 und 2026-0816", "RE-2026-0815");
        assertThat(text.nennt("2026-0815")).isFalse();
        assertThat(text.nennt("2026-0816")).isTrue();
    }

    @Test
    void leereUndUeberlangeEingabenErgebenKeinenTreffer() {
        assertThat(new BelegnummerImText(null, null).nennt("AU-12345")).isFalse();
        assertThat(nennt("AU-12345", null)).isFalse();
        assertThat(nennt("AU-12345", "  ")).isFalse();
        assertThat(nennt("1".repeat(200), "1".repeat(200))).isFalse();
    }

    @Test
    void boesartigerTextBleibtSchnell() {
        String text = "1-".repeat(300_000) + "\n" + " ".repeat(300_000) + "- 12345";
        Assertions.assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertThat(nennt(text, "1-1-1-1-1-2")).isFalse();
            nennt(text, "12345");
        });
    }

    @Test
    void normalisiertOhneTrennzeichenUndGrossschreibung() {
        assertThat(BelegnummerImText.normalisiert(" AU-2026/1234 ")).isEqualTo("au20261234");
        assertThat(BelegnummerImText.normalisiert(null)).isEmpty();
    }
}
