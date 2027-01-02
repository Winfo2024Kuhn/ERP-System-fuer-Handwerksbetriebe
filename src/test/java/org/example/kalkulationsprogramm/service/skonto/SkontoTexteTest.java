package org.example.kalkulationsprogramm.service.skonto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.service.TextbausteinKatalogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Werte der sechs Skonto-Platzhalter: eine Quelle für PDF, Mail und automatische Auftragsbestätigung. */
class SkontoTexteTest {

    private static final Skonto ZWEI_PROZENT = new Skonto(new BigDecimal("2.00"), 10);
    private static final LocalDate DATUM = LocalDate.of(2027, 1, 2);
    private static final BigDecimal BETRAG = new BigDecimal("1190.00");

    private static Map<String, String> werte(Skonto skonto, SkontoAnlass anlass) {
        return SkontoTexte.platzhalter(skonto, anlass, DATUM, BETRAG);
    }

    @Test
    void rechnungNenntFristUndBetraege() {
        assertThat(werte(ZWEI_PROZENT, SkontoAnlass.RECHNUNG)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "SKONTO", "Bei Zahlung bis 12.01.2027 2 % Skonto (23,80 €): 1.166,20 €",
                "SKONTO_PROZENT", "2", "SKONTO_TAGE", "10", "SKONTO_DATUM", "12.01.2027",
                "SKONTO_BETRAG", "23,80 €", "SKONTO_ZAHLBETRAG", "1.166,20 €"));
    }

    @Test
    void angebotNenntNurProzentUndTage() {
        assertThat(werte(ZWEI_PROZENT, SkontoAnlass.ANGEBOT)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "SKONTO", "2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum",
                "SKONTO_PROZENT", "2", "SKONTO_TAGE", "10", "SKONTO_DATUM", "", "SKONTO_BETRAG", "",
                "SKONTO_ZAHLBETRAG", ""));
        assertThat(werte(new Skonto(new BigDecimal("2.5"), 1), SkontoAnlass.ANGEBOT))
                .containsEntry("SKONTO", "2,5 % Skonto bei Zahlung innerhalb von 1 Tag nach Rechnungsdatum")
                .containsEntry("SKONTO_PROZENT", "2,5");
    }

    @Test
    void ohneSkontoOderAnlassSindAlleSechsLeer() {
        for (Map<String, String> leer : List.of(werte(Skonto.KEINES, SkontoAnlass.RECHNUNG),
                werte(ZWEI_PROZENT, SkontoAnlass.KEINER), SkontoTexte.leer(),
                SkontoTexte.platzhalter(ZWEI_PROZENT, SkontoAnlass.RECHNUNG, DATUM, BigDecimal.ZERO))) {
            assertThat(leer).hasSize(6);
            assertThat(leer.values()).containsOnly("");
        }
    }

    @Test
    void derKatalogKenntGenauDieseSechs() {
        assertThat(new TextbausteinKatalogService().platzhalter().stream()
                .filter(p -> p.token().startsWith("{{SKONTO")).map(p -> p.token().replaceAll("[{}]", "")))
                .containsExactlyInAnyOrderElementsOf(SkontoTexte.leer().keySet());
    }

    @ParameterizedTest
    @ValueSource(strings = { "{{SKONTO}}", "<p>Hinweis: {{ skonto_tage }} Tage</p>", "{{SKONTO_ZAHLBETRAG}}" })
    void erkenntPlatzhalter(String text) {
        assertThat(SkontoTexte.enthaeltPlatzhalter(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "2 % Skonto", "{{SKONTOR}}", "{{ZAHLUNGSZIEL}}", "{{SKONTO" })
    void festerTextIstKeinPlatzhalter(String text) {
        assertThat(SkontoTexte.enthaeltPlatzhalter(text)).isFalse();
        assertThat(SkontoTexte.enthaeltPlatzhalter(null)).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "<p>Danke.</p><p>{{SKONTO}}</p><p>Gruß</p> | <p>Danke.</p><p>Gruß</p>",
            "<p class=\"a\"><span style=\"x\"> {{SKONTO}}&nbsp;</span></p><p>Gruß</p> | <p>Gruß</p>",
            "<div>{{ skonto }}</div><p>Gruß</p> | <p>Gruß</p>",
            "<p>Hinweis: {{SKONTO}}</p> | <p>Hinweis: {{SKONTO}}</p>",
            "<p>{{SKONTO}}</p><p></p> | <p></p>" })
    void alleinStehenderPlatzhalterNimmtSeinenAbsatzMit(String text, String erwartet) {
        assertThat(SkontoTexte.ohneLeereAbsaetze(text, SkontoTexte.leer())).isEqualTo(erwartet);
        assertThat(SkontoTexte.ohneLeereAbsaetze(text, werte(ZWEI_PROZENT, SkontoAnlass.ANGEBOT))).isEqualTo(text);
    }

    @Test
    void eigeneZeileVerschwindetAuchImKlartext() {
        assertThat(SkontoTexte.ohneLeereAbsaetze("Danke.\n{{SKONTO}}\nGruß", SkontoTexte.leer()))
                .isEqualTo("Danke.\nGruß");
        assertThat(SkontoTexte.ohneLeereAbsaetze("Danke.\n{{SKONTO}}", SkontoTexte.leer())).isEqualTo("Danke.\n");
    }

    @ParameterizedTest
    @CsvSource({ "RECHNUNG, RECHNUNG", "Schlussrechnung, RECHNUNG", "Angebot, ANGEBOT", "NACHTRAGSANGEBOT, ANGEBOT",
            "Auftragsbestätigung, ANGEBOT", "AUFTRAGSBESTAETIGUNG, ANGEBOT", "Gutschrift, KEINER", "STORNO, KEINER",
            "1. Mahnung, KEINER", "unbekannt, KEINER", ", KEINER" })
    void anlassAusDerDokumentart(String dokumentart, SkontoAnlass erwartet) {
        assertThat(SkontoAnlass.fuer(dokumentart)).isEqualTo(erwartet);
    }
}
