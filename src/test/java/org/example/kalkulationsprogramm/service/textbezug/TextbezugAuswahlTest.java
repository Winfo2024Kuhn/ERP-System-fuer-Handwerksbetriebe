package org.example.kalkulationsprogramm.service.textbezug;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.service.GespeichertePositionen;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import tools.jackson.databind.json.JsonMapper;

class TextbezugAuswahlTest {

    private static final LocalDate RECHNUNGSDATUM = LocalDate.of(2026, 7, 31);
    private static final String TEXT = "Rechnung RE-2026-0815\nUrsprünglicher Auftrag AU-2026-1234";

    private final TextbezugAuswahl auswahl = new TextbezugAuswahl(new LieferantDokumentAbgleich(
            JsonMapper.builderWithJackson2Defaults().build(), mock(GespeichertePositionen.class)));
    private final List<LieferantDokumentVerknuepfungSperre> sperren = new ArrayList<>();
    private long naechsteId = 1;
    private final LieferantDokument rechnung = rechnung("ZUGFERD");

    private LieferantDokument dokument(LieferantDokumentTyp typ, String nummer, LocalDate datum) {
        LieferantDokument d = new LieferantDokument();
        d.setId(naechsteId++);
        d.setTyp(typ);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(d.getId());
        gd.setDokumentNummer(nummer);
        gd.setDokumentDatum(datum);
        d.setGeschaeftsdaten(gd);
        return d;
    }

    private LieferantDokument rechnung(String datenquelle) {
        LieferantDokument r = dokument(LieferantDokumentTyp.RECHNUNG, "RE-2026-0815", RECHNUNGSDATUM);
        r.setLieferant(new Lieferanten());
        r.getGeschaeftsdaten().setDatenquelle(datenquelle);
        return r;
    }

    private LieferantDokument ab(String nummer) {
        return dokument(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, nummer, LocalDate.of(2026, 7, 1));
    }

    private LieferantDokument lieferschein(String nummer) {
        return dokument(LieferantDokumentTyp.LIEFERSCHEIN, nummer, LocalDate.of(2026, 7, 15));
    }

    private List<LieferantDokument> waehle(String text, LieferantDokument... andere) {
        List<LieferantDokument> alle = new ArrayList<>(Arrays.asList(andere));
        alle.add(rechnung);
        return auswahl.neueVorgaenger(rechnung, text, alle, sperren);
    }

    @Test
    void genannterAuftragWirdGewaehlt() {
        LieferantDokument ab = ab("AU-2026-1234");

        assertThat(waehle(TEXT, ab, ab("AU-2026-9999"))).containsExactly(ab);
    }

    @Test
    void alleGenanntenLieferscheineUndDieAbWerdenGewaehlt() {
        LieferantDokument ls1 = lieferschein("LS-70001");
        LieferantDokument ls2 = lieferschein("LS-70002");
        LieferantDokument ab = ab("AU-2026-1234");

        assertThat(waehle(TEXT + "\nLieferscheine LS-70001, LS-70002", ls1, ls2, ab))
                .containsExactlyInAnyOrder(ls1, ls2, ab);
    }

    @Test
    void doppelteNummerDerselbenArtIstNichtEindeutig() {
        LieferantDokument ls = lieferschein("LS-70001");

        assertThat(waehle(TEXT + " LS-70001", ab("AU-2026-1234"), ab("au 2026/1234"), ls)).containsExactly(ls);
    }

    /** Zwei Fassungen derselben Auftragsbestätigung sind verknüpft: Die neueste zählt. */
    @Test
    void vonMehrerenFassungenZaehltDieNeueste() {
        LieferantDokument v1 = ab("AU-2026-1234");
        LieferantDokument v3 = ab("AU-2026-1234");
        v3.getGeschaeftsdaten().setDokumentDatum(LocalDate.of(2026, 7, 9));
        LieferantDokument v2 = ab("AU-2026-1234");
        v2.getGeschaeftsdaten().setDokumentDatum(LocalDate.of(2026, 7, 5));
        v2.getVerknuepfteDokumente().add(v1);
        v3.getVerknuepfteDokumente().add(v2);

        assertThat(waehle(TEXT, v1, v2, v3)).containsExactly(v3);
        assertThat(waehle(TEXT, v1, v2, v3, ab("AU-2026-1234"))).as("eine vierte ohne Verbindung").isEmpty();
    }

    @Test
    void doppelteNummerZaehltAuchAusserhalbDesFensters() {
        LieferantDokument alt = ab("AU-2026-1234");
        alt.getGeschaeftsdaten().setDokumentDatum(null);

        assertThat(waehle(TEXT, ab("AU-2026-1234"), alt)).isEmpty();
    }

    @Test
    void gleicheNummerAufAbUndLieferscheinIstEindeutigJeArt() {
        LieferantDokument ab = ab("AU-2026-1234");
        LieferantDokument ls = lieferschein("AU-2026-1234");

        assertThat(waehle(TEXT, ab, ls)).containsExactlyInAnyOrder(ab, ls);
    }

    @ParameterizedTest
    @CsvSource({ "2026-03-02,false", "2026-03-03,true", "2026-08-10,true", "2026-08-11,false" })
    void nurImRechnungsfenster(LocalDate abDatum, boolean erlaubt) {
        LieferantDokument ab = dokument(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AU-2026-1234", abDatum);

        assertThat(waehle(TEXT, ab)).hasSize(erlaubt ? 1 : 0);
    }

    @Test
    void ohneDatumKeineZuordnung() {
        LieferantDokument ab = ab("AU-2026-1234");
        ab.getGeschaeftsdaten().setDokumentDatum(null);
        assertThat(waehle(TEXT, ab)).isEmpty();

        LieferantDokument mitDatum = ab("AU-2026-1234");
        rechnung.getGeschaeftsdaten().setDokumentDatum(null);
        assertThat(waehle(TEXT, mitDatum)).isEmpty();
    }

    @Test
    void gestreuteNummerIstDieKundennummer() {
        // Dieselbe Nummer steht über Monate auf den Belegen – hier als Bestellnummer anderer ABs.
        LieferantDokument ab = ab("10077");
        LieferantDokument alt = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-60001", LocalDate.of(2026, 1, 5));
        alt.getGeschaeftsdaten().setReferenzNummer("10077");

        assertThat(waehle("Ihr Auftrag 10077", ab)).containsExactly(ab);
        assertThat(waehle("Ihr Auftrag 10077", ab, alt)).isEmpty();
    }

    @Test
    void gesperrtesPaarBleibtGeloest() {
        LieferantDokument ab = ab("AU-2026-1234");
        sperren.add(new LieferantDokumentVerknuepfungSperre(rechnung.getId(), ab.getId(), LocalDateTime.now()));

        assertThat(waehle(TEXT, ab)).isEmpty();
    }

    @Test
    void schonVerknuepfteUndAndereTypenBleibenAussenVor() {
        LieferantDokument verknuepft = ab("AU-2026-1234");
        rechnung.getVerknuepfteDokumente().add(verknuepft);

        assertThat(waehle(TEXT + " AN-55555 RE-44444", verknuepft,
                dokument(LieferantDokumentTyp.ANGEBOT, "AN-55555", RECHNUNGSDATUM),
                dokument(LieferantDokumentTyp.RECHNUNG, "RE-44444", RECHNUNGSDATUM))).isEmpty();
    }

    @Test
    void eigeneRechnungsnummerZaehltNie() {
        assertThat(waehle("Rechnung RE-2026-0815", lieferschein("RE-2026-0815"))).isEmpty();
    }

    @Test
    void nurERechnungenMitEchtemPdf() {
        LieferantDokument ab = ab("AU-2026-1234");
        rechnung.setLesefassung(true);
        assertThat(waehle(TEXT, ab)).isEmpty();

        rechnung.setLesefassung(false);
        rechnung.getGeschaeftsdaten().setDatenquelle("AI");
        assertThat(waehle(TEXT, ab)).isEmpty();

        rechnung.getGeschaeftsdaten().setDatenquelle("XML");
        rechnung.setTyp(LieferantDokumentTyp.GUTSCHRIFT);
        assertThat(waehle(TEXT, ab)).isEmpty();

        rechnung.setTyp(LieferantDokumentTyp.RECHNUNG);
        assertThat(waehle(TEXT, ab)).containsExactly(ab);
    }
}
