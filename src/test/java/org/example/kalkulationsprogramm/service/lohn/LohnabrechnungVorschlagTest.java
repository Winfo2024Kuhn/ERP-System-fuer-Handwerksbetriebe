package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LohnabrechnungVorschlagDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterTyp;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiInhaltNichtLesbar;
import org.example.kalkulationsprogramm.service.ki.KiNichtVerfuegbar;
import org.example.kalkulationsprogramm.service.ki.KiTeil;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

/** KI-Vorschlag aus einer Sammel-PDF: Seiten und Bruttolohn einer Person. Dummy-Daten: Max Mustermann. */
class LohnabrechnungVorschlagTest {

    private static final String OHNE_KI =
            "Zum Auslesen ist keine KI eingerichtet. Bitte Seiten und Bruttolohn selbst eintragen.";
    private static final String KI_FEHLER =
            "Die KI konnte die PDF gerade nicht auslesen. Bitte Seiten und Bruttolohn selbst eintragen.";

    private KiDienst kiDienst;
    private MitarbeiterRepository mitarbeiterRepository;
    private LohnabrechnungVorschlag vorschlag;

    @BeforeEach
    void setUp() {
        kiDienst = mock(KiDienst.class);
        mitarbeiterRepository = mock(MitarbeiterRepository.class);
        vorschlag = new LohnabrechnungVorschlag(
                new LohnKiAuslesen(kiDienst, JsonMapper.builderWithJackson2Defaults().build()), mitarbeiterRepository);

        Mitarbeiter max = new Mitarbeiter();
        max.setId(3L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        when(mitarbeiterRepository.findById(3L)).thenReturn(Optional.of(max));
        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(true);
    }

    private static MockMultipartFile sammelPdf(int seiten) {
        return new MockMultipartFile("datei", "Sammel November.pdf", "application/pdf", TestPdfs.mitSeiten(seiten));
    }

    private void kiAntwortet(String json) {
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenReturn(new KiErgebnis(json, false, KiAnbieterTyp.GEMINI, "test-modell"));
    }

    @Test
    void findetSeitenUndBruttolohnDerPerson() {
        kiAntwortet("""
                ```json
                {"gefunden": true, "name": "Max Mustermann", "seiten": "4, 3", "bruttolohn": "2.879,80",
                 "monat": 11, "jahr": 2026}
                ```""");

        LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(sammelPdf(12), 3L, 2026, 11);

        assertThat(dto.kiVerfuegbar()).isTrue();
        assertThat(dto.seitenGesamt()).isEqualTo(12);
        assertThat(dto.seiten()).isEqualTo("3-4");
        assertThat(dto.bruttolohn()).isEqualByComparingTo("2879.80");
        assertThat(dto.monat()).isEqualTo(11);
        assertThat(dto.jahr()).isEqualTo(2026);
        assertThat(dto.gefundenerName()).isEqualTo("Max Mustermann");
        assertThat(dto.hinweis()).isNull();
    }

    @Test
    void schicktPdfNamenUndErwartetenMonatAnDieLohnFunktion() {
        kiAntwortet("{\"gefunden\": false}");

        vorschlag.vorschlag(sammelPdf(2), 3L, 2026, 11);

        ArgumentCaptor<KiAnfrage> anfrage = ArgumentCaptor.forClass(KiAnfrage.class);
        verify(kiDienst).sende(eq(KiFunktion.LOHN_AUSLESEN), anfrage.capture());
        assertThat(anfrage.getValue().jsonAntwort()).isTrue();
        assertThat(anfrage.getValue().dateien()).singleElement()
                .satisfies(d -> assertThat(d.istPdf()).isTrue());
        String text = anfrage.getValue().nachrichten().get(0).teile().stream()
                .filter(KiTeil.Text.class::isInstance).map(t -> ((KiTeil.Text) t).text())
                .reduce("", String::concat);
        assertThat(text).contains("Max Mustermann").contains("November 2026");
    }

    @Test
    void ohneKiNurSeitenzahlUndHinweis() {
        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(false);

        LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(sammelPdf(5), 3L, null, null);

        assertThat(dto).isEqualTo(new LohnabrechnungVorschlagDto(false, 5, null, null, null, null, null, OHNE_KI));
        verify(kiDienst, never()).sende(any(), any());
    }

    @Test
    void kiGeradeAusgeschaltetZaehltWieKeineKi() {
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenThrow(new KiNichtVerfuegbar(KiFunktion.LOHN_AUSLESEN, "aus"));

        LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(sammelPdf(5), 3L, null, null);

        assertThat(dto.kiVerfuegbar()).isFalse();
        assertThat(dto.hinweis()).isEqualTo(OHNE_KI);
    }

    @Test
    void personNichtInDerPdf() {
        kiAntwortet("{\"gefunden\": false, \"name\": null, \"seiten\": null, \"bruttolohn\": 1200}");

        LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(sammelPdf(6), 3L, 2026, 11);

        assertThat(dto).isEqualTo(new LohnabrechnungVorschlagDto(true, 6, null, null, null, null, null,
                "Max Mustermann wurde in der PDF nicht gefunden. Bitte die Seiten selbst angeben."));
    }

    @Test
    void kiFehlerZeitueberschreitungUndKaputteAntwortGeben200MitHinweis() {
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenThrow(new KiAnbieterFehler("Zeitlimit", true, null))
                .thenThrow(new KiInhaltNichtLesbar("Format"))
                .thenReturn(new KiErgebnis("Das ist kein JSON", false, KiAnbieterTyp.GEMINI, "m"))
                .thenReturn(new KiErgebnis("{\"gefunden\": true, \"seiten\": \"99\"}", false, KiAnbieterTyp.GEMINI, "m"));

        for (int i = 0; i < 4; i++) {
            LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(sammelPdf(3), 3L, 2026, 11);
            assertThat(dto).as("Versuch " + i)
                    .isEqualTo(new LohnabrechnungVorschlagDto(true, 3, null, null, null, null, null, KI_FEHLER));
        }
    }

    @Test
    void einseitigePdfIstImmerSeiteEins() {
        kiAntwortet("{\"gefunden\": true, \"name\": \"Max Mustermann\", \"seiten\": null, \"bruttolohn\": 2500}");

        LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(sammelPdf(1), 3L, null, null);

        assertThat(dto.seiten()).isEqualTo("1");
        assertThat(dto.bruttolohn()).isEqualByComparingTo("2500.00");
    }

    @Test
    void andererMonatInDerPdfGibtHinweisAberWerte() {
        kiAntwortet("{\"gefunden\": true, \"name\": \"Max Mustermann\", \"seiten\": \"2\", \"bruttolohn\": 2500,"
                + " \"monat\": 10, \"jahr\": 2026}");

        LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(sammelPdf(3), 3L, 2026, 11);

        assertThat(dto.seiten()).isEqualTo("2");
        assertThat(dto.monat()).isEqualTo(10);
        assertThat(dto.jahr()).isEqualTo(2026);
        assertThat(dto.hinweis()).isEqualTo("Die Abrechnung ist laut PDF für Oktober 2026. Bitte Monat prüfen.");
    }

    @Test
    void anderesJahrGibtHinweisOhneErwartetenMonatKeinen() {
        kiAntwortet("{\"gefunden\": true, \"seiten\": \"2\", \"monat\": 11, \"jahr\": 2025}");

        assertThat(vorschlag.vorschlag(sammelPdf(3), 3L, 2026, 11).hinweis())
                .isEqualTo("Die Abrechnung ist laut PDF für November 2025. Bitte Monat prüfen.");
        assertThat(vorschlag.vorschlag(sammelPdf(3), 3L, null, null).hinweis()).isNull();
    }

    @Test
    void unplausibleWerteWerdenVerworfen() {
        kiAntwortet("{\"gefunden\": true, \"name\": \"<script>alert(1)</script>Max Mustermann\", \"seiten\": \"1\","
                + " \"bruttolohn\": \"viel\", \"monat\": 13, \"jahr\": \"zweitausend\"}");

        LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(sammelPdf(3), 3L, 2026, 11);

        assertThat(dto.seiten()).isEqualTo("1");
        assertThat(dto.bruttolohn()).isNull();
        assertThat(dto.monat()).isNull();
        assertThat(dto.jahr()).isNull();
        assertThat(dto.gefundenerName()).doesNotContain("<").contains("Max Mustermann");
        assertThat(dto.hinweis()).isNull();
    }

    @Test
    void bruttoUeberEinerMillionWirdVerworfen() {
        kiAntwortet("{\"gefunden\": true, \"seiten\": \"1\", \"bruttolohn\": 2000000}");

        assertThat(vorschlag.vorschlag(sammelPdf(2), 3L, null, null).bruttolohn()).isNull();
    }

    @Test
    void unbekannterMitarbeiter404() {
        assertThatThrownBy(() -> vorschlag.vorschlag(sammelPdf(2), 99L, null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Mitarbeiter nicht gefunden.");
                });
        verify(kiDienst, never()).sende(any(), any());
    }

    @Test
    void pflichtfelderUndUngueltigeEingaben400() {
        assertThatThrownBy(() -> vorschlag.vorschlag(null, 3L, null, null))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte eine PDF-Datei auswählen.");
        assertThatThrownBy(() -> vorschlag.vorschlag(sammelPdf(1), null, null, null))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte einen Mitarbeiter wählen.");
        assertThatThrownBy(() -> vorschlag.vorschlag(sammelPdf(1), 3L, 2026, 13))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte einen Monat von 1 bis 12 wählen.");
        assertThatThrownBy(() -> vorschlag.vorschlag(sammelPdf(1), 3L, 1999, 1))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte ein gültiges Jahr wählen.");
        assertThatThrownBy(() -> vorschlag.vorschlag(new MockMultipartFile("datei", "x.pdf", "application/pdf",
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)), 3L, null, null))
                .hasMessage("Bitte eine PDF-Datei auswählen.");
        assertThatThrownBy(() -> vorschlag.vorschlag(new MockMultipartFile("datei", "x.pdf", "application/pdf",
                TestPdfs.mitPasswort()), 3L, null, null))
                .hasMessage("Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.");
        verify(kiDienst, never()).sende(any(), any());
    }

    @Test
    void negativerBetragWirdAlsBetragGelesen() {
        kiAntwortet("{\"gefunden\": true, \"seiten\": \"1\", \"bruttolohn\": -2879.8}");

        assertThat(vorschlag.vorschlag(sammelPdf(2), 3L, null, null).bruttolohn())
                .isEqualTo(new BigDecimal("2879.80"));
    }

    @Test
    void pdfAb14MegabyteGehtNichtAnDieKi() {
        MockMultipartFile gross = new MockMultipartFile("datei", "Sammel.pdf", "application/pdf",
                TestPdfs.mitMindestgroesse(14 * 1024 * 1024));

        LohnabrechnungVorschlagDto dto = vorschlag.vorschlag(gross, 3L, null, null);

        assertThat(dto).isEqualTo(new LohnabrechnungVorschlagDto(true, 1, null, null, null, null, null,
                "Die PDF ist zu groß zum Auslesen durch die KI. Bitte Seiten und Bruttolohn selbst eintragen."));
        verify(kiDienst, never()).sende(any(), any());
    }
}
