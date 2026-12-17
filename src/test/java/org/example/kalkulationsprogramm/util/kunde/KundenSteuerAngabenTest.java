package org.example.kalkulationsprogramm.util.kunde;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class KundenSteuerAngabenTest {

    @Nested
    class Kundenart {

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = { "  " })
        void leerIstKeineAngabe(String eingabe) {
            assertThat(KundenSteuerAngaben.kundenart(eingabe)).isNull();
        }

        @Test
        void bekannteWerteAuchKleinUndMitLeerraum() {
            assertThat(KundenSteuerAngaben.kundenart("PRIVAT")).isEqualTo(KundenArt.PRIVAT);
            assertThat(KundenSteuerAngaben.kundenart(" firma ")).isEqualTo(KundenArt.FIRMA);
            assertThat(KundenSteuerAngaben.kundenart("Oeffentlich")).isEqualTo(KundenArt.OEFFENTLICH);
        }

        @ParameterizedTest
        @ValueSource(strings = { "BEHOERDE", "'; DROP TABLE kunde; --", "<script>alert(1)</script>" })
        void unbekannterWertIstEinEingabefehler(String eingabe) {
            assertThatThrownBy(() -> KundenSteuerAngaben.kundenart(eingabe))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte wähle, ob es ein Privatkunde, eine Firma oder ein öffentlicher Auftraggeber ist.");
        }
    }

    @Nested
    class UstIdNr {

        @Test
        void leerraumWegUndGrossGeschrieben() {
            assertThat(KundenSteuerAngaben.ustIdNr(" de 123 456\t789 ")).isEqualTo("DE123456789");
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = { "   " })
        void leerWirdNull(String eingabe) {
            assertThat(KundenSteuerAngaben.ustIdNr(eingabe)).isNull();
        }

        @ParameterizedTest
        @ValueSource(strings = { "ATU12345678", "FR12345678901", "NL123456789B01", "ESX1234567X" })
        void ausgaendischeNummernNurMitLaendercodeUndLaenge(String eingabe) {
            assertThat(KundenSteuerAngaben.ustIdNr(eingabe)).isEqualTo(eingabe);
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "123456789",            // ohne Ländercode
                "DE12345678",           // DE: genau 9 Ziffern
                "DE1234567890",
                "DE12345678X",
                "D1234567",             // nur ein Buchstabe
                "AT1",                  // zu kurz
                "AT1234567890123",      // zu lang (mehr als 12 Zeichen nach dem Länderkürzel)
                "DE-123456789",
                "'; DROP TABLE kunde; --" })
        void falschesFormatIstEinEingabefehler(String eingabe) {
            assertThatThrownBy(() -> KundenSteuerAngaben.ustIdNr(eingabe))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Die USt-IdNr. stimmt nicht. Sie beginnt mit dem Länderkürzel, z. B. DE123456789.");
        }

        @Test
        void pruefungOhneAusnahme() {
            assertThat(KundenSteuerAngaben.istGueltigeUstIdNr("DE123456789")).isTrue();
            assertThat(KundenSteuerAngaben.istGueltigeUstIdNr("DE12345678")).isFalse();
            assertThat(KundenSteuerAngaben.istGueltigeUstIdNr(null)).isFalse();
            assertThat(KundenSteuerAngaben.normalisiereUstIdNr(" de 1 ")).isEqualTo("DE1");
            assertThat(KundenSteuerAngaben.normalisiereUstIdNr(" ")).isNull();
            assertThat(KundenSteuerAngaben.normalisiereUstIdNr(null)).isNull();
        }
    }

    /**
     * Prüfziffer nach ISO/IEC 7064 Mod 97-10: Bindestriche weg, Buchstaben wie bei der IBAN
     * (A = 10 … Z = 35). Die ganze Zahl samt Prüfziffer geteilt durch 97 lässt den Rest 1.
     * Die Prüfziffer selbst ist 98 − (Zahl ohne Prüfziffer mit angehängtem „00“ mod 97).
     *
     * <ul>
     * <li>{@code 04011000-1234512345-06}: 04011000 1234512345 00 mod 97 = 92 → 98 − 92 = 06
     * (Beispiel aus der Oberfläche).</li>
     * <li>{@code 991-33333TEST-33}: T = 29, E = 14, S = 28 → 99133333 29 14 28 29 00 mod 97 = 65 →
     * 98 − 65 = 33 (Test-Leitweg-ID der KoSIT).</li>
     * <li>{@code 05315000-AB12-84}: A = 10, B = 11 → 05315000 10 11 12 00 mod 97 = 14 → 98 − 14 = 84.</li>
     * <li>{@code 08111000-33}: nur Grobadressierung → 08111000 00 mod 97 = 65 → 98 − 65 = 33.</li>
     * </ul>
     */
    @Nested
    class LeitwegId {

        @ParameterizedTest
        @ValueSource(strings = { "04011000-1234512345-06", "991-33333TEST-33", "05315000-AB12-84", "08111000-33" })
        void gueltigeIdsNachDemPruefverfahren(String eingabe) {
            assertThat(KundenSteuerAngaben.leitwegId(eingabe)).isEqualTo(eingabe);
            assertThat(KundenSteuerAngaben.istGueltigeLeitwegId(eingabe)).isTrue();
        }

        @Test
        void kleinbuchstabenWerdenGrossUndRaenderWeg() {
            assertThat(KundenSteuerAngaben.leitwegId("  991-33333test-33 ")).isEqualTo("991-33333TEST-33");
            assertThat(KundenSteuerAngaben.leitwegId(" 05315000-ab12-84")).isEqualTo("05315000-AB12-84");
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = { "  " })
        void leerWirdNull(String eingabe) {
            assertThat(KundenSteuerAngaben.leitwegId(eingabe)).isNull();
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "04011000-1234512345-07",   // falsche Prüfziffer
                "991-33333TEST-34",         // falsche Prüfziffer mit Buchstaben
                "08111000-34",
                "04011000-1234512345",      // Prüfziffer fehlt
                "04011000-1234512345-6",    // Prüfziffer einstellig
                "1-12",                     // Grobadressierung zu kurz
                "1234567890123-12",         // Grobadressierung zu lang
                "ABC-12",                   // Grobadressierung mit Buchstaben
                "04011000--06",             // leere Feinadressierung
                "04011000-12 34-06",        // Leerzeichen innen
                "04011000-1234512345-06-",
                "04011000-ÄÖÜ-06",
                "'; DROP TABLE kunde; --",
                "<script>alert(1)</script>" })
        void falschIstEinEingabefehler(String eingabe) {
            assertThatThrownBy(() -> KundenSteuerAngaben.leitwegId(eingabe))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Die Leitweg-ID stimmt nicht. Sie steht im Auftrag der Behörde, z. B. 04011000-1234512345-06.");
        }

        @Test
        void feinadressierungHoechstens30Zeichen() {
            // 30 Zeichen Feinadressierung + passende Prüfziffer = gültig; 31 Zeichen = falsch
            String dreissig = "123456789012-ABCDEFGHIJKLMNOPQRSTUVWXYZ1234-65";
            assertThat(KundenSteuerAngaben.istGueltigeLeitwegId(dreissig)).isTrue();
            assertThat(KundenSteuerAngaben.istGueltigeLeitwegId("123456789012-ABCDEFGHIJKLMNOPQRSTUVWXYZ12345-65"))
                    .isFalse();
        }

        @Test
        void sehrLangeEingabeWirdOhneRegexAbgelehnt() {
            assertThat(KundenSteuerAngaben.istGueltigeLeitwegId("1".repeat(10_000) + "-06")).isFalse();
            assertThat(KundenSteuerAngaben.istGueltigeLeitwegId(null)).isFalse();
        }
    }

    @Nested
    class UebernehmenJeArt {

        @Test
        void neuerKundeOhneArtWirdPrivatOhneSteuerangaben() {
            Kunde kunde = new Kunde();

            KundenSteuerAngaben.uebernimm(kunde, null, "DE123456789", "08111000-33");

            assertThat(kunde.getKundenart()).isEqualTo(KundenArt.PRIVAT);
            assertThat(kunde.getUstIdNr()).isNull();
            assertThat(kunde.getLeitwegId()).isNull();
        }

        @Test
        void firmaBehaeltUstIdNrOhneLeitwegId() {
            Kunde kunde = new Kunde();

            KundenSteuerAngaben.uebernimm(kunde, "FIRMA", " de123456789 ", "08111000-33");

            assertThat(kunde.getKundenart()).isEqualTo(KundenArt.FIRMA);
            assertThat(kunde.getUstIdNr()).isEqualTo("DE123456789");
            assertThat(kunde.getLeitwegId()).isNull();
        }

        @Test
        void oeffentlicherAuftraggeberBehaeltBeides() {
            Kunde kunde = new Kunde();

            KundenSteuerAngaben.uebernimm(kunde, "OEFFENTLICH", "DE123456789", "991-33333test-33");

            assertThat(kunde.getKundenart()).isEqualTo(KundenArt.OEFFENTLICH);
            assertThat(kunde.getUstIdNr()).isEqualTo("DE123456789");
            assertThat(kunde.getLeitwegId()).isEqualTo("991-33333TEST-33");
        }

        @Test
        void ohneArtBleibtDieBisherigeArt() {
            Kunde kunde = new Kunde();
            kunde.setKundenart(KundenArt.OEFFENTLICH);

            KundenSteuerAngaben.uebernimm(kunde, " ", null, "08111000-33");

            assertThat(kunde.getKundenart()).isEqualTo(KundenArt.OEFFENTLICH);
            assertThat(kunde.getLeitwegId()).isEqualTo("08111000-33");
            assertThat(kunde.getUstIdNr()).isNull();
        }

        @Test
        void wechselZuPrivatLeertBeideFelder() {
            Kunde kunde = new Kunde();
            kunde.setKundenart(KundenArt.OEFFENTLICH);
            kunde.setUstIdNr("DE123456789");
            kunde.setLeitwegId("08111000-33");

            KundenSteuerAngaben.uebernimm(kunde, "PRIVAT", "DE123456789", "08111000-33");

            assertThat(kunde.getUstIdNr()).isNull();
            assertThat(kunde.getLeitwegId()).isNull();
        }

        @Test
        void verworfeneFelderWerdenNichtGeprueft() {
            Kunde kunde = new Kunde();

            KundenSteuerAngaben.uebernimm(kunde, "FIRMA", "DE123456789", "kein Format");

            assertThat(kunde.getLeitwegId()).isNull();
        }

        @Test
        void falscheAngabeBeiPassenderArtIstEinEingabefehler() {
            Kunde kunde = new Kunde();

            assertThatThrownBy(() -> KundenSteuerAngaben.uebernimm(kunde, "FIRMA", "DE1", null))
                    .isInstanceOf(UngueltigeEingabeException.class);
            assertThatThrownBy(() -> KundenSteuerAngaben.uebernimm(kunde, "OEFFENTLICH", null, "08111000-34"))
                    .isInstanceOf(UngueltigeEingabeException.class);
            assertThatThrownBy(() -> KundenSteuerAngaben.uebernimm(kunde, "STADT", null, null))
                    .isInstanceOf(UngueltigeEingabeException.class);
        }
    }
}
