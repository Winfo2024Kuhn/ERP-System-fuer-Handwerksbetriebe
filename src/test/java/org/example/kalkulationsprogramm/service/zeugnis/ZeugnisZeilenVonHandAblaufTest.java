package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.AufteilungEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Teil;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.TeilEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ZeileEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeugnis;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

/** Material von Hand eintragen, ändern und löschen, auch in Zeugnissen, die niemand lesen konnte. */
public class ZeugnisZeilenVonHandAblaufTest extends ZeugnisTestBasis {

    private static final ZeileEingabe FLACH = new ZeileEingabe(" Flachstahl 50x5 ", "S235JR", "CH-1", "50x5", " ",
            new BigDecimal("10"), "Stk");
    private static final ZeileEingabe RUND = new ZeileEingabe("Rundstahl 20", "S355J2", null, "20", null, null, null);

    @Autowired ZeugnisZeilenVonHand material;
    @Autowired ZeugnisPruefbedarf pruefbedarf;

    private Long teil(Long dokument) {
        return zeige(dokument).teile().getFirst().id();
    }

    @Test
    void ersterEintragErsetztDenPlatzhalterUndZaehltAlsHandarbeit() {
        Long id = zeugnis(1);
        Zeugnis vorher = zeige(id);
        assertThat(vorher.stand()).isEqualTo(ZeugnisStand.NICHT_GELESEN);

        Long zeile = material.trageEin(teil(id), FLACH, max);

        Zeugnis z = zeige(id);
        assertThat(z.stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(z.vonHand()).isTrue();
        assertThat(z.bearbeitetVon()).isEqualTo("Max Mustermann");
        assertThat(z.bearbeitetAm()).isNotNull();
        assertThat(z.version()).isEqualTo(vorher.version() + 1);
        assertThat(z.teile()).singleElement().extracting(Teil::bezeichnung).isEqualTo("Flachstahl 50x5");
        assertThat(z.teile().getFirst().zeilen()).singleElement().satisfies(e -> {
            assertThat(e.id()).isEqualTo(zeile);
            assertThat(e.vonHand()).isTrue();
            assertThat(e.bezeichnung()).isEqualTo("Flachstahl 50x5");
            assertThat(e.artikelnummer()).isNull();
            assertThat(e.menge()).isEqualByComparingTo("10");
        });
    }

    @Test
    void erneutesLesenUeberschreibtNichts() {
        Long id = zeugnis(3);
        material.trageEin(teil(id), FLACH, max);
        Zeugnis vorher = zeige(id);
        kiAntwortet(ki(kiTeil("1", "Alles", ""), kiTeil("2-3", "Rest", "")));
        liesNeuAus(id, edelstahl());
        tx.executeWithoutResult(s -> positionen.meldeAuslesenGescheitert(id));
        assertThat(zeige(id)).usingRecursiveComparison().isEqualTo(vorher);
    }

    @Test
    void danachGreiftDieAutomatischeZuordnung() {
        Long schein = lieferschein("LS-1", mitCharge(flachstahl(), "CH-1"), rundstahl());
        Long id = zeugnis(1);
        verknuepfe(id, schein);
        Long zeile = material.trageEin(teil(id), FLACH, max);
        assertThat(ansicht.zeile(zeile, ALLES).zuordnung().stand()).isEqualTo("ZUGEORDNET");
        assertThat(ansicht.zeile(zeile, ALLES).zuordnung().herkunft()).isEqualTo("AUTOMATISCH");

        material.aendere(zeile, RUND, max);
        assertThat(ansicht.zeile(zeile, ALLES).zuordnung().positionen())
                .allSatisfy(p -> assertThat(p.bezeichnung()).startsWith("Rundstahl"));
    }

    @Test
    void aendernUndLoeschen() {
        Long id = zeugnis(1);
        Long erste = material.trageEin(teil(id), FLACH, max);
        Long zweite = material.trageEin(teil(id), RUND, max);
        assertThat(zeige(id).teile().getFirst().bezeichnung()).isEqualTo("Werkstoffzeugnis");
        long version = zeige(id).version();

        material.aendere(erste, RUND, max);
        assertThat(zeige(id).version()).isEqualTo(version + 1);
        assertThat(ansicht.zeile(erste, ALLES).werkstoff()).isEqualTo("S355J2");

        material.loesche(erste, max);
        assertThat(zeige(id).version()).isEqualTo(version + 2);
        assertThat(zeige(id).teile().getFirst().zeilen()).extracting(Zeile::id).containsExactly(zweite);

        material.loesche(zweite, max);
        assertThat(zeige(id).teile().getFirst().zeilen()).as("ohne Material bleibt eine Zeile zum Zuordnen")
                .singleElement().satisfies(z -> {
                    assertThat(z.vonHand()).isFalse();
                    assertThat(z.bezeichnung()).isEqualTo("Werkstoffzeugnis");
                });
        assertThat(zeige(id).vonHand()).isTrue();
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(pruefbedarf.offene(1000).getContent()).as("keine neue Meldung")
                .noneMatch(o -> o.dokumentId().equals(id));
        erwarte(HttpStatus.NOT_FOUND, "Zeile gibt es nicht", () -> material.loesche(zweite, max));
        erwarte(HttpStatus.NOT_FOUND, "Zeile gibt es nicht", () -> material.aendere(999_999L, RUND, max));
        erwarte(HttpStatus.NOT_FOUND, "Zeugnis gibt es nicht", () -> material.trageEin(999_999L, RUND, max));
    }

    @Test
    void gelesenesLaesstSichNichtAendern() {
        Long id = zeugnis(1, flachstahl());
        Zeugnis vorher = zeige(id);
        Long gelesen = ersteZeile(id).id();
        assertThat(ersteZeile(id).vonHand()).isFalse();
        String satz = "Diese Angaben stammen aus dem Zeugnis und lassen sich nicht ändern.";
        erwarte(HttpStatus.CONFLICT, satz, () -> material.aendere(gelesen, RUND, max));
        erwarte(HttpStatus.CONFLICT, satz, () -> material.loesche(gelesen, max));
        assertThat(zeige(id)).usingRecursiveComparison().isEqualTo(vorher);

        material.trageEin(teil(id), RUND, max);
        assertThat(zeige(id).teile().getFirst().zeilen()).extracting(Zeile::vonHand).containsExactly(false, true);
    }

    @Test
    void waehrendDesLesensGesperrt() {
        Long id = zeugnis(1);
        Long zeile = material.trageEin(teil(id), FLACH, max);
        Long teil = teil(id);
        tx.executeWithoutResult(s -> {
            ZeugnisAufteilung a = em.find(ZeugnisAufteilung.class, id);
            a.setStand(ZeugnisStand.WIRD_GELESEN);
            a.setLaufSeit(LocalDateTime.now());
        });
        erwarte(HttpStatus.CONFLICT, "gerade gelesen", () -> material.trageEin(teil, RUND, max));
        erwarte(HttpStatus.CONFLICT, "gerade gelesen", () -> material.aendere(zeile, RUND, max));
        erwarte(HttpStatus.CONFLICT, "gerade gelesen", () -> material.loesche(zeile, max));
    }

    @Test
    void altesZeugnisNimmtMaterialAn() {
        Long id = zeugnis(3);
        istAlt(id);
        material.trageEin(teil(id), FLACH, max);
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(ersteZeile(id).vonHand()).isTrue();
    }

    @Test
    void platzhalterMitEntscheidungBleibt() {
        Long id = zeugnis(1);
        entscheiden.ordneZu(ersteZeile(id).id(), List.of(), max, ALLES);
        material.trageEin(teil(id), FLACH, max);
        assertThat(zeige(id).teile().getFirst().zeilen()).extracting(Zeile::bezeichnung)
                .containsExactly("Werkstoffzeugnis", "Flachstahl 50x5");
    }

    @Test
    void aufgeteiltesBehaeltSeinenStandUndWandertBeimAufteilenMit() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        Zeugnis geteilt = teileVonHand(id, "1", "2");
        Long zeile = material.trageEin(geteilt.teile().getFirst().id(), RUND, max);
        assertThat(zeige(id).stand()).as("Seite 3 bleibt offen").isEqualTo(ZeugnisStand.PRUEFEN);
        assertThat(zeige(id).teile().getFirst().bezeichnung()).isEqualTo("Flachstahl 50x5 S235JR");

        List<Long> alle = zeige(id).teile().stream().flatMap(t -> t.zeilen().stream()).map(Zeile::id).toList();
        aufteilen.speichere(id, new AufteilungEingabe(zeige(id).version(),
                List.of(new TeilEingabe(geteilt.teile().get(1).id(), "1-3", "Alles", null, alle))), max);
        assertThat(ansicht.zeile(zeile, ALLES).vonHand()).isTrue();
        material.trageEin(teil(id), RUND, max);
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(zeige(id).teile().getFirst().bezeichnung()).as("eigener Name bleibt").isEqualTo("Alles");
    }

    @Test
    void hoechstensDreihundertZeilen() {
        Long id = zeugnis(1, IntStream.range(0, 299).mapToObj(i -> ware("A-" + i, "Blech " + i, "1", null, null, null))
                .toArray(org.example.kalkulationsprogramm.domain.AusgelesenePosition[]::new));
        Long teil = teil(id);
        material.trageEin(teil, FLACH, max);
        assertThatThrownBy(() -> material.trageEin(teil, RUND, max)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageContaining("300");
    }
}
