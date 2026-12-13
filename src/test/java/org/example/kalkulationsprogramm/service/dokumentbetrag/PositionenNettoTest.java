package org.example.kalkulationsprogramm.service.dokumentbetrag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Netto aus positionenJson (aus {@code AusgangsGeschaeftsDokumentServiceTest} hierher gezogen). */
class PositionenNettoTest {

    /**
     * Regressions-Bug (2026-08-28): Der Fallback aus positionenJson hat weder den
     * Positions-Rabatt (block.discount) noch den Dokument-Pauschalrabatt
     * (globalRabatt) beruecksichtigt und lieferte damit einen hoeheren Betrag als
     * Editor und PDF anzeigen.
     *
     * DSGVO: ausschliesslich Dummy-Daten.
     */
    @Nested
    class NettoAusPositionenJson {

        @Test
        void zieht_dokument_pauschalrabatt_ab() {
            String json = """
                    {"blocks":[
                      {"id":"s1","type":"SERVICE","title":"Geländer","quantity":1,"price":3412.20}
                    ],"globalRabatt":3}
                    """;
            // 3412,20 − 3% = 3309,834 → 3309,83
            assertThat(PositionenNetto.ausJson(json))
                    .isEqualByComparingTo("3309.83");
        }

        @Test
        void beruecksichtigt_positions_rabatt() {
            String json = """
                    {"blocks":[
                      {"id":"s1","type":"SERVICE","title":"Montage","quantity":3,"price":20,"discount":10}
                    ],"globalRabatt":0}
                    """;
            // 3*20 = 60 − 10% = 54,00
            assertThat(PositionenNetto.ausJson(json))
                    .isEqualByComparingTo("54.00");
        }

        @Test
        void kombiniert_positions_und_pauschalrabatt_auch_in_abschnitten() {
            String json = """
                    {"blocks":[
                      {"id":"sec1","type":"SECTION_HEADER","sectionLabel":"Abschnitt 1","children":[
                         {"id":"s1","type":"SERVICE","title":"Montage","quantity":1,"price":1000,"discount":10}
                      ]}
                    ],"globalRabatt":5}
                    """;
            // 1000 − 10% = 900 ; 900 − 5% = 855,00
            assertThat(PositionenNetto.ausJson(json))
                    .isEqualByComparingTo("855.00");
        }

        @Test
        void ohne_rabatt_bleibt_summe_unveraendert() {
            String json = """
                    {"blocks":[
                      {"id":"s1","type":"SERVICE","title":"Tür","quantity":2,"price":100}
                    ]}
                    """;
            assertThat(PositionenNetto.ausJson(json))
                    .isEqualByComparingTo("200.00");
        }

        @Test
        void legacy_array_format_ohne_wrapper_funktioniert_weiter() {
            String json = """
                    [{"id":"s1","type":"SERVICE","title":"Tür","quantity":2,"price":100,"discount":25}]
                    """;
            // 200 − 25% = 150,00 ; kein Wrapper → kein globalRabatt
            assertThat(PositionenNetto.ausJson(json))
                    .isEqualByComparingTo("150.00");
        }

        @Test
        void unplausible_rabattwerte_kappen_bei_100_prozent() {
            String json = """
                    {"blocks":[
                      {"id":"s1","type":"SERVICE","title":"Tür","quantity":1,"price":500}
                    ],"globalRabatt":150}
                    """;
            assertThat(PositionenNetto.ausJson(json))
                    .isEqualByComparingTo("0.00");
        }

        @Test
        void zaehlt_optionale_und_alternativ_positionen_nicht_mit() {
            // Gegenstueck zu helpers.test.ts "ignoriert optionale und Alternativ-Positionen".
            // Ohne diesen Filter schreibt der Korrekturlauf Angebote mit Wahlpositionen
            // auf einen zu hohen Betrag um — schreibend, auf festgeschriebenen Belegen.
            String json = """
                    {"blocks":[
                      {"id":"s1","type":"SERVICE","title":"Geländer","quantity":1,"price":1000},
                      {"id":"a1","type":"SERVICE","title":"Extra-Schloss","quantity":1,"price":500,"optional":true},
                      {"id":"sec","type":"SECTION_HEADER","children":[
                         {"id":"a2","type":"SERVICE","title":"Premium-Beschlag","quantity":1,"price":700,"optional":true}
                      ]}
                    ],"globalRabatt":10}
                    """;
            // Nur die feste Position zaehlt: 1000 − 10% = 900,00
            assertThat(PositionenNetto.ausJson(json))
                    .isEqualByComparingTo("900.00");
        }

        @Test
        void rundet_den_pauschalrabatt_wie_das_frontend() {
            // Halb-Cent-Faelle, an denen eine Float-Rechnung im Frontend abweichen wuerde.
            String json = """
                    {"blocks":[{"id":"s1","type":"SERVICE","quantity":1,"price":4.10}],"globalRabatt":15}
                    """;
            assertThat(PositionenNetto.ausJson(json)).isEqualByComparingTo("3.48");

            String json2 = """
                    {"blocks":[{"id":"s1","type":"SERVICE","quantity":1,"price":2.30}],"globalRabatt":25}
                    """;
            assertThat(PositionenNetto.ausJson(json2)).isEqualByComparingTo("1.72");
        }

        @Test
        void rundet_jede_zeile_wie_das_frontend() {
            // 10,10 mit 5% Positionsrabatt = 9,595 -> 9,60. Das Frontend rundet in
            // serviceLineTotal identisch; ohne Zeilenrundung liefen beide auseinander
            // (Double 9.594999... -> 9,59) und der Korrekturlauf haette korrekte,
            // festgeschriebene Belege umgeschrieben.
            String json = """
                    {"blocks":[{"id":"s1","type":"SERVICE","quantity":1,"price":10.10,"discount":5}]}
                    """;
            assertThat(PositionenNetto.ausJson(json)).isEqualByComparingTo("9.60");
        }

        @Test
        void trifft_rabattsaetze_mit_drei_nachkommastellen() {
            // 1,005 % -> Faktor 0,9899 (divide(100, 4, HALF_UP)). Im Frontend darf das
            // nicht ueber `rabatt * 100` im Double laufen: 1.005 * 100 ergibt dort
            // 100.49999999999999 und rundet ab -> Faktor 0,9900 -> 1,00 EUR Differenz.
            String json = """
                    {"blocks":[{"id":"s1","type":"SERVICE","quantity":1,"price":10000.00,"discount":1.005}]}
                    """;
            assertThat(PositionenNetto.ausJson(json)).isEqualByComparingTo("9899.00");

            String json2 = """
                    {"blocks":[{"id":"s1","type":"SERVICE","quantity":1,"price":899.90,"discount":0.145}]}
                    """;
            assertThat(PositionenNetto.ausJson(json2)).isEqualByComparingTo("898.55");
        }

        @Test
        void ungueltiges_json_liefert_null() {
            assertThat(PositionenNetto.ausJson("kein json")).isNull();
        }
    }
}
