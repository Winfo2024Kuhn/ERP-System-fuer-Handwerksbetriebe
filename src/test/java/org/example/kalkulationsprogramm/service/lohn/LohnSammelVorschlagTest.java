package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LohnSammelVorschlagDto;
import org.example.kalkulationsprogramm.dto.LohnSammelVorschlagDto.Zuordnung;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterTyp;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiTeil;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import tools.jackson.databind.json.JsonMapper;

/** KI-Vorschlag für eine ganze Sammel-PDF. Dummy-Daten: Max Mustermann, Erika Musterfrau. */
class LohnSammelVorschlagTest {

    private KiDienst kiDienst;
    private MitarbeiterRepository mitarbeiterRepository;
    private LohnabrechnungRepository lohnabrechnungRepository;
    private LohnSammelVorschlag vorschlag;

    private static Mitarbeiter person(long id, String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname(nachname);
        return m;
    }

    @BeforeEach
    void setUp() {
        kiDienst = mock(KiDienst.class);
        mitarbeiterRepository = mock(MitarbeiterRepository.class);
        lohnabrechnungRepository = mock(LohnabrechnungRepository.class);
        vorschlag = new LohnSammelVorschlag(
                new LohnKiAuslesen(kiDienst, JsonMapper.builderWithJackson2Defaults().build()),
                mitarbeiterRepository, lohnabrechnungRepository);
        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(true);
        when(mitarbeiterRepository.findAktiveMenschen())
                .thenReturn(List.of(person(7L, "Max", "Mustermann"), person(8L, "Erika", "Musterfrau")));
    }

    private static MockMultipartFile sammelPdf(int seiten) {
        return new MockMultipartFile("datei", "Sammel November.pdf", "application/pdf", TestPdfs.mitSeiten(seiten));
    }

    private void kiAntwortet(String json) {
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenReturn(new KiErgebnis(json, false, KiAnbieterTyp.GEMINI, "test-modell"));
    }

    @Test
    void ordnetAlleAbrechnungenZuSortiertNachErsterSeite() {
        kiAntwortet("""
                {"abrechnungen": [
                  {"name": "Musterfrau, Erika", "seiten": "2-3", "bruttolohn": 603, "monat": 11, "jahr": 2026},
                  {"name": "Anna Beispiel", "seiten": "4", "bruttolohn": "1.200,00", "monat": 11, "jahr": 2026},
                  {"name": "MAX MUSTERMANN", "seiten": "1", "bruttolohn": 2879.8, "monat": 11, "jahr": 2026}
                ]}""");
        when(lohnabrechnungRepository.mitarbeiterIdsMitBrutto(eq(2026), eq(11), anyCollection()))
                .thenReturn(List.of(8L));

        LohnSammelVorschlagDto dto = vorschlag.vorschlag(sammelPdf(4), 2026, 11);

        assertThat(dto.kiVerfuegbar()).isTrue();
        assertThat(dto.seitenGesamt()).isEqualTo(4);
        assertThat(dto.monat()).isEqualTo(11);
        assertThat(dto.jahr()).isEqualTo(2026);
        assertThat(dto.hinweis()).isNull();
        assertThat(dto.zuordnungen()).extracting(Zuordnung::mitarbeiterId).containsExactly(7L, 8L, null);
        assertThat(dto.zuordnungen()).extracting(Zuordnung::seiten).containsExactly("1", "2-3", "4");
        assertThat(dto.zuordnungen()).extracting(Zuordnung::gefundenerName)
                .containsExactly("MAX MUSTERMANN", "Musterfrau, Erika", "Anna Beispiel");
        assertThat(dto.zuordnungen()).extracting(Zuordnung::schonVorhanden).containsExactly(false, true, false);
        assertThat(dto.zuordnungen().get(0).bruttolohn()).isEqualByComparingTo("2879.80");
        assertThat(dto.zuordnungen().get(2).bruttolohn()).isEqualByComparingTo("1200.00");
    }

    @Test
    void schicktDieGanzePdfUndDenErwartetenMonat() {
        kiAntwortet("{\"abrechnungen\": []}");

        vorschlag.vorschlag(sammelPdf(2), 2026, 11);

        ArgumentCaptor<KiAnfrage> anfrage = ArgumentCaptor.forClass(KiAnfrage.class);
        verify(kiDienst).sende(eq(KiFunktion.LOHN_AUSLESEN), anfrage.capture());
        assertThat(anfrage.getValue().dateien()).singleElement().satisfies(d -> assertThat(d.istPdf()).isTrue());
        String text = anfrage.getValue().nachrichten().get(0).teile().stream()
                .filter(KiTeil.Text.class::isInstance).map(t -> ((KiTeil.Text) t).text())
                .reduce("", String::concat);
        assertThat(text).contains("November 2026");
    }

    @Test
    void monatUndJahrAusDerPdfSonstAusDerAnfrage() {
        kiAntwortet("{\"abrechnungen\": [{\"name\": \"Max Mustermann\", \"seiten\": \"1\", \"monat\": 10,"
                + " \"jahr\": 2026}]}");
        LohnSammelVorschlagDto ausPdf = vorschlag.vorschlag(sammelPdf(2), 2026, 11);
        assertThat(ausPdf.monat()).isEqualTo(10);
        assertThat(ausPdf.hinweis()).isEqualTo("Die Abrechnungen sind laut PDF für Oktober 2026. Bitte Monat prüfen.");

        kiAntwortet("{\"abrechnungen\": [{\"name\": \"Max Mustermann\", \"seiten\": \"1\"}]}");
        LohnSammelVorschlagDto ausAnfrage = vorschlag.vorschlag(sammelPdf(2), 2026, 11);
        assertThat(ausAnfrage.monat()).isEqualTo(11);
        assertThat(ausAnfrage.jahr()).isEqualTo(2026);
        assertThat(ausAnfrage.hinweis()).isNull();

        LohnSammelVorschlagDto ohne = vorschlag.vorschlag(sammelPdf(2), null, null);
        assertThat(ohne.monat()).isNull();
        assertThat(ohne.jahr()).isNull();
        assertThat(ohne.zuordnungen()).singleElement().satisfies(z -> assertThat(z.schonVorhanden()).isFalse());
    }

    @Test
    void unbrauchbareSeitenWerdenLeerDerRestBleibt() {
        kiAntwortet("{\"abrechnungen\": [{\"name\": \"Max Mustermann\", \"seiten\": \"99\"},"
                + " {\"name\": \"Erika Musterfrau\", \"seiten\": \"2\"}]}");

        LohnSammelVorschlagDto dto = vorschlag.vorschlag(sammelPdf(3), null, null);

        assertThat(dto.zuordnungen()).extracting(Zuordnung::seiten).containsExactly("2", null);
        assertThat(dto.zuordnungen()).extracting(Zuordnung::mitarbeiterId).containsExactly(8L, 7L);
    }

    @Test
    void einseitigePdfIstSeiteEins() {
        kiAntwortet("{\"abrechnungen\": [{\"name\": \"Max Mustermann\", \"seiten\": null}]}");

        assertThat(vorschlag.vorschlag(sammelPdf(1), null, null).zuordnungen())
                .singleElement().satisfies(z -> assertThat(z.seiten()).isEqualTo("1"));
    }

    @Test
    void keineAbrechnungGefundenGibtHinweis() {
        kiAntwortet("{\"abrechnungen\": []}");

        LohnSammelVorschlagDto dto = vorschlag.vorschlag(sammelPdf(2), 2026, 11);

        assertThat(dto.zuordnungen()).isEmpty();
        assertThat(dto.hinweis()).isEqualTo(
                "Die KI hat in der PDF keine Lohnabrechnung gefunden. Bitte Seiten und Bruttolohn selbst eintragen.");
    }

    @Test
    void hoechstens200Abrechnungen() {
        StringBuilder json = new StringBuilder("{\"abrechnungen\": [");
        for (int i = 0; i < 250; i++) {
            json.append(i == 0 ? "" : ",").append("{\"name\": \"Max Mustermann\", \"seiten\": \"1\"}");
        }
        kiAntwortet(json.append("]}").toString());

        assertThat(vorschlag.vorschlag(sammelPdf(1), null, null).zuordnungen()).hasSize(200);
    }

    @Test
    void ohneKiKiFehlerUndZuGrossGebenHinweisOhneZuordnungen() {
        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(false);
        assertThat(vorschlag.vorschlag(sammelPdf(3), 2026, 11)).isEqualTo(new LohnSammelVorschlagDto(false, 3, 11,
                2026, "Zum Auslesen ist keine KI eingerichtet. Bitte Seiten und Bruttolohn selbst eintragen.",
                List.of()));

        when(kiDienst.verfuegbar(KiFunktion.LOHN_AUSLESEN)).thenReturn(true);
        when(kiDienst.sende(eq(KiFunktion.LOHN_AUSLESEN), any(KiAnfrage.class)))
                .thenThrow(new KiAnbieterFehler("Zeitlimit", true, null))
                .thenReturn(new KiErgebnis("{\"abrechnungen\": \"keine\"}", false, KiAnbieterTyp.GEMINI, "m"));
        String kiFehler = "Die KI konnte die PDF gerade nicht auslesen. Bitte Seiten und Bruttolohn selbst eintragen.";
        assertThat(vorschlag.vorschlag(sammelPdf(3), null, null).hinweis()).isEqualTo(kiFehler);
        assertThat(vorschlag.vorschlag(sammelPdf(3), null, null).hinweis()).isEqualTo(kiFehler);

        MockMultipartFile gross = new MockMultipartFile("datei", "Sammel.pdf", "application/pdf",
                TestPdfs.mitMindestgroesse(14 * 1024 * 1024));
        LohnSammelVorschlagDto zuGross = vorschlag.vorschlag(gross, null, null);
        assertThat(zuGross.hinweis()).isEqualTo(
                "Die PDF ist zu groß zum Auslesen durch die KI. Bitte Seiten und Bruttolohn selbst eintragen.");
        assertThat(zuGross.zuordnungen()).isEmpty();
    }

    @Test
    void ungueltigeEingaben400() {
        assertThatThrownBy(() -> vorschlag.vorschlag(null, null, null))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte eine PDF-Datei auswählen.");
        assertThatThrownBy(() -> vorschlag.vorschlag(sammelPdf(1), 2026, 0))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte einen Monat von 1 bis 12 wählen.");
        assertThatThrownBy(() -> vorschlag.vorschlag(sammelPdf(1), 99, 1))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte ein gültiges Jahr wählen.");
        verify(kiDienst, never()).sende(any(), any());
        verify(lohnabrechnungRepository, never()).mitarbeiterIdsMitBrutto(anyInt(), anyInt(), anyCollection());
    }
}
