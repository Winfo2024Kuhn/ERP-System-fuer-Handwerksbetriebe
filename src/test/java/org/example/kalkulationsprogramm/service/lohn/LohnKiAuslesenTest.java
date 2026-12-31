package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterTyp;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiNichtVerfuegbar;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import tools.jackson.databind.json.JsonMapper;

/** Gemeinsamer KI-Aufruf für Einzel- und Sammel-Vorschlag: Hinweise statt Fehler, Grenze 14 MB. */
class LohnKiAuslesenTest {

    private static final byte[] PDF = TestPdfs.mitSeiten(1);

    private KiDienst kiDienst;
    private LohnKiAuslesen auslesen;

    @BeforeEach
    void setUp() {
        kiDienst = mock(KiDienst.class);
        auslesen = new LohnKiAuslesen(kiDienst, JsonMapper.builderWithJackson2Defaults().build());
        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(true);
    }

    private void kiAntwortet(String text) {
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenReturn(new KiErgebnis(text, false, KiAnbieterTyp.GEMINI, "test-modell"));
    }

    @Test
    void liefertDasJsonObjektAuchMitMarkdownZaun() {
        kiAntwortet("```json\n{\"abrechnungen\": []}\n```");

        LohnKiAuslesen.Antwort antwort = auslesen.frage(PDF, "Anweisung", "Text");

        assertThat(antwort.kiVerfuegbar()).isTrue();
        assertThat(antwort.hinweis()).isNull();
        assertThat(antwort.json().path("abrechnungen").isArray()).isTrue();
    }

    @Test
    void schicktPdfAnweisungUndTextAlsJsonAnfrageMitTemperaturNull() {
        kiAntwortet("{}");

        auslesen.frage(PDF, "Anweisung", "Gesuchte Person: Max Mustermann.");

        ArgumentCaptor<KiAnfrage> anfrage = ArgumentCaptor.forClass(KiAnfrage.class);
        verify(kiDienst).sende(eq(KiFunktion.LOHN_AUSLESEN), anfrage.capture());
        assertThat(anfrage.getValue().jsonAntwort()).isTrue();
        assertThat(anfrage.getValue().dateien()).singleElement().satisfies(d -> assertThat(d.istPdf()).isTrue());
    }

    @Test
    void ohneKiOderKiGeradeAusGibtHinweisOhneKi() {
        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(false);
        assertThat(auslesen.frage(PDF, "A", "T")).isEqualTo(new LohnKiAuslesen.Antwort(false, null,
                "Zum Auslesen ist keine KI eingerichtet. Bitte Seiten und Bruttolohn selbst eintragen."));
        verify(kiDienst, never()).sende(any(), any());

        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(true);
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenThrow(new KiNichtVerfuegbar(KiFunktion.LOHN_AUSLESEN, "aus"));
        assertThat(auslesen.frage(PDF, "A", "T").kiVerfuegbar()).isFalse();
    }

    @Test
    void ab14MegabyteWirdDieKiGarNichtGefragt() {
        byte[] gross = new byte[LohnKiAuslesen.MAX_KI_GROESSE];

        LohnKiAuslesen.Antwort antwort = auslesen.frage(gross, "A", "T");

        assertThat(antwort).isEqualTo(new LohnKiAuslesen.Antwort(true, null,
                "Die PDF ist zu groß zum Auslesen durch die KI. Bitte Seiten und Bruttolohn selbst eintragen."));
        assertThat(LohnKiAuslesen.MAX_KI_GROESSE).isEqualTo(14 * 1024 * 1024);
        verify(kiDienst, never()).sende(any(), any());
    }

    @Test
    void knappUnter14MegabyteWirdGefragt() {
        kiAntwortet("{}");

        assertThat(auslesen.frage(new byte[LohnKiAuslesen.MAX_KI_GROESSE - 1], "A", "T").hinweis()).isNull();
    }

    @Test
    void anbieterfehlerKaputteAntwortUndKeinObjektGebenKiFehler() {
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenThrow(new KiAnbieterFehler("Zeitlimit", true, null))
                .thenReturn(new KiErgebnis("Das ist kein JSON", false, KiAnbieterTyp.GEMINI, "m"))
                .thenReturn(new KiErgebnis("{kaputt", false, KiAnbieterTyp.GEMINI, "m"))
                .thenReturn(new KiErgebnis(null, false, KiAnbieterTyp.GEMINI, "m"));

        for (int i = 0; i < 4; i++) {
            assertThat(auslesen.frage(PDF, "A", "T")).as("Versuch " + i).isEqualTo(new LohnKiAuslesen.Antwort(true,
                    null, "Die KI konnte die PDF gerade nicht auslesen. Bitte Seiten und Bruttolohn selbst eintragen."));
        }
    }

    @Test
    void eigeneHinweiseFuerAndereDokumente() {
        LohnKiAuslesen.Hinweise bescheid = new LohnKiAuslesen.Hinweise("ohne KI", "KI-Fehler", "zu groß");

        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(false);
        assertThat(auslesen.frage(PDF, "A", "T", bescheid).hinweis()).isEqualTo("ohne KI");
        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(true);
        assertThat(auslesen.frage(new byte[LohnKiAuslesen.MAX_KI_GROESSE], "A", "T", bescheid).hinweis())
                .isEqualTo("zu groß");
        kiAntwortet("kein JSON");
        assertThat(auslesen.frage(PDF, "A", "T", bescheid).hinweis()).isEqualTo("KI-Fehler");
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenThrow(new KiNichtVerfuegbar(KiFunktion.LOHN_AUSLESEN, "aus"));
        assertThat(auslesen.frage(PDF, "A", "T", bescheid).hinweis()).isEqualTo("ohne KI");
    }
}
