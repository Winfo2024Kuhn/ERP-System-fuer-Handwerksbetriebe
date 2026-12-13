package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Gefälschter Absendername: Marke oder Behörde im Namen, aber nicht in der Absender-Domain, oder eine
 * andere Adresse im Namen als die echte. Nur Dummy-Daten.
 */
class AbsenderNamePruefungTest {

    @ParameterizedTest(name = "\"{0}\" <{1}> → {2}")
    @CsvSource(delimiter = '|', value = {
            // Marke im Namen, fremde Domain
            "Sparkasse|info@xyz-shop.example|true",
            "Ihre Sparkasse Musterstadt|service@mailer.example|true",
            "PayPal Service|service@paypa1-sicherheit.example|true",
            "DHL Paket|zustellung@paket-info.example|true",
            "Amazon.de|konto@amaz0n-hilfe.example|true",
            "Telekom Rechnung|rechnung@mail-online.example|true",
            "Microsoft 365|admin@cloud-login.example|true",
            "Apple ID|support@id-pruefung.example|true",
            "Finanzamt|erstattung@steuer-portal.example|true",
            // Marke nur als Wortteil einer fremden Domain (H1): kein Treffer mehr per „enthält“
            "Sparkasse|info@sparkasse-sicherheit.example|true",
            "PayPal|service@paypal-login.example|true",
            "PayPal|service@paypal-login.de|true",
            "Amazon|konto@mein-amazon.example|true",
            "DHL|paket@login.dhl.example-zustellung.example|true",
            "Volksbank|info@bank-sicherheit.example|true",
            "Postbank|info@kunden-service.example|true",
            // Marke in der eigenen Domain oder bekannter Zweit-Domain
            "Sparkasse Musterstadt|info@sparkasse-musterstadt.de|false",
            "Kreissparkasse|service@ksk-musterstadt.de|false",
            "PayPal|service@paypal.de|false",
            "DHL Paket|noreply@dhl.de|false",
            "Deutsche Post DHL|info@deutschepost.de|false",
            "Amazon|bestellung@amazon.de|false",
            "Telekom|rechnung@t-online.de|false",
            "Microsoft|account-security-noreply@accountprotection.microsoft.com|false",
            "Apple|no_reply@email.apple.com|false",
            "Finanzamt Musterstadt|poststelle@fa-musterstadt.bayern.de|false",
            "Volksbank Musterland|info@vrbank-musterland.de|false",
            "Sparkasse|info@sparkasse.de|false",
            "Sparkasse|info@spk.de|false",
            "Amazon UK|order@amazon.co.uk|false",
            "DHL|noreply@mail.dhl.de|false",
            "Finanzamt|noreply@elster.de|false",
            // Normale Namen, Namen mit Markenteil als anderes Wort
            "Max Mustermann|max.mustermann@example.com|false",
            "Applebaum Max|max@example.com|false",
            "Max Mustermann (DHL-Fahrer privat)|max@example.com|true",
            // ELSTER ist auch ein Nachname: nicht mehr in der Markenliste (H2)
            "Max Elster|max.elster@example.com|false",
            "ELSTER Portal|noreply@elster-portal-login.example|false",
            // Adresse im Namen
            "info@sparkasse.de|kontakt@fremd.example|true",
            "max.mustermann@example.com|max.mustermann@example.com|false",
            "Max <max@mail.example.com>|max@example.com|false",
            "service@paypal.de via Kundenservice|hilfe@ganz-anders.example|true"
    })
    void erkenntGefaelschteNamen(String name, String adresse, boolean verdacht) {
        assertThat(AbsenderNamePruefung.passtNicht(name, adresse)).isEqualTo(verdacht);
    }

    @Test
    void ohneNameOderAdresseKeinVerdacht() {
        assertThat(AbsenderNamePruefung.passtNicht(null, "max@example.com")).isFalse();
        assertThat(AbsenderNamePruefung.passtNicht("  ", "max@example.com")).isFalse();
        assertThat(AbsenderNamePruefung.passtNicht("Sparkasse", null)).isFalse();
        assertThat(AbsenderNamePruefung.passtNicht("Sparkasse", "ohne-at-zeichen")).isFalse();
    }

    @Test
    void grossUndKleinschreibungUndUmlauteSpielenKeineRolle() {
        assertThat(AbsenderNamePruefung.passtNicht("SPARKASSE", "a@b.example")).isTrue();
        assertThat(AbsenderNamePruefung.passtNicht("Sparkasse", "info@SPARKASSE-Musterstadt.DE")).isFalse();
    }

    @Test
    void riesigerNameBleibtSchnell() {
        String riesig = "@".repeat(200_000) + "a.b@".repeat(50_000);
        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> AbsenderNamePruefung.passtNicht(riesig, "max@example.com"));
    }
}
