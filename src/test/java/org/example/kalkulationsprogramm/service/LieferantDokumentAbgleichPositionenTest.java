package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.json.JsonMapper;

/** Gespeicherte Positionen zählen im Abgleich, wenn es keine KI-Antwort gibt – gesammelt geladen. */
@ExtendWith(MockitoExtension.class)
class LieferantDokumentAbgleichPositionenTest {

    @Mock private LieferantDokumentPositionRepository positionRepository;
    @Mock private LieferantDokumentRepository dokumentRepository;
    @Mock private LieferantDokumentVerknuepfungSperreRepository sperreRepository;

    private final List<GespeichertePosition> gespeichert = new ArrayList<>();
    private LieferantDokumentAbgleich abgleich;
    private Lieferanten lieferant;

    @BeforeEach
    void setUp() {
        abgleich = new LieferantDokumentAbgleich(JsonMapper.builderWithJackson2Defaults().build(),
                new GespeichertePositionen(positionRepository));
        lieferant = new Lieferanten();
        lieferant.setId(1L);
        lenient().when(positionRepository.findeFuerVergleich(anyCollection())).thenAnswer(aufruf -> {
            Collection<Long> ids = aufruf.getArgument(0);
            return gespeichert.stream().filter(p -> ids.contains(p.geschaeftsdokumentId())).toList();
        });
    }

    private LieferantDokument dokument(long id, LieferantDokumentTyp typ, LocalDate datum) {
        LieferantDokument d = new LieferantDokument();
        d.setId(id);
        d.setTyp(typ);
        d.setLieferant(lieferant);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokument(d);
        gd.setDokumentDatum(datum);
        d.setGeschaeftsdaten(gd);
        return d;
    }

    private void positionen(long id) {
        for (int i = 1; i <= 3; i++) {
            gespeichert.add(new GespeichertePosition(null, id, PositionsArt.WARE, "ART-100" + i, "Flachstahl Muster " + i,
                    BigDecimal.valueOf(i), "Stück", null, null, null));
        }
    }

    @Test
    void positionenOhneKiAntwortErscheinenAlsGrundImVorschlag() {
        LieferantDokument ab = dokument(1, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, LocalDate.of(2026, 7, 1));
        LieferantDokument rechnung = dokument(2, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 7, 10));
        positionen(1);
        positionen(2);

        var einschaetzung = abgleich.schaetzeEin(rechnung, ab, false, null, abgleich.neuerSpeicher());

        assertThat(einschaetzung.gruende()).contains("3 von 3 Positionen gleich", "Gleiche Mengen");
        assertThat(einschaetzung.sicher()).isFalse();
    }

    @Test
    void rechnungWirdNieAlleinUeberBetragUndPositionenVerknuepft() {
        LieferantDokument ab = dokument(1, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, LocalDate.of(2026, 7, 1));
        LieferantDokument rechnung = dokument(2, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 7, 10));
        ab.getGeschaeftsdaten().setBetragNetto(new BigDecimal("500.00"));
        rechnung.getGeschaeftsdaten().setBetragNetto(new BigDecimal("500.00"));
        positionen(1);
        positionen(2);

        var ergebnis = abgleich.findeVorgaenger(rechnung, rechnung.getGeschaeftsdaten(), List.of(ab, rechnung));

        assertThat(ergebnis.sicher()).isEmpty();
        assertThat(ergebnis.hinweis()).isNull();
    }

    @Test
    void lieferscheinFindetSeineAbUeberGespeichertePositionen() {
        LieferantDokument ab = dokument(1, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, LocalDate.of(2026, 7, 1));
        LieferantDokument lieferschein = dokument(2, LieferantDokumentTyp.LIEFERSCHEIN, LocalDate.of(2026, 7, 5));
        positionen(1);
        positionen(2);

        var ergebnis = abgleich.findeVorgaenger(lieferschein, lieferschein.getGeschaeftsdaten(),
                List.of(ab, lieferschein));

        assertThat(ergebnis.hinweis()).isSameAs(ab);
        verify(positionRepository, times(1)).findeFuerVergleich(anyCollection());
    }

    @Test
    void mitKiAntwortZaehltNurDieKiAntwort() {
        LieferantDokument ab = dokument(1, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, LocalDate.of(2026, 7, 1));
        LieferantDokument rechnung = dokument(2, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 7, 10));
        ab.getGeschaeftsdaten().setAiRawJson("{\"artikelPositionen\": []}");
        rechnung.getGeschaeftsdaten().setAiRawJson("{}");
        positionen(1);
        positionen(2);

        var einschaetzung = abgleich.schaetzeEin(rechnung, ab, false, null, abgleich.neuerSpeicher());

        assertThat(einschaetzung.gruende()).noneMatch(g -> g.contains("Position"));
        verify(positionRepository, never()).findeFuerVergleich(anyCollection());
    }

    @Test
    void vieleBelegeBrauchenNurEineAbfrage() {
        List<LieferantDokument> alle = new ArrayList<>();
        LongStream.rangeClosed(1, 60).forEach(id -> {
            alle.add(dokument(id, id % 2 == 0 ? LieferantDokumentTyp.RECHNUNG : LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG,
                    LocalDate.of(2026, 7, 1)));
            positionen(id);
        });
        var rechnungen = alle.stream().filter(d -> d.getTyp() == LieferantDokumentTyp.RECHNUNG).toList();
        var karten = new RechnungsVorschlagService(abgleich, dokumentRepository, sperreRepository,
                org.mockito.Mockito.mock(org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository.class));
        var speicher = karten.neuerSpeicher(alle);

        alle.stream().filter(d -> d.getTyp() == LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG)
                .forEach(ab -> assertThat(karten.bewerte(List.of(ab), rechnungen, alle, speicher)).hasSize(30));
        alle.forEach(d -> abgleich.findeVorgaenger(d, d.getGeschaeftsdaten(), alle, speicher));

        verify(positionRepository, times(1)).findeFuerVergleich(anyCollection());
        verifyNoMoreInteractions(positionRepository);
    }

    @Test
    void kettenSucheLaedtAuchFremdeLieferantenInEinerAbfrage() {
        LieferantDokument ab = dokument(1, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, LocalDate.of(2026, 7, 1));
        LieferantDokument fremd = dokument(2, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 7, 10));
        LieferantDokument eigene = dokument(3, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 7, 11));
        fremd.setLieferant(null);
        positionen(1);
        positionen(2);
        positionen(3);
        var ketten = new KettenVorschlagService(abgleich, dokumentRepository, sperreRepository);

        var vorschlaege = ketten.bewerte(List.of(ab), List.of(fremd, eigene), List.of(ab, eigene),
                ketten.neuerSpeicher());

        assertThat(vorschlaege).allMatch(v -> v.einschaetzung().gruende().contains("3 von 3 Positionen gleich"));
        verify(positionRepository, times(1)).findeFuerVergleich(anyCollection());
    }

    @Test
    void grosseSammlungenWerdenInBloeckenGeladen() {
        List<LieferantDokument> alle = LongStream.rangeClosed(1, GespeichertePositionen.BLOCK + 1L)
                .mapToObj(id -> dokument(id, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 7, 1))).toList();
        Map<Long, List<org.example.kalkulationsprogramm.domain.AusgelesenePosition>> ziel = new java.util.HashMap<>();
        var lader = new GespeichertePositionen(positionRepository);

        lader.ergaenze(alle.stream(), ziel);
        // Belege ohne Positionen sind vermerkt und werden nicht noch einmal gesucht
        lader.ergaenze(alle.stream(), ziel);

        verify(positionRepository).findeFuerVergleich(argThat(ids -> ids.size() == GespeichertePositionen.BLOCK));
        verify(positionRepository).findeFuerVergleich(argThat(ids -> ids.size() == 1));
        verifyNoMoreInteractions(positionRepository);
        assertThat(ziel).hasSize(GespeichertePositionen.BLOCK + 1);
    }
}
