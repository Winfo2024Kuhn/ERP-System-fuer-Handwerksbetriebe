package org.example.kalkulationsprogramm.service.bgbescheid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidVorschlagDto;
import org.example.kalkulationsprogramm.service.lohn.LohnKiAuslesen;
import org.example.kalkulationsprogramm.service.lohn.TestPdfs;
import org.example.kalkulationsprogramm.service.pdf.HochgeladenePdf;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import tools.jackson.databind.json.JsonMapper;

/** KI-Vorschlag aus einem Bescheid: speichert nichts, liest tolerant, Hinweise für Bescheide. */
class BgBescheidVorschlagTest {

    private static final Clock UHR = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneId.of("Europe/Berlin"));
    private static final MockMultipartFile PDF =
            new MockMultipartFile("datei", "bescheid.pdf", "application/pdf", TestPdfs.mitSeiten(2));

    private LohnKiAuslesen ki;
    private BgBescheidVorschlag vorschlag;

    @BeforeEach
    void setUp() {
        ki = mock(LohnKiAuslesen.class);
        vorschlag = new BgBescheidVorschlag(ki, UHR);
    }

    private void kiAntwortet(String json) {
        when(ki.frage(any(), anyString(), anyString(), eq(BgBescheidVorschlag.HINWEISE)))
                .thenReturn(new LohnKiAuslesen.Antwort(true, JsonMapper.builderWithJackson2Defaults().build()
                        .readTree(json), null));
    }

    @Test
    void liestJahrBeitragUndLohnsummeAuchAlsText() {
        kiAntwortet("{\"jahr\": 2025, \"beitrag\": \"3.786,00\", \"lohnsumme\": 176900}");

        BgBescheidVorschlagDto dto = vorschlag.vorschlag(PDF);

        assertThat(dto.kiVerfuegbar()).isTrue();
        assertThat(dto.jahr()).isEqualTo(2025);
        assertThat(dto.beitrag()).isEqualByComparingTo("3786.00");
        assertThat(dto.lohnsumme()).isEqualByComparingTo("176900.00");
        assertThat(dto.hinweis()).isNull();
    }

    @Test
    void unplausibleWerteWerdenNull() {
        kiAntwortet("{\"jahr\": 1999, \"beitrag\": -5, \"lohnsumme\": \"<script>alert(1)</script>\"}");

        BgBescheidVorschlagDto dto = vorschlag.vorschlag(PDF);

        assertThat(dto.jahr()).isNull();
        assertThat(dto.beitrag()).isNull();
        assertThat(dto.lohnsumme()).isNull();
        assertThat(dto.hinweis()).isEqualTo(BgBescheidVorschlag.NICHTS_GEFUNDEN);
    }

    @Test
    void betragAlsTextMitEuroZeichenZaehltNegativerNicht() {
        kiAntwortet("{\"jahr\": 2025, \"beitrag\": \"3.786,00 €\", \"lohnsumme\": \"-176900\"}");

        BgBescheidVorschlagDto dto = vorschlag.vorschlag(PDF);

        assertThat(dto.beitrag()).isEqualByComparingTo("3786.00");
        assertThat(dto.lohnsumme()).isNull();
    }

    @Test
    void zuHoheBetraegeUndJahrInDerZukunftWerdenNull() {
        kiAntwortet("{\"jahr\": 2028, \"beitrag\": 10000000, \"lohnsumme\": 1000000000, \"x\": 1}");

        BgBescheidVorschlagDto dto = vorschlag.vorschlag(PDF);

        assertThat(dto.jahr()).isNull();
        assertThat(dto.beitrag()).isNull();
        assertThat(dto.lohnsumme()).isNull();
    }

    @Test
    void teilweiseGefundenOhneHinweis() {
        kiAntwortet("{\"jahr\": 2027, \"beitrag\": null}");

        BgBescheidVorschlagDto dto = vorschlag.vorschlag(PDF);

        assertThat(dto.jahr()).isEqualTo(2027);
        assertThat(dto.beitrag()).isNull();
        assertThat(dto.hinweis()).isNull();
    }

    @Test
    void ohneKiKommtDerHinweisFuerBescheide() {
        when(ki.frage(any(), anyString(), anyString(), eq(BgBescheidVorschlag.HINWEISE)))
                .thenReturn(new LohnKiAuslesen.Antwort(false, null, BgBescheidVorschlag.HINWEISE.ohneKi()));

        BgBescheidVorschlagDto dto = vorschlag.vorschlag(PDF);

        assertThat(dto.kiVerfuegbar()).isFalse();
        assertThat(dto.jahr()).isNull();
        assertThat(dto.hinweis()).isEqualTo(
                "Zum Auslesen ist keine KI eingerichtet. Bitte Jahr, Beitrag und Lohnsumme selbst eintragen.");
        assertThat(BgBescheidVorschlag.HINWEISE.kiFehler()).endsWith("Bitte Jahr, Beitrag und Lohnsumme selbst eintragen.");
        assertThat(BgBescheidVorschlag.HINWEISE.zuGross()).endsWith("Bitte Jahr, Beitrag und Lohnsumme selbst eintragen.");
    }

    @Test
    void kaputtePdfGibt400UndFragtKeineKi() {
        MockMultipartFile kaputt = new MockMultipartFile("datei", "a.pdf", "application/pdf",
                "%PDF-1.7 kaputt".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        assertThatThrownBy(() -> vorschlag.vorschlag(kaputt)).hasMessage(HochgeladenePdf.KEINE_PDF);
        assertThatThrownBy(() -> vorschlag.vorschlag(null)).hasMessage(HochgeladenePdf.KEINE_PDF);
        verify(ki, never()).frage(any(), anyString(), anyString(), any());
    }
}
