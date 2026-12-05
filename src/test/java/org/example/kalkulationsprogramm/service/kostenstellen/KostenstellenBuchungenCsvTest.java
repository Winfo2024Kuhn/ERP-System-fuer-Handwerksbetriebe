package org.example.kalkulationsprogramm.service.kostenstellen;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungDto;
import org.junit.jupiter.api.Test;

/** CSV für Excel: Aufbau, deutsches Zahlenformat, Schutz vor Formeln in Zellen, Dateiname. */
class KostenstellenBuchungenCsvTest {

    private static KostenstellenBuchungDto buchung(String quelle, LocalDate datum, String lieferant, String nummer,
            String beschreibung, String betrag, String imZeitraum, Double prozent, Integer jahre) {
        return new KostenstellenBuchungDto(quelle + "-1", quelle, datum, 5L, lieferant, nummer, beschreibung,
                new BigDecimal(betrag), new BigDecimal(imZeitraum), prozent, jahre, jahre == null ? null : 2025,
                null, null, null, null, null, null);
    }

    private static String text(List<KostenstellenBuchungDto> zeilen) {
        byte[] bytes = KostenstellenBuchungenCsv.erstelle(zeilen);
        // BOM, damit Excel UTF-8 erkennt
        assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
    }

    @Test
    void kopfzeileUndZeilenMitSemikolonCrlfUndDeutschenZahlen() {
        String csv = text(List.of(
                buchung("LIEFERANT_DOKUMENT", LocalDate.of(2026, 3, 14), "Muster GmbH", "RE-4711", "Reifen",
                        "3000.00", "1000.00", 50.0, 3),
                buchung("BELEG_DIREKT", null, null, null, null, "1234.5", "1234.5", null, null)));

        assertThat(csv.split("\r\n", -1)).containsExactly(
                "\"Datum\";\"Lieferant\";\"Nummer\";\"Beschreibung\";\"Art\";\"Betrag netto\";\"Betrag im Zeitraum\";"
                        + "\"Anteil %\";\"Verteilt über Jahre\"",
                "\"14.03.2026\";\"Muster GmbH\";\"RE-4711\";\"Reifen\";\"Lieferantenrechnung\";\"3000,00\";"
                        + "\"1000,00\";\"50\";\"3\"",
                "\"\";\"\";\"\";\"\";\"Beleg & Kasse\";\"1234,50\";\"1234,50\";\"\";\"\"",
                "");
    }

    @Test
    void belegSplitHeisstAuchBelegUndKasse() {
        assertThat(text(List.of(buchung("BELEG_SPLIT", null, null, null, null, "1", "1", 40.0, null))))
                .contains("\"Beleg & Kasse\"").contains("\"40\"");
    }

    @Test
    void formelnInTextzellenWerdenEntschaerft() {
        String csv = text(List.of(
                buchung("BELEG_DIREKT", null, "=HYPERLINK(\"http://x\")", "+49", "-2+3", "1", "1", null, null),
                buchung("BELEG_DIREKT", null, "@SUM(A1)", "\tTab", "\rCR", "1", "1", null, null)));

        assertThat(csv).contains("\"'=HYPERLINK(\"\"http://x\"\")\"")
                .contains("\"'+49\"").contains("\"'-2+3\"")
                .contains("\"'@SUM(A1)\"").contains("\"'\tTab\"").contains("\"'\rCR\"");
    }

    @Test
    void formelnHinterFuehrendemLeerraumWerdenAuchEntschaerft() {
        String csv = text(List.of(
                buchung("BELEG_DIREKT", null, "  =1+1", " \t+49", "\n-2", "1", "1", null, null),
                buchung("BELEG_DIREKT", null, " @SUM(A1)", "  ", " Muster = GmbH", "1", "1", null, null)));

        assertThat(csv).contains("\"'  =1+1\"").contains("\"' \t+49\"").contains("\"'\n-2\"")
                .contains("\"' @SUM(A1)\"").contains(";\"  \";").contains("\" Muster = GmbH\"");
    }

    @Test
    void anfuehrungszeichenSemikolonUndZeilenumbruchBleibenInEinerZelle() {
        String csv = text(List.of(buchung("BELEG_DIREKT", null, "Muster \"A\"; GmbH", null, "Zeile1\nZeile2",
                "1", "1", null, null)));

        assertThat(csv).contains("\"Muster \"\"A\"\"; GmbH\"").contains("\"Zeile1\nZeile2\"");
    }

    @Test
    void negativeBetraegeBleibenZahlen() {
        // Gutschrift: die Zahl stammt vom Programm, nicht vom Nutzer – kein Hochkomma davor.
        assertThat(text(List.of(buchung("BELEG_DIREKT", null, null, null, null, "-12.5", "-12.5", null, null))))
                .contains("\"-12,50\";\"-12,50\"");
    }

    @Test
    void dateinameNurMitSicherenZeichen() {
        assertThat(KostenstellenBuchungenCsv.dateiname("Fuhrpark", 2026)).isEqualTo("Kostenstelle-Fuhrpark-2026.csv");
        assertThat(KostenstellenBuchungenCsv.dateiname("Büro & Verwaltung / Öl", null))
                .isEqualTo("Kostenstelle-Buero_Verwaltung_Oel-alle.csv");
        assertThat(KostenstellenBuchungenCsv.dateiname("../../etc/passwd\r\nX: y", 2026))
                .isEqualTo("Kostenstelle-etc_passwd_X_y-2026.csv");
        assertThat(KostenstellenBuchungenCsv.dateiname("ß".repeat(200), 2026))
                .hasSizeLessThanOrEqualTo(80).matches("[A-Za-z0-9_.-]+");
        assertThat(KostenstellenBuchungenCsv.dateiname("???", 2026)).isEqualTo("Kostenstelle-2026.csv");
        assertThat(KostenstellenBuchungenCsv.dateiname(null, null)).isEqualTo("Kostenstelle-alle.csv");
    }
}
