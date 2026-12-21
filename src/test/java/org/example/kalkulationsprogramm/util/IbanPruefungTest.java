package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** IBAN-Prüfung: Normalisieren, Länge je Land, Prüfziffer Mod 97 (nur Dummy-IBANs). */
class IbanPruefungTest {

    @Test
    void normalisiertLeerzeichenUndKleinbuchstaben() {
        assertThat(IbanPruefung.normalisiere(" de02 1203 0000 0000 2020 51 ")).isEqualTo("DE02120300000000202051");
        assertThat(IbanPruefung.normalisiere("DE02\t1203\u00A00000")).isEqualTo("DE0212030000");
        assertThat(IbanPruefung.normalisiere(null)).isNull();
        assertThat(IbanPruefung.normalisiere("   ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = { "DE02120300000000202051", "DE89370400440532013000", "de89 3704 0044 0532 0130 00",
            "AT611904300234573201", "CH9300762011623852957", "GB29NWBK60161331926819", "NL91ABNA0417164300",
            "FR1420041010050500013M02606", "NO9386011117947" })
    void gueltigeIbans(String iban) {
        assertThat(IbanPruefung.istGueltig(iban)).isTrue();
        assertThat(IbanPruefung.gueltigOderNull(iban)).isEqualTo(IbanPruefung.normalisiere(iban));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "DE02120300000000202052", // Prüfziffer falsch
            "DE0212030000000020205", // DE zu kurz
            "DE021203000000002020511", // DE zu lang
            "AT61190430023457320", // AT zu kurz
            "XX02120300000000202051", // unbekanntes Land
            "1E02120300000000202051", "DEAB120300000000202051", "DE02-1203-0000-0000-2020-51",
            "'; DROP TABLE x; --", "<script>alert(1)</script>",
            "DE0212030000000020205100000000000000000000000000000" })
    void ungueltigeIbans(String iban) {
        assertThat(IbanPruefung.istGueltig(iban)).isFalse();
        assertThat(IbanPruefung.gueltigOderNull(iban)).isNull();
    }

    @Test
    void ueberlangeEingabeWirdOhneAufwandAbgelehnt() {
        assertThat(IbanPruefung.istGueltig("DE" + "1".repeat(20_000))).isFalse();
    }

    @Test
    void mod97RechnetBuchstabenAlsZahlen() {
        // "DE00" ans Ende: Prüfziffer = 98 - Rest
        // DE89…: Konto + "DE00" → Rest 9, Prüfziffer 98 − 9 = 89
        assertThat(Mod97.rest("370400440532013000131400")).isEqualTo(9);
        assertThat(Mod97.rest("370400440532013000DE00")).isEqualTo(9);
        assertThat(Mod97.rest("A")).isEqualTo(10);
        assertThat(Mod97.rest("Z")).isEqualTo(35);
        assertThat(Mod97.rest("97")).isZero();
        assertThat(Mod97.rest("")).isZero();
    }
}
