package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.AufteilungEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Teil;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.TeilEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeugnis;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;
import org.assertj.core.api.Assertions;
import org.springframework.http.HttpStatus;

/** Aufteilen durch die KI und von Hand, auch bei erneutem Auslesen und gleichzeitigen Läufen. */
public class ZeugnisAufteilungAblaufTest extends ZeugnisTestBasis {

    private static final String ZWEI = ki(kiTeil("1", "Flachstahl", "1"), kiTeil("2-3", "Rundstahl", "2"));

    @Test
    void kiTeiltNeuesZeugnisAuf() {
        kiAntwortet(ZWEI);
        Zeugnis z = zeige(zeugnis(3, flachstahl(), rundstahl()));

        assertThat(z.stand()).isEqualTo(ZeugnisStand.AUFGETEILT);
        assertThat(z.seitenGesamt()).isEqualTo(3);
        assertThat(z.vonHand()).isFalse();
        assertThat(z.offeneSeiten()).isEmpty();
        assertThat(z.teile()).extracting(Teil::seiten).containsExactly("1", "2-3");
        assertThat(z.teile().get(1).zeilen()).extracting(Zeile::bezeichnung).containsExactly("Rundstahl 20 S355J2");
    }

    @Test
    void altesZeugnisBleibtImmerGanz() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        istAlt(id);
        kiAntwortet(ZWEI);
        liesNeuAus(id, flachstahl(), rundstahl());

        Zeugnis z = zeige(id);
        verify(kiAufruf, never()).rufKiMitPrompt(any(), anyString(), anyString());
        assertThat(z.stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(z.aufteilbar()).isFalse();
        assertThat(z.nichtAufteilbarGrund()).isNull();
        assertThat(z.teile()).singleElement().satisfies(t -> assertThat(t.zeilen()).hasSize(2));
        erwarte(HttpStatus.CONFLICT, "schon vor der Aufteilung da", () -> teileVonHand(id, "1", "2-3"));
    }

    @Test
    void eineSeiteOderZuVieleSeitenBleibtGanz() {
        kiAntwortet(ZWEI);
        assertThat(zeige(zeugnis(1, flachstahl())).stand()).isEqualTo(ZeugnisStand.GANZ);
        Zeugnis gross = zeige(zeugnis(61, flachstahl()));
        assertThat(gross.stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(gross.aufteilbar()).isFalse();
        verify(kiAufruf, never()).rufKiMitPrompt(any(), anyString(), anyString());
    }

    @Test
    void unbrauchbareAntwortVerliertNichts() {
        for (String antwort : new String[] {null, "kein json", "[]", ki(), ki(kiTeil("9", "Flachstahl", "1")),
                ki(kiTeil("1 OR 1=1", "Flachstahl", "1"))}) {
            kiAntwortet(antwort);
            Zeugnis z = zeige(zeugnis(3, flachstahl(), rundstahl()));
            assertThat(z.stand()).as(String.valueOf(antwort)).isEqualTo(ZeugnisStand.NICHT_GELESEN);
            assertThat(z.teile()).singleElement().satisfies(t -> assertThat(t.zeilen()).hasSize(2));
            assertThat(z.aufteilbar()).isTrue();
        }
    }

    @Test
    void fehlerDerKiLaesstDasDokumentGanz() {
        kiAntwortet(ZWEI);
        doAnswer(a -> { throw new IllegalStateException("aus"); }).when(kiAufruf)
                .rufKiMitPrompt(any(), anyString(), anyString());
        assertThat(zeige(zeugnis(3, flachstahl())).stand()).isEqualTo(ZeugnisStand.NICHT_GELESEN);
    }

    @Test
    void offeneSeitenDoppelteSeitenUndFehlendeZeilenSindZuPruefen() {
        kiAntwortet(ki(kiTeil("1", "Flachstahl", "1"), kiTeil("2", "Rundstahl", "2")));
        Zeugnis offen = zeige(zeugnis(4, flachstahl(), rundstahl()));
        assertThat(offen.stand()).isEqualTo(ZeugnisStand.PRUEFEN);
        assertThat(offen.offeneSeiten()).containsExactly(3, 4);

        kiAntwortet(ki(kiTeil("1-2", "Flachstahl", "1"), kiTeil("2-3", "Rundstahl", "2")));
        assertThat(zeige(zeugnis(3, flachstahl(), rundstahl())).stand()).isEqualTo(ZeugnisStand.PRUEFEN);

        kiAntwortet(ki(kiTeil("1", "Flachstahl", "1"), kiTeil("2", "Rundstahl", "2")));
        Zeugnis fehlt = zeige(zeugnis(2, flachstahl(), rundstahl(), edelstahl()));
        assertThat(fehlt.stand()).isEqualTo(ZeugnisStand.PRUEFEN);
        assertThat(fehlt.teile().stream().flatMap(t -> t.zeilen().stream())).hasSize(3);
    }

    @Test
    void zeugnisOhneAusgeleseneZeilenLaesstSichTrotzdemZuordnen() {
        assertThat(zeige(zeugnis(1)).teile().getFirst().zeilen()).hasSize(1);
        kiAntwortet(ki("{\"seiten\":\"1\",\"bezeichnung\":\"Flachstahl\",\"werkstoff\":\"S235JR\",\"charge\":\"CH-12345\","
                + "\"abmessung\":\"50x5\",\"zeilen\":[]}", kiTeil("2", "Rundstahl", "")));
        Zeugnis z = zeige(zeugnis(2));
        assertThat(z.teile()).allSatisfy(t -> assertThat(t.zeilen()).hasSize(1));
        assertThat(z.teile().getFirst().zeilen().getFirst().charge()).isEqualTo("CH-12345");
    }

    @Test
    void erneutesAuslesenErsetztDieAutomatischeAufteilungOhneDoppel() {
        kiAntwortet(ZWEI);
        Long id = zeugnis(3, flachstahl(), rundstahl());
        List<Long> zeilen = zeilenIds(id);
        liesNeuAus(id, flachstahl(), rundstahl());

        assertThat(zeige(id).teile()).hasSize(2);
        assertThat(zeilenIds(id)).isEqualTo(zeilen);
        verify(kiAufruf, times(2)).rufKiMitPrompt(any(), anyString(), anyString());

        kiAntwortet(null);
        liesNeuAus(id, flachstahl(), rundstahl());
        assertThat(zeige(id).teile()).as("bisherige Teile bleiben").hasSize(2);
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.PRUEFEN);
    }

    @Test
    void handaufteilungUeberlebtErneutesAuslesen() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        Zeugnis vonHand = teileVonHand(id, "1", "2-3");
        assertThat(vonHand.stand()).isEqualTo(ZeugnisStand.AUFGETEILT);
        assertThat(vonHand.vonHand()).isTrue();
        assertThat(vonHand.bearbeitetVon()).isEqualTo("Max Mustermann");

        kiAntwortet(ki(kiTeil("1-3", "Alles", "1")));
        liesNeuAus(id, edelstahl());

        assertThat(zeige(id)).usingRecursiveComparison().isEqualTo(vonHand);
        verify(kiAufruf, never()).rufKiMitPrompt(any(), anyString(), anyString());
    }

    @Test
    void speichernWaehrendDesLesensUndUeberholterLauf() {
        Long[] id = new Long[1];
        id[0] = zeugnis(3, flachstahl(), rundstahl());
        long alteVersion = zeige(id[0]).version();
        kiAntwortet(ZWEI);
        doAnswer(a -> {
            Zeugnis z = zeige(id[0]);
            assertThat(z.stand()).isEqualTo(ZeugnisStand.WIRD_GELESEN);
            assertThat(z.aufteilbar()).isFalse();
            erwarte(HttpStatus.CONFLICT, "gerade gelesen", () -> teileVonHand(id[0], "1", "2-3"));
            return ZWEI;
        }).when(kiAufruf).rufKiMitPrompt(any(), anyString(), anyString());
        liesNeuAus(id[0], flachstahl(), rundstahl());
        assertThat(zeige(id[0]).teile()).hasSize(2);

        // Ein älterer Lauf kommt erst jetzt dran: Er liest nicht und ändert nichts.
        Zeugnis vorher = zeige(id[0]);
        lesen.lies(id[0], alteVersion);
        assertThat(zeige(id[0])).usingRecursiveComparison().isEqualTo(vorher);
        verify(kiAufruf, times(1)).rufKiMitPrompt(any(), anyString(), anyString());
    }

    @Test
    void laeuftSchonEinNeuererLaufDarfDerAlteNichtSpeichern() {
        kiAntwortet(null);
        Long id = zeugnis(3, flachstahl(), rundstahl());
        long alt = zeige(id).version();
        tx.executeWithoutResult(s -> {
            ZeugnisAufteilung a = em.find(ZeugnisAufteilung.class, id);
            a.setStand(ZeugnisStand.WIRD_GELESEN);
            a.setLaufSeit(LocalDateTime.now());
            a.erhoeheVersion();
        });
        kiAntwortet(ZWEI);
        lesen.lies(id, alt);
        assertThat(zeige(id).teile()).hasSize(1);
        lesen.lies(id, alt + 1);
        assertThat(zeige(id).teile()).hasSize(2);
    }

    @Test
    void zweiGleichzeitigeLaeufeErgebenKeineDoppel() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        kiAntwortet(ZWEI);
        int[] aufrufe = {0};
        doAnswer(a -> {
            if (aufrufe[0]++ == 0) {
                liesNeuAus(id, flachstahl(), rundstahl());
            }
            return ZWEI;
        }).when(kiAufruf).rufKiMitPrompt(any(), anyString(), anyString());
        liesNeuAus(id, flachstahl(), rundstahl());

        assertThat(aufrufe[0]).isEqualTo(2);
        assertThat(zeige(id).teile()).hasSize(2);
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.AUFGETEILT);
    }

    @Test
    void abgebrochenerLaufBleibtNichtHaengen() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        tx.executeWithoutResult(s -> {
            ZeugnisAufteilung a = em.find(ZeugnisAufteilung.class, id);
            a.setStand(ZeugnisStand.WIRD_GELESEN);
            a.setLaufSeit(LocalDateTime.now().minusHours(1));
        });
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.NICHT_GELESEN);
        assertThat(teileVonHand(id, "1", "2-3").stand()).isEqualTo(ZeugnisStand.AUFGETEILT);
    }

    @Test
    void gespeicherteAufteilungWirdStrengGeprueft() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        Zeugnis z = zeige(id);
        Teil t = z.teile().getFirst();
        List<Long> alle = t.zeilen().stream().map(Zeile::id).toList();
        TeilEingabe gut = new TeilEingabe(t.id(), "1-3", "Alles", null, alle);

        ungueltig(id, z.version(), new TeilEingabe(t.id(), " ", "Alles", null, alle));
        ungueltig(id, z.version(), new TeilEingabe(t.id(), null, "Alles", null, alle));
        ungueltig(id, z.version(), new TeilEingabe(t.id(), "1-4", "Alles", null, alle));
        ungueltig(id, z.version(), new TeilEingabe(t.id(), "1", " ", null, alle));
        ungueltig(id, z.version(), new TeilEingabe(t.id() + 999, "1", "Alles", null, alle));
        ungueltig(id, z.version(), new TeilEingabe(t.id(), "1", "Alles", null, alle.subList(0, 1)));
        ungueltig(id, z.version(), gut, new TeilEingabe(null, "1", "Doppelt", null, alle.subList(0, 1)));
        ungueltig(id, z.version(), gut, new TeilEingabe(t.id(), "1", "Teil doppelt", null, List.of()));
        erwarte(HttpStatus.CONFLICT, "inzwischen", () -> aufteilen.speichere(id,
                new AufteilungEingabe(z.version() - 1, List.of(gut)), max));
        assertThat(zeige(id)).usingRecursiveComparison().isEqualTo(z);

        aufteilen.speichere(id, new AufteilungEingabe(z.version(), List.of(gut)), max);
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(zeige(id).teile().getFirst().seiten()).isNull();
    }

    /** Jede Seite einzeln genannt braucht bei 60 Seiten 170 Zeichen; 200 sind erlaubt. */
    @Test
    void langeSeitenangabeBisZweihundertZeichen() {
        Long id = zeugnis(60, flachstahl());
        Zeugnis z = zeige(id);
        String einzeln = java.util.stream.IntStream.rangeClosed(1, 60).mapToObj(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
        String ungerade = java.util.stream.IntStream.iterate(1, i -> i < 60, i -> i + 2).mapToObj(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
        Teil t = z.teile().getFirst();
        ungueltig(id, z.version(), eingabe(t, " ".repeat(201 - einzeln.length()) + einzeln));
        aufteilen.speichere(id, new AufteilungEingabe(z.version(),
                List.of(eingabe(t, " ".repeat(200 - einzeln.length()) + einzeln))), max);
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.GANZ);
        aufteilen.speichere(id, new AufteilungEingabe(z.version() + 1, List.of(eingabe(t, ungerade))), max);
        assertThat(zeige(id).teile().getFirst().seiten()).isEqualTo(ungerade);
    }

    private void ungueltig(Long id, long version, TeilEingabe... teile) {
        Assertions.assertThatThrownBy(() -> aufteilen.speichere(id, new AufteilungEingabe(version, List.of(teile)), max))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    void neuerTeilOhneZeileBekommtEineUndOffeneSeitenBleibenSichtbar() {
        Long id = zeugnis(4, flachstahl());
        Zeugnis z = zeige(id);
        List<TeilEingabe> teile = new ArrayList<>(List.of(eingabe(z.teile().getFirst(), "1")));
        teile.add(new TeilEingabe(null, "2,4", "Rohr", "2.2", List.of()));
        aufteilen.speichere(id, new AufteilungEingabe(z.version(), teile), max);

        Zeugnis neu = zeige(id);
        assertThat(neu.stand()).isEqualTo(ZeugnisStand.PRUEFEN);
        assertThat(neu.offeneSeiten()).containsExactly(3);
        assertThat(neu.teile().get(1).zeilen()).extracting(Zeile::bezeichnung).containsExactly("Rohr");
    }

    @Test
    void lagerVerknuepfungGehtBeimAufteilenNichtVerloren() {
        Long projekt = projekt("2026/09/00001");
        Long id = zeugnis(3, flachstahl(), rundstahl());
        lager.fuegeHinzu(projekt, zeige(id).teile().getFirst().id(), max);

        teileVonHand(id, "1", "2-3");
        assertThat(materialien(projekt)).hasSize(2);

        Zeugnis geteilt = zeige(id);
        List<Long> zeilen = zeilenIds(id);
        aufteilen.speichere(id, new AufteilungEingabe(geteilt.version(),
                List.of(new TeilEingabe(geteilt.teile().get(1).id(), "1-3", "Alles", null, zeilen))), max);
        assertThat(materialien(projekt)).hasSize(1);
    }

    @Test
    void keinWerkstoffzeugnis() {
        erwarte(HttpStatus.NOT_FOUND, "Zeugnis", () -> zeige(rechnung("R-1", flachstahl())));
        erwarte(HttpStatus.NOT_FOUND, "Zeugnis", () -> zeige(999_999L));
    }

    private List<Long> zeilenIds(Long id) {
        return zeige(id).teile().stream().flatMap(t -> t.zeilen().stream()).map(Zeile::id).toList();
    }

    @Test
    void artVonHandUmgestelltTeiltAuchAuf() {
        kiAntwortet(ZWEI);
        Long id = dokument(LieferantDokumentTyp.SONSTIG, "X-1");
        legeAb(id, ".pdf", TestPdfs.mitSeiten(3));
        aendere(id, d -> d.setTyp(LieferantDokumentTyp.WERKSTOFFZEUGNIS));
        verify(kiAufruf, times(1)).rufKiMitPrompt(any(), anyString(), anyString());
        assertThat(zeige(id).teile()).extracting(Teil::seiten).containsExactly("1", "2-3");

        aendere(id, d -> d.setOriginalDateiname("neu.pdf"));
        verify(kiAufruf, times(1)).rufKiMitPrompt(any(), anyString(), anyString());

        Long alt = dokument(LieferantDokumentTyp.SONSTIG, "X-2");
        legeAb(alt, ".pdf", TestPdfs.mitSeiten(3));
        istAlt(alt);
        aendere(alt, d -> d.setTyp(LieferantDokumentTyp.WERKSTOFFZEUGNIS));
        assertThat(zeige(alt).stand()).isEqualTo(ZeugnisStand.GANZ);
        verify(kiAufruf, times(1)).rufKiMitPrompt(any(), anyString(), anyString());
    }

    @Test
    void ausgelesenOhnePositionenTeiltAuchAuf() {
        Long id = zeugnis(3);
        kiAntwortet(ZWEI);
        tx.executeWithoutResult(s -> positionen.ersetzePositionen(
                em.find(LieferantDokument.class, id).getGeschaeftsdaten(), LieferantDokumentTyp.WERKSTOFFZEUGNIS, null));
        assertThat(zeige(id).teile()).extracting(Teil::seiten).containsExactly("1", "2-3");
    }
}
