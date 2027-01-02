package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.AnalyzeResponse;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import tools.jackson.core.exc.StreamReadException;
import tools.jackson.databind.json.JsonMapper;

/** Was aus der Antwort der KI wird: Typ, Zahlungsart, „Sonstiges“ und abgeschnittene Antworten. */
class KiAntwortLeserTest extends AnalyseMockBasis {

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(nullValues = "null", value = {
            "ANGEBOT, ANGEBOT",
            "ANGEBOT (Kopie), ANGEBOT",
            "auftragsbestaetigung (kopie), AUFTRAGSBESTAETIGUNG",
            "LIEFERSCHEIN (Kopie), LIEFERSCHEIN",
            "WERKSTOFFZEUGNIS, WERKSTOFFZEUGNIS",
            "Werkstoffzeugnis (Kopie), WERKSTOFFZEUGNIS",
            "RECHNUNG, RECHNUNG",
            "RECHNUNG (Kopie), null",
            "GUTSCHRIFT (Kopie), null",
            "SONSTIG (Kopie), null",
            "QUITTUNG, null",
            "null, null"
    })
    void typAusKiAntwortBeiKopien(String roh, LieferantDokumentTyp erwartet) {
        assertThat(KiAntwortLeser.typAusKiAntwort(roh)).isEqualTo(erwartet);
    }

    @Nested
    class ZahlungsartParsing {

        @Test
        void parseJsonToAnalyzeResponse_normalisiert_sepa_lastschrift() throws Exception {
            String json = """
                    {
                      "dokumentTyp": "RECHNUNG",
                      "dokumentNummer": "RE-2025-001",
                      "dokumentDatum": "2025-03-15",
                      "betragBrutto": 119.00,
                      "bereitsGezahlt": true,
                      "zahlungsart": "Lastschrift"
                    }
                    """;

            tools.jackson.databind.ObjectMapper realMapper = JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(json)).thenReturn(realMapper.readTree(json));

            var result = invokeParseJsonToAnalyzeResponse(json);

            assertThat(result).isNotNull();
            assertThat(result.getBereitsGezahlt()).isTrue();
            assertThat(result.getZahlungsart()).isEqualTo("SEPA_LASTSCHRIFT");
        }

        @Test
        void mapJsonToData_setzt_sepa_lastschrift_und_bezahlt_flag() throws Exception {
            String json = """
                    {
                      "istGeschaeftsdokument": true,
                      "dokumentTyp": "RECHNUNG",
                      "dokumentNummer": "RE-2025-002",
                      "dokumentDatum": "2025-03-16",
                      "betragBrutto": 200.00,
                      "bereitsGezahlt": true,
                      "zahlungsart": "SEPA Direct Debit"
                    }
                    """;

            tools.jackson.databind.ObjectMapper realMapper = JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(json)).thenReturn(realMapper.readTree(json));

            LieferantGeschaeftsdokument result = invokeMapJsonToData(json);

            assertThat(result).isNotNull();
            assertThat(result.getBereitsGezahlt()).isTrue();
            assertThat(result.getBezahlt()).isTrue();
            assertThat(result.getZahlungsart()).isEqualTo("SEPA_LASTSCHRIFT");
        }

        @Test
        void mapJsonToData_merkt_die_gelesene_iban_fuer_den_abgleich() throws Exception {
            String json = """
                    {
                      "istGeschaeftsdokument": true,
                      "dokumentTyp": "RECHNUNG",
                      "dokumentNummer": "RE-2025-003",
                      "betragBrutto": 100.00,
                      "iban": "DE89 3704 0044 0532 0130 00",
                      "bic": "COBADEFFXXX",
                      "kontoinhaber": "Max Mustermann"
                    }
                    """;
            tools.jackson.databind.ObjectMapper realMapper = JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(json)).thenReturn(realMapper.readTree(json));

            LieferantGeschaeftsdokument result = invokeMapJsonToData(json);

            assertThat(result.getGelesenesBankkonto()).isEqualTo(new org.example.kalkulationsprogramm.domain.GelesenesBankkonto(
                    "DE89 3704 0044 0532 0130 00", "COBADEFFXXX", "Max Mustermann",
                    org.example.kalkulationsprogramm.domain.BankverbindungQuelle.KI));
        }

        @Test
        void mapJsonToData_ohne_iban_kein_konto() throws Exception {
            String json = """
                    {"istGeschaeftsdokument": true, "dokumentTyp": "RECHNUNG", "dokumentNummer": "RE-4", "iban": null}
                    """;
            tools.jackson.databind.ObjectMapper realMapper = JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(json)).thenReturn(realMapper.readTree(json));

            assertThat(invokeMapJsonToData(json).getGelesenesBankkonto()).isNull();
        }
    }

    @Nested
    class ZusammenstellungKlassifizierung {

        @Test
        @org.junit.jupiter.api.DisplayName("E-ZUSAMMENSTELLUNG: mapJsonToData gibt null zurück wenn KI SONSTIG zurückgibt")
        void dkv_zusammenstellung_sonstig_ergibt_null() throws Exception {
            // Simuliert, was das KI-Modell nach dem Prompt-Fix für eine
            // DKV-E-ZUSAMMENSTELLUNG zurückgeben soll: SONSTIG + istGeschaeftsdokument=false.
            String json = """
                    {
                      "dokumentTyp": "SONSTIG",
                      "istGeschaeftsdokument": false,
                      "dokumentNummer": null,
                      "betragBrutto": 147.45,
                      "zahlungsziel": "2026-06-25",
                      "confidence": 0.0
                    }
                    """;

            tools.jackson.databind.ObjectMapper realMapper = JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(json)).thenReturn(realMapper.readTree(json));

            LieferantGeschaeftsdokument result = invokeMapJsonToData(json);

            assertThat(result).isNull();
        }

        @Test
        @org.junit.jupiter.api.DisplayName("E-ZUSAMMENSTELLUNG: mapJsonToData gibt null zurück wenn istGeschaeftsdokument=false")
        void istGeschaeftsdokument_false_ergibt_null() throws Exception {
            String json = """
                    {
                      "dokumentTyp": "RECHNUNG",
                      "istGeschaeftsdokument": false,
                      "dokumentNummer": "26/652639533/001",
                      "betragBrutto": 147.45,
                      "confidence": 0.9
                    }
                    """;

            tools.jackson.databind.ObjectMapper realMapper = JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(json)).thenReturn(realMapper.readTree(json));

            LieferantGeschaeftsdokument result = invokeMapJsonToData(json);

            assertThat(result).isNull();
        }

        @Test
        @org.junit.jupiter.api.DisplayName("SONSTIG-Typ (bei istGeschaeftsdokument=true) ergibt ebenfalls null")
        void sonstig_typ_ohne_istGeschaeftsdokument_flag_ergibt_null() throws Exception {
            // Testet den SONSTIG-Branch in mapJsonToData (Z. 2222–2226) separat:
            // auch wenn istGeschaeftsdokument fehlt/true, muss SONSTIG → null liefern.
            String json = """
                    {
                      "dokumentTyp": "SONSTIG",
                      "istGeschaeftsdokument": true,
                      "dokumentNummer": "SONSTIG-001",
                      "betragBrutto": 50.00,
                      "confidence": 0.3
                    }
                    """;

            tools.jackson.databind.ObjectMapper realMapper = JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(json)).thenReturn(realMapper.readTree(json));

            LieferantGeschaeftsdokument result = invokeMapJsonToData(json);

            assertThat(result).isNull();
        }

        @Test
        @org.junit.jupiter.api.DisplayName("Echte DKV-E-RECHNUNG mit RECHNUNG-Typ wird korrekt gemappt")
        void dkv_erechnung_rechnung_wird_akzeptiert() throws Exception {
            String json = """
                    {
                      "dokumentTyp": "RECHNUNG",
                      "istGeschaeftsdokument": true,
                      "dokumentNummer": "26/652639533/001",
                      "dokumentDatum": "2026-06-15",
                      "betragBrutto": 147.45,
                      "betragNetto": 123.91,
                      "mwstSatz": 0.19,
                      "zahlungsziel": "2026-06-25",
                      "bereitsGezahlt": true,
                      "zahlungsart": "SEPA_LASTSCHRIFT",
                      "confidence": 0.95
                    }
                    """;

            tools.jackson.databind.ObjectMapper realMapper = JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(json)).thenReturn(realMapper.readTree(json));

            LieferantGeschaeftsdokument result = invokeMapJsonToData(json);

            assertThat(result).isNotNull();
            assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(result.getDokumentNummer()).isEqualTo("26/652639533/001");
            assertThat(result.getBetragBrutto()).isEqualByComparingTo(new java.math.BigDecimal("147.45"));
        }
    }

    @Nested
    class JsonTruncationHandling {

        // Regression: Gemini kann bei maxOutputTokens-Erreichung eine schlie\u00dfende }
        // anh\u00e4ngen, so dass isJsonTruncated() false-negative liefert, aber Jackson
        // intern noch \"Unexpected end-of-input\" wirft. mapJsonToData soll in diesem Fall
        // null zur\u00fcckgeben (kein unkontrollierter Exception-Throw).
        @Test
        void mapJsonToData_gibt_null_zurueck_bei_jackson_parse_fehler() throws Exception {
            String truncatedJson = "{\"dokumentTyp\": \"RECHNUNG\", \"confidence\": 0.}";
            tools.jackson.databind.ObjectMapper realMapper =
                    JsonMapper.builderWithJackson2Defaults().build();
            when(objectMapper.readTree(truncatedJson))
                    .thenThrow(new StreamReadException(null,
                            "Unexpected end-of-input within/between Object entries"));

            LieferantGeschaeftsdokument result = invokeMapJsonToData(truncatedJson);

            assertThat(result).isNull();
        }

        @Test
        void isJsonTruncated_erkennt_fehlendes_ende_klammer() throws Exception {
            String truncated = "{\"dokumentTyp\": \"RECHNUNG\", \"betrag\":";
            boolean result = invokeIsJsonTruncated(truncated);
            assertThat(result).isTrue();
        }

        @Test
        void isJsonTruncated_erkennt_gueltiges_json_als_nicht_abgeschnitten() throws Exception {
            String valid = "{\"dokumentTyp\": \"RECHNUNG\", \"betrag\": 119.0}";
            boolean result = invokeIsJsonTruncated(valid);
            assertThat(result).isFalse();
        }
    }

    /**
     * Widerrufsbelehrung, AGB & Co.: die KI erkennt sie als „Sonstiges“. Das ist kein
     * Lesefehler – kein zweiter KI-Aufruf und keine manuelle Prüfung.
     */
    @Nested
    class SonstigesIstKeinLesefehler {

        private boolean istKeinGeschaeftsdokument(String json) throws Exception {
            return KiAntwortLeser.istKeinGeschaeftsdokument(
                    JsonMapper.builderWithJackson2Defaults().build().readTree(json));
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.ValueSource(strings = {
                "{\"dokumentTyp\": \"SONSTIG\", \"istGeschaeftsdokument\": false}",
                "{\"dokumentTyp\": \"sonstig\"}",
                "{\"istGeschaeftsdokument\": false}" })
        void erkenntSonstiges(String json) throws Exception {
            assertThat(istKeinGeschaeftsdokument(json)).isTrue();
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.ValueSource(strings = {
                "{\"dokumentTyp\": \"RECHNUNG\", \"istGeschaeftsdokument\": true}",
                "{\"dokumentTyp\": null}",
                "{}" })
        void geschaeftsdokumentIstNichtSonstiges(String json) throws Exception {
            assertThat(istKeinGeschaeftsdokument(json)).isFalse();
        }

        @Test
        void sonstigesErgebnisBrauchtKeinePruefung() throws Exception {
            String json = "{\"dokumentTyp\": \"SONSTIG\"}";

            LieferantGeschaeftsdokument gd = KiAntwortLeser.sonstigesErgebnis(json);

            assertThat(gd.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.SONSTIG);
            assertThat(gd.getManuellePruefungErforderlich()).isFalse();
            assertThat(gd.getAiRawJson()).isEqualTo(json);
            assertThat(gd.getDatenquelle()).isNull();
        }
    }

    private boolean invokeIsJsonTruncated(String json) {
        return KiDokumentAnalyse.isJsonTruncated(json);
    }

    private AnalyzeResponse invokeParseJsonToAnalyzeResponse(String json) {
        return kette.vorschauLeser().parseJsonToAnalyzeResponse(json);
    }

    private LieferantGeschaeftsdokument invokeMapJsonToData(String json) {
        return kette.antwortLeser().mapJsonToData(json);
    }
}
