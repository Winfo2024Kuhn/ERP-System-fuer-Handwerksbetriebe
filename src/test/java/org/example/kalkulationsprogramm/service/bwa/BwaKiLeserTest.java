package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Ergebnis;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Zeile;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterTyp;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** KI-Lesen der BWA: nur über BWA_AUSLESEN, tolerante Auswertung der Antwort. Erfundene Werte. */
class BwaKiLeserTest {

    private static final byte[] PDF = "%PDF-1.7".getBytes();

    private KiDienst kiDienst;
    private BwaKiLeser leser;

    @BeforeEach
    void setUp() {
        kiDienst = mock(KiDienst.class);
        leser = new BwaKiLeser(kiDienst, JsonMapper.builderWithJackson2Defaults().build());
    }

    private void antwort(String text) {
        when(kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)).thenReturn(true);
        when(kiDienst.sende(eq(KiFunktion.BWA_AUSLESEN), any(KiAnfrage.class)))
                .thenReturn(new KiErgebnis(text, false, KiAnbieterTyp.MISTRAL, "test-modell"));
    }

    @Test
    void ohneZustimmungGehtNichtsAnDieKi() {
        when(kiDienst.verfuegbar(KiFunktion.BWA_AUSLESEN)).thenReturn(false);

        assertThat(leser.lies(PDF)).isEmpty();
        verify(kiDienst, never()).sende(any(), any());
    }

    @Test
    void liestZeilenMitVorzeichenUndKopfdaten() {
        antwort("```json\n{\"dokumentArt\":\"SUMMEN_SALDEN\",\"kontenrahmen\":\"skr03\",\"jahr\":2026,\"monat\":9,"
                + "\"zeilen\":[{\"konto\":\"4360\",\"bezeichnung\":\"Versicherungen\",\"betragMonat\":350,"
                + "\"betragKumuliert\":\"3.150,00\"},"
                + "{\"konto\":\"4970\",\"bezeichnung\":\"Bankgebühren\",\"betragMonat\":null,\"betragKumuliert\":-12.5},"
                + "{\"konto\":\"\",\"bezeichnung\":\"ohne Konto\",\"betragKumuliert\":1},"
                + "{\"konto\":\"4930\",\"bezeichnung\":\"ohne Betrag\"}]}\n```");

        Ergebnis ergebnis = leser.lies(PDF).orElseThrow();

        assertThat(ergebnis.dokumentArt()).isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
        assertThat(ergebnis.kontenrahmen()).isEqualTo(BwaKontenrahmen.SKR03);
        assertThat(ergebnis.jahr()).isEqualTo(2026);
        assertThat(ergebnis.monat()).isEqualTo(9);
        assertThat(ergebnis.zeilen()).extracting(Zeile::konto).containsExactly("4360", "4970");
        assertThat(ergebnis.zeilen().get(0).betragKumuliert()).isEqualByComparingTo("3150.00");
        assertThat(ergebnis.zeilen().get(1).betragKumuliert()).isEqualByComparingTo("-12.50");
        assertThat(ergebnis.zeilen().get(1).betragMonat()).isNull();
    }

    @Test
    void schicktDiePdfUeberDieBwaFunktion() {
        antwort("{\"zeilen\":[]}");

        leser.lies(PDF);

        ArgumentCaptor<KiAnfrage> anfrage = ArgumentCaptor.forClass(KiAnfrage.class);
        verify(kiDienst).sende(eq(KiFunktion.BWA_AUSLESEN), anfrage.capture());
        assertThat(anfrage.getValue().dateien()).hasSize(1);
        assertThat(anfrage.getValue().dateien().getFirst().mimeType()).isEqualTo("application/pdf");
    }

    @Test
    void unsinnigeKopfwerteWerdenVerworfen() {
        antwort("{\"dokumentArt\":\"<script>\",\"kontenrahmen\":\"SKR99\",\"jahr\":\"zwanzig\",\"monat\":13}");

        Ergebnis ergebnis = leser.lies(PDF).orElseThrow();

        assertThat(ergebnis.dokumentArt()).isEqualTo(BwaDokumentArt.UNBEKANNT);
        assertThat(ergebnis.kontenrahmen()).isEqualTo(BwaKontenrahmen.UNBEKANNT);
        assertThat(ergebnis.jahr()).isNull();
        assertThat(ergebnis.monat()).isNull();
        assertThat(ergebnis.zeilen()).isEmpty();
    }

    @Test
    void keinJsonOderFehlerErgibtNichts() {
        antwort("Tut mir leid, das kann ich nicht.");
        assertThat(leser.lies(PDF)).isEmpty();

        antwort("{ kaputt");
        assertThat(leser.lies(PDF)).isEmpty();

        when(kiDienst.sende(eq(KiFunktion.BWA_AUSLESEN), any(KiAnfrage.class)))
                .thenThrow(new KiAnbieterFehler("Zeitüberschreitung", 504, true));
        assertThat(leser.lies(PDF)).isEmpty();
    }

    @Test
    void begrenztDieZahlDerZeilen() {
        StringBuilder json = new StringBuilder("{\"zeilen\":[");
        for (int i = 0; i < BwaKiLeser.MAX_ZEILEN + 50; i++) {
            json.append(i == 0 ? "" : ",").append("{\"konto\":\"4360\",\"betragKumuliert\":1}");
        }
        antwort(json.append("]}").toString());

        assertThat(leser.lies(PDF).orElseThrow().zeilen()).hasSize(BwaKiLeser.MAX_ZEILEN);
    }

    @Test
    void ohnePdfNichts() {
        assertThat(leser.lies(null)).isEmpty();
    }
}
