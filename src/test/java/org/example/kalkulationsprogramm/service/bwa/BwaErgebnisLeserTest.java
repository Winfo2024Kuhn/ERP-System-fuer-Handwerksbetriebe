package org.example.kalkulationsprogramm.service.bwa;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Ergebnis vor Steuern seit Jahresbeginn aus einer BWA-Auswertung (Vorjahresvergleich).
 * Erfundene Firma, Zahlen wie im Beispiel des Vertrags.
 */
class BwaErgebnisLeserTest {

    private static final String KOPF = "Muster Metallbau   BWA Vorjahresvergleich   November 2026\n"
            + "Bezeichnung   Nov 2026   Nov 2025   Veränderung   %   Jan-Nov 2026   Jan-Nov 2025   Veränderung   %\n";

    @Test
    void liestDenWertSeitJahresbeginnAusDemVorjahresvergleich() {
        String text = KOPF
                + "Betriebsergebnis   20.000,00   9.000,00   11.000,00   122,22   95.000,00   93.000,00   2.000,00   2,15\n"
                + "Ergebnis vor Steuern 19.991,30 8.480,63 11.510,67 135,73 91.463,19 92.533,90 -1.070,71 -1,16\n";
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(text)).isEqualByComparingTo("91463.19");
    }

    @Test
    void prozentspaltenDuerfenFehlen() {
        String text = KOPF + "Ergebnis vor Steuern   19.991,30   8.480,63   11.510,67   91.463,19   92.533,90   -1.070,71\n";
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(text)).isEqualByComparingTo("91463.19");
    }

    @Test
    void nurEineProzentspalteLeer() {
        String ersteLeer = KOPF + "Ergebnis vor Steuern 19.991,30 8.480,63 11.510,67 91.463,19 92.533,90 -1.070,71 -1,16\n";
        String zweiteLeer = KOPF + "Ergebnis vor Steuern 19.991,30 8.480,63 11.510,67 135,73 91.463,19 92.533,90 -1.070,71\n";
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(ersteLeer)).isEqualByComparingTo("91463.19");
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(zweiteLeer)).isEqualByComparingTo("91463.19");
    }

    @Test
    void verlustMitMinusHintenWirdNegativ() {
        String text = KOPF + "Ergebnis vor Steuern 1.000,00- 500,00 1.500,00- 300,00- 2.000,00- 1.000,00 3.000,00- 300,00-\n";
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(text)).isEqualByComparingTo("-2000.00");
    }

    @Test
    void rueckfallAufVorlaeufigesErgebnis() {
        String text = KOPF + "Vorläufiges Ergebnis 19.991,30 8.480,63 11.510,67 135,73 91.463,19 92.533,90 -1.070,71 -1,16\n";
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(text)).isEqualByComparingTo("91463.19");
    }

    @Test
    void ergebnisVorSteuernGehtVorVorlaeufigemErgebnis() {
        String text = KOPF
                + "Vorläufiges Ergebnis 1,00 1,00 0,00 0,00 5,00 4,00 1,00 25,00\n"
                + "Ergebnis vor Steuern 19.991,30 8.480,63 11.510,67 135,73 91.463,19 92.533,90 -1.070,71 -1,16\n";
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(text)).isEqualByComparingTo("91463.19");
    }

    @Test
    void unstimmigeZahlenWerdenNichtGeraten() {
        // Veränderung passt nicht zu Monat − Vorjahresmonat: anderes Layout, also nichts lesen.
        String text = KOPF + "Ergebnis vor Steuern 19.991,30 12,50 8,40 3,10 91.463,19 13,00 9,00\n";
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(text)).isNull();
    }

    @Test
    void kurzberichtMitZweiZahlenWirdNichtGeraten() {
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert("Ergebnis vor Steuern 19.991,30 91.463,19")).isNull();
    }

    @Test
    void ohneZeileOderTextNull() {
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(KOPF)).isNull();
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert("")).isNull();
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(null)).isNull();
    }

    @Test
    void ueberlangeZeileBleibtSchnell() {
        String text = "Ergebnis vor Steuern " + "1,0".repeat(50_000);
        assertThat(BwaErgebnisLeser.ergebnisVorSteuernKumuliert(text)).isNull();
    }
}
