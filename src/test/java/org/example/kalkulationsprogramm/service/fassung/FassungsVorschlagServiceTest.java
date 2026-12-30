package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.fassung.FassungsTestdaten.ARTIKEL;
import static org.example.kalkulationsprogramm.service.fassung.FassungsTestdaten.TAG;
import static org.example.kalkulationsprogramm.service.fassung.FassungsTestdaten.ab;
import static org.example.kalkulationsprogramm.service.fassung.FassungsTestdaten.beleg;
import static org.example.kalkulationsprogramm.service.fassung.FassungsTestdaten.verknuepfe;
import static org.example.kalkulationsprogramm.service.fassung.FassungsTestdaten.ware;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.FassungsVorschlag;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.service.GespeichertePositionen;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBau;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.json.JsonMapper;

/** Wann das Programm nach „neue Version?“ fragt und wann nicht. */
@ExtendWith(MockitoExtension.class)
class FassungsVorschlagServiceTest {

    @Mock private LieferantDokumentVerknuepfungSperreRepository sperren;
    @Mock private LieferantDokumentErsetzungRepository ersetzungen;
    @Mock private NummernPruefung artikel;

    private final Map<Long, List<AusgelesenePosition>> positionen = new HashMap<>();
    private final List<LieferantDokumentErsetzung> antworten = new ArrayList<>();
    private LieferantDokumentAbgleich abgleich;
    private FassungsVorschlagService service;

    @BeforeEach
    void setUp() {
        abgleich = new LieferantDokumentAbgleich(JsonMapper.builderWithJackson2Defaults().build(),
                mock(GespeichertePositionen.class));
        service = new FassungsVorschlagService(abgleich, sperren, artikel);
        lenient().when(artikel.positionen(anyCollection())).thenReturn(positionen);
        lenient().when(ersetzungen.findByAltDokumentIdIn(anyCollection())).thenReturn(antworten);
    }

    private List<FassungsVorschlag> fragen(LieferantDokument... belege) {
        List<DokumentenKette> ketten = KettenBau.buildKetten(List.of(belege));
        new FassungsKennzeichen(ersetzungen).trageEin(ketten);
        Map<Long, LieferantDokument> nachId = Stream.of(belege)
                .collect(Collectors.toMap(LieferantDokument::getId, Function.identity()));
        return service.suche(ketten, new FassungsVorschlagService.Umfeld(ketten, nachId, antworten,
                abgleich.neuerSpeicher())).values().stream().flatMap(List::stream).toList();
    }

    private LieferantDokument mitArtikeln(LieferantDokument ab, List<AusgelesenePosition> liste) {
        positionen.put(ab.getId(), liste);
        ab.getGeschaeftsdaten().setAiRawJson(json(null, liste));
        return ab;
    }

    private static String json(String ersetzt, List<AusgelesenePosition> liste) {
        String zeilen = liste.stream().map(p -> "{\"positionsArt\":\"WARE\",\"bezeichnung\":\"" + p.bezeichnung()
                + "\",\"menge\":" + p.menge() + "}").collect(Collectors.joining(","));
        return "{" + (ersetzt == null ? "" : "\"ersetztNummer\":\"" + ersetzt + "\",")
                + "\"artikelPositionen\":[" + zeilen + "]}";
    }

    @Test
    void gleicheArtikelUndRabattFragtNach() {
        var alt = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var neu = mitArtikeln(ab(2, "1201", TAG.plusDays(2), "980.00"), ARTIKEL);

        assertThat(fragen(alt, neu)).singleElement().satisfies(f -> {
            assertThat(f.neu().id).isEqualTo(2L);
            assertThat(f.alt().id).isEqualTo(1L);
            assertThat(f.unterschiede()).containsExactly("gleiche Artikel", "2 % günstiger");
            assertThat(f.gruende()).containsExactly("Gleiche Artikel");
        });
    }

    @Test
    void zweiEchteGleicheBestellungenFragenNicht() {
        var erste = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var zweite = mitArtikeln(ab(2, "1201", TAG.plusDays(2), "1000.00"), ARTIKEL);
        zweite.getGeschaeftsdaten().setLiefertermin(TAG.plusDays(20));
        erste.getGeschaeftsdaten().setLiefertermin(TAG.plusDays(10));

        assertThat(fragen(erste, zweite)).isEmpty();
    }

    @Test
    void verschiedeneEigeneBestellnummernSprechenDagegen() {
        var erste = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var zweite = mitArtikeln(ab(2, "1201", TAG.plusDays(2), "980.00"), ARTIKEL);
        erste.getGeschaeftsdaten().setBestellnummer("4711");
        zweite.getGeschaeftsdaten().setBestellnummer("4712");

        assertThat(fragen(erste, zweite)).isEmpty();
    }

    @Test
    void gleicheBestellnummerMitGeaendertemTerminMengeUndArtikel() {
        var alt = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var neu = mitArtikeln(ab(2, "1201", TAG.plusDays(2), "1000.00"), List.of(
                ware("Flachstahl 50x5 S235", "8"), ARTIKEL.get(1), ARTIKEL.get(2), ware("Winkelstahl 30x30x3", "2")));
        alt.getGeschaeftsdaten().setBestellnummer("4711");
        neu.getGeschaeftsdaten().setBestellnummer("4711");
        alt.getGeschaeftsdaten().setLiefertermin(TAG.plusDays(14));
        neu.getGeschaeftsdaten().setLiefertermin(TAG.plusDays(21));

        assertThat(fragen(alt, neu)).singleElement().satisfies(f -> {
            assertThat(f.unterschiede()).containsExactly("1 Artikel neu: Winkelstahl 30x30x3",
                    "Menge jetzt 8 statt 10: Flachstahl 50x5 S235",
                    "Liefertermin jetzt 22.10.2026 statt 15.10.2026");
            assertThat(f.gruende()).contains("Gleiche Bestellnummer 4711");
        });
    }

    @Test
    void gleichesAngebotReichtMitEinemArtikel() {
        var angebot = beleg(1, LieferantDokumentTyp.ANGEBOT, "AN-9", TAG.minusDays(5), null);
        var alt = mitArtikeln(ab(2, "1184", TAG, "1000.00"), ARTIKEL.subList(0, 1));
        var neu = mitArtikeln(ab(3, "1201", TAG.plusDays(2), "990.00"), ARTIKEL.subList(0, 1));
        verknuepfe(alt, angebot);
        verknuepfe(neu, angebot);

        assertThat(fragen(angebot, alt, neu)).singleElement()
                .satisfies(f -> assertThat(f.gruende()).contains("Gleiches Angebot"));
    }

    @Test
    void kundennummerAlsBestellnummerFragtNicht() {
        List<LieferantDokument> abs = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            var ab = ab(i, "118" + i, TAG.plusDays(i), "1000.00");
            ab.getGeschaeftsdaten().setBestellnummer("4711");
            abs.add(mitArtikeln(ab, List.of(ware("Bauteil Nummer" + i + " lackiert", "1"))));
        }

        assertThat(fragen(abs.toArray(LieferantDokument[]::new))).isEmpty();
    }

    @Test
    void geliefertFragtNurWennDieAlteNummerGenanntWird() {
        var alt = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var lieferschein = beleg(2, LieferantDokumentTyp.LIEFERSCHEIN, "LS 5", TAG.plusDays(1), null);
        verknuepfe(lieferschein, alt);
        var neu = mitArtikeln(ab(3, "1201", TAG.plusDays(2), "980.00"), ARTIKEL);

        assertThat(fragen(alt, lieferschein, neu)).isEmpty();

        neu.getGeschaeftsdaten().setAiRawJson(json("AB 1184", ARTIKEL));
        assertThat(fragen(alt, lieferschein, neu)).singleElement()
                .satisfies(f -> assertThat(f.gruende()).contains("Nennt AB 1184 als ersetzt"));
    }

    @Test
    void neinWirdNichtNochEinmalGefragtUndErsetzteAuchNicht() {
        var alt = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var neu = mitArtikeln(ab(2, "1201", TAG.plusDays(2), "980.00"), ARTIKEL);
        antworten.add(new LieferantDokumentErsetzung(2L, 1L, ErsetzungsEntscheidung.BEIDE_GELTEN, null, false));
        assertThat(fragen(alt, neu)).isEmpty();

        antworten.set(0, new LieferantDokumentErsetzung(2L, 1L, ErsetzungsEntscheidung.NEUE_VERSION, null, true));
        verknuepfe(neu, alt);
        assertThat(fragen(alt, neu)).isEmpty();
    }

    @Test
    void vonHandGeloestesPaarFragtNicht() {
        var alt = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var neu = mitArtikeln(ab(2, "1201", TAG.plusDays(2), "980.00"), ARTIKEL);
        when(sperren.findeZwischen(any())).thenReturn(
                List.of(new LieferantDokumentVerknuepfungSperre(1L, 2L, LocalDateTime.now())));

        assertThat(fragen(alt, neu)).isEmpty();
    }

    @Test
    void gleicheNummerBrauchtKeineFrage() {
        var alt = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var neu = mitArtikeln(ab(2, "1184", TAG.plusDays(2), "980.00"), ARTIKEL);
        verknuepfe(neu, alt);

        assertThat(fragen(alt, neu)).isEmpty();
    }

    /** 1184 → 1201 → 1215: Jede alte wird einmal gefragt, bei der zeitlich nächsten. Artikel laden: eine Abfrage. */
    @Test
    void ketteAusDreiAbs() {
        var erste = mitArtikeln(ab(1, "1184", TAG, "1000.00"), ARTIKEL);
        var zweite = mitArtikeln(ab(2, "1201", TAG.plusDays(2), "980.00"), ARTIKEL);
        var dritte = mitArtikeln(ab(3, "1215", TAG.plusDays(4), "950.00"), ARTIKEL);

        assertThat(fragen(erste, zweite, dritte)).extracting(f -> f.neu().id + "->" + f.alt().id)
                .containsExactlyInAnyOrder("2->1", "3->2");
        verify(artikel, times(1)).positionen(anyCollection());
    }
}
