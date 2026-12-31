package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import java.util.concurrent.CompletableFuture;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ZeileEingabe;
import org.springframework.web.server.ResponseStatusException;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.PositionOhneZeugnis;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnis;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnisse;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import tools.jackson.databind.json.JsonMapper;

/** Vom Sammel-PDF bis zum Projektordner. */
public class ZeugnisProjektAblaufTest extends ZeugnisTestBasis {

    private Long a;
    private Long b;

    @BeforeEach
    void projekte() {
        a = projekt("2026/09/00001");
        b = projekt("2026/09/00002");
    }

    private Long sammelzeugnis() {
        kiAntwortet(ki(kiTeil("1", "Flachstahl", "1"), kiTeil("2-3", "Rundstahl", "2"), kiTeil("4", "Edelstahl", "3")));
        return zeugnis(4, flachstahl(), rundstahl(), edelstahl());
    }

    @Test
    void zielbeispielJedesProjektZeigtNurSeineZeugnisse() {
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl(), edelstahl());
        Long lieferschein = lieferschein("L-1", flachstahl(), rundstahl(), edelstahl());
        verknuepfe(rechnung, lieferschein);
        verknuepfe(sammelzeugnis(), lieferschein);
        bucheNachPositionen(rechnung, a, a, b);

        assertThat(materialien(a)).containsExactly("Flachstahl 50x5 S235JR", "Rundstahl 20 S355J2");
        assertThat(materialien(b)).containsExactly("Edelstahl Rundrohr 42,4x2 1.4301");
        ProjektZeugnisse liste = projektZeugnisse.liste(a, SEITE, ALLES);
        assertThat(liste.offeneVorschlaege()).isZero();
        assertThat(liste.positionenOhneZeugnis()).isZero();
        ProjektZeugnis erstes = liste.zeugnisse().eintraege().getFirst();
        assertThat(erstes.lieferschein().nummer()).isEqualTo("L-1");
        assertThat(erstes.rechnung().nummer()).isEqualTo("R-1");
        assertThat(erstes.werkstoff()).isEqualTo("S235JR");
        assertThat(erstes.art()).isEqualTo("3.1");
        assertThat(erstes.pdfUrl()).isEqualTo("/api/werkstoffzeugnisse/teile/" + erstes.teilId() + "/pdf");
    }

    /** Beleg und Positionen haben die Beträge 777.77, 88.88 und 888.88. */
    @Test
    void keineAntwortEnthaeltPreise() {
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl(), flachstahl());
        Long zeugnis = zeugnis(1, flachstahl());
        verknuepfe(zeugnis, rechnung);
        bucheNachPositionen(rechnung, a, a, a);

        String antworten = JsonMapper.builder().findAndAddModules().build().writeValueAsString(List.of(
                zeige(zeugnis), projektZeugnisse.liste(a, SEITE, ALLES), projektZeugnisse.offen(a, SEITE, ALLES),
                projektZeugnisse.ohneZeugnis(a, SEITE, ALLES),
                entscheiden.positionen(ersteZeile(zeugnis).id(), null, SEITE, ALLES), lager.suche("Flachstahl", a, SEITE, ALLES)));

        assertThat(antworten).contains("Rundstahl 20").doesNotContain("777.77", "88.88")
                .doesNotContainPattern("(?i)\"[a-z]*+(?:preis|betrag|netto|brutto)");
    }

    @Test
    void umbuchenZiehtMitUndSpaetesZeugnisErscheintVonSelbst() {
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl());
        bucheNachPositionen(rechnung, a, b);
        assertThat(materialien(a)).isEmpty();
        assertThat(projektZeugnisse.liste(a, SEITE, ALLES).positionenOhneZeugnis()).isEqualTo(1);

        Long zeugnis = zeugnis(1, flachstahl());
        verknuepfe(zeugnis, rechnung);
        assertThat(materialien(a)).containsExactly("Flachstahl 50x5 S235JR");
        assertThat(projektZeugnisse.liste(a, SEITE, ALLES).positionenOhneZeugnis()).isZero();

        bucheNachPositionen(rechnung, b, b);
        assertThat(materialien(a)).isEmpty();
        assertThat(materialien(b)).containsExactly("Flachstahl 50x5 S235JR");
    }

    @Test
    void nachProzentAufgeteiltZeigtJedesProjektAlleZeugnisse() {
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl(), edelstahl());
        verknuepfe(sammelzeugnis(), rechnung);
        setzeAnteile(rechnung, a, b);

        assertThat(materialien(a)).hasSize(3);
        assertThat(materialien(b)).hasSize(3);
    }

    @Test
    void unsichereZeileZaehltAlsVorschlagUndErscheintNicht() {
        Long rechnung = rechnung("R-1", flachstahl(), flachstahl());
        verknuepfe(zeugnis(1, flachstahl()), rechnung);
        bucheNachPositionen(rechnung, a, b);

        ProjektZeugnisse liste = projektZeugnisse.liste(a, SEITE, ALLES);
        assertThat(liste.zeugnisse().eintraege()).isEmpty();
        assertThat(liste.offeneVorschlaege()).isEqualTo(1);
        assertThat(projektZeugnisse.offen(a, SEITE, ALLES).eintraege()).singleElement()
                .satisfies(v -> assertThat(v.zeile().zuordnung().vorschlaege()).hasSize(2));
    }

    @Test
    void eineRechnungUeberMehrereLieferscheine() {
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl());
        Long l1 = lieferschein("L-1", flachstahl());
        Long l2 = lieferschein("L-2", rundstahl());
        verknuepfe(rechnung, l1);
        verknuepfe(rechnung, l2);
        verknuepfe(zeugnis(1, flachstahl()), l1);
        verknuepfe(zeugnis(1, rundstahl()), l2);
        bucheNachPositionen(rechnung, a, b);

        assertThat(materialien(a)).containsExactly("Flachstahl 50x5 S235JR");
        assertThat(materialien(b)).containsExactly("Rundstahl 20 S355J2");
    }

    @Test
    void einLieferscheinAufMehrerenRechnungen() {
        Long lieferschein = lieferschein("L-1", flachstahl(), rundstahl());
        Long r1 = rechnung("R-1", flachstahl());
        Long r2 = rechnung("R-2", rundstahl());
        verknuepfe(r1, lieferschein);
        verknuepfe(r2, lieferschein);
        verknuepfe(zeugnis(1, flachstahl(), rundstahl()), lieferschein);
        bucheNachPositionen(r1, a);
        bucheNachPositionen(r2, b);

        // Ein Zeugnis für beides gehört zu beiden Projekten, jedes zeigt aber nur sein Material.
        assertThat(materialien(a)).containsExactly("Flachstahl 50x5 S235JR");
        assertThat(materialien(b)).containsExactly("Rundstahl 20 S355J2");
    }

    @Test
    void geteiltePositionZeigtDasZeugnisInBeidenProjektenMitIhremAnteil() {
        Long rechnung = rechnung("R-1", flachstahl());
        teile(rechnung, 0, Map.of(a, "7", b, "3"));

        PositionOhneZeugnis ohne = projektZeugnisse.ohneZeugnis(b, SEITE, ALLES).eintraege().getFirst();
        assertThat(ohne.position().menge()).isEqualByComparingTo("3");

        verknuepfe(zeugnis(1, flachstahl()), rechnung);
        assertThat(materialien(a)).hasSize(1);
        assertThat(materialien(b)).hasSize(1);
        assertThat(projektZeugnisse.ohneZeugnis(b, SEITE, ALLES).eintraege()).isEmpty();
    }

    @Test
    void ausgeblendetesZeugnisErscheintNicht() {
        Long rechnung = rechnung("R-1", flachstahl());
        Long zeugnis = zeugnis(1, flachstahl());
        verknuepfe(zeugnis, rechnung);
        setzeAnteile(rechnung, a);
        lager.fuegeHinzu(b, zeige(zeugnis).teile().getFirst().id(), max);
        aendere(zeugnis, d -> d.setAusgeblendet(true));

        assertThat(materialien(a)).isEmpty();
        assertThat(materialien(b)).isEmpty();
        assertThat(lager.suche("flachstahl", null, SEITE, ALLES).eintraege()).isEmpty();
    }

    @Test
    void lagerwareHinzufuegenUndEntfernen() {
        Long zeugnis = zeugnis(1, mitCharge(flachstahl(), "CH-12345"));
        Long teil = zeige(zeugnis).teile().getFirst().id();
        assertThat(lager.suche("ch-12345 muster", a, SEITE, ALLES).eintraege()).singleElement()
                .satisfies(t -> assertThat(t.schonImProjekt()).isFalse());

        lager.fuegeHinzu(a, teil, max);
        lager.fuegeHinzu(a, teil, max);

        ProjektZeugnis eintrag = projektZeugnisse.liste(a, SEITE, ALLES).zeugnisse().eintraege().getFirst();
        assertThat(eintrag.vonHandHinzugefuegt()).isTrue();
        assertThat(eintrag.hinzugefuegtVon()).isEqualTo("Max Mustermann");
        assertThat(lager.suche("50x5", a, SEITE, ALLES).eintraege().getFirst().schonImProjekt()).isTrue();
        lager.entferne(a, teil);
        assertThat(materialien(a)).isEmpty();
    }

    @Test
    void automatischesLaesstSichNichtEntfernen() {
        Long rechnung = rechnung("R-1", flachstahl());
        Long zeugnis = zeugnis(1, flachstahl());
        verknuepfe(zeugnis, rechnung);
        setzeAnteile(rechnung, a);

        erwarte(HttpStatus.CONFLICT, "Dieses Zeugnis gehört über die Rechnung zum Projekt.",
                () -> lager.entferne(a, zeige(zeugnis).teile().getFirst().id()));
        erwarte(HttpStatus.NOT_FOUND, "Projekt", () -> lager.entferne(a + 999, 1L));
        erwarte(HttpStatus.NOT_FOUND, "Zeugnis", () -> lager.fuegeHinzu(a, 999_999L, max));
    }

    @Test
    void sucheVerlangtGenugZeichenUndMaskiertPlatzhalter() {
        zeugnis(1, flachstahl());
        for (String zuKurz : List.of("", "a", " a ", "a b")) {
            erwarte(HttpStatus.BAD_REQUEST, "2 Zeichen", () -> lager.suche(zuKurz, null, SEITE, ALLES));
        }
        erwarte(HttpStatus.BAD_REQUEST, "200", () -> lager.suche("x".repeat(201), null, SEITE, ALLES));
        assertThat(lager.suche("%%", null, SEITE, ALLES).eintraege()).isEmpty();
        assertThat(lager.suche("' OR '1'='1", null, SEITE, ALLES).eintraege()).isEmpty();
    }

    @Test
    void ohneRechtFehlenLieferscheinUndRechnung() {
        Long rechnung = rechnung("R-1", flachstahl());
        Long lieferschein = lieferschein("L-1", flachstahl());
        verknuepfe(rechnung, lieferschein);
        Long zeugnis = zeugnis(1, flachstahl());
        verknuepfe(zeugnis, lieferschein);
        bucheNachPositionen(rechnung, a);
        ZeugnisSicht sicht = nur(LieferantDokumentTyp.WERKSTOFFZEUGNIS);

        ProjektZeugnis eintrag = projektZeugnisse.liste(a, SEITE, sicht).zeugnisse().eintraege().getFirst();
        assertThat(eintrag.lieferschein()).isNull();
        assertThat(eintrag.rechnung()).isNull();
        ProjektZeugnis treffer = lager.suche("flachstahl", a, SEITE, sicht).eintraege().getFirst().zeugnis();
        assertThat(treffer.lieferschein()).isNull();
        assertThat(treffer.rechnung()).isNull();
        assertThat(ansicht.zeugnis(zeugnis, sicht).teile().getFirst().zeilen().getFirst().zuordnung().positionen())
                .isEmpty();
        assertThat(ansicht.zeugnis(zeugnis, ALLES).teile().getFirst().zeilen().getFirst().zuordnung().positionen())
                .hasSize(2);
        rechnung("R-2", rundstahl());
        assertThat(projektZeugnisse.liste(a, SEITE, sicht).positionenOhneZeugnis()).isNull();
        erwarte(HttpStatus.FORBIDDEN, "Rechnungen", () -> projektZeugnisse.ohneZeugnis(a, SEITE, sicht));
    }

    @Test
    void seitenweise() {
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl(), edelstahl());
        verknuepfe(sammelzeugnis(), rechnung);
        setzeAnteile(rechnung, a);

        var seite = projektZeugnisse.liste(a, SeitenAnfrage.von(1, 2, 100, null), ALLES).zeugnisse();
        assertThat(seite.eintraege()).hasSize(1);
        assertThat(seite.gesamt()).isEqualTo(3);
        assertThat(projektZeugnisse.liste(a, SeitenAnfrage.von(99, 100, 100, null), ALLES).zeugnisse().eintraege())
                .isEmpty();
        erwarte(HttpStatus.NOT_FOUND, "Projekt", () -> projektZeugnisse.liste(a + 999, SEITE, ALLES));
    }

    @Test
    void sicherePositionenZaehlenAuchNebenEinemVorschlag() {
        AusgelesenePosition kurz = mitCharge(ware(null, "Flachstahl 50x5 S235JR L=3000", "3", "S235JR", null, "50x5"),
                "123456");
        AusgelesenePosition lang = mitCharge(ware(null, "Flachstahl 50x5 S235JR L=6000", "6", "S235JR", null, "50x5"),
                "123456");
        Long lieferschein = lieferschein("L-1", kurz, lang);
        Long rechnung = rechnung("R-1", ohneCharge(kurz), ohneCharge(lang), ohneCharge(lang));
        verknuepfe(rechnung, lieferschein);
        verknuepfe(zeugnis(1, mitCharge(flachstahl(), "123456")), lieferschein);
        bucheNachPositionen(rechnung, a, b, b);

        assertThat(materialien(a)).containsExactly("Flachstahl 50x5 S235JR");
        assertThat(projektZeugnisse.liste(a, SEITE, ALLES).positionenOhneZeugnis()).isZero();
        assertThat(projektZeugnisse.liste(a, SEITE, ALLES).offeneVorschlaege()).isZero();
        assertThat(materialien(b)).isEmpty();
        assertThat(projektZeugnisse.liste(b, SEITE, ALLES).positionenOhneZeugnis()).isEqualTo(2);
        assertThat(projektZeugnisse.liste(b, SEITE, ALLES).offeneVorschlaege()).isEqualTo(1);

        bucheNachPositionen(rechnung, a, a, b);
        assertThat(materialien(a)).hasSize(1);
        assertThat(projektZeugnisse.liste(a, SEITE, ALLES).offeneVorschlaege()).isEqualTo(1);
    }

    private static AusgelesenePosition ohneCharge(AusgelesenePosition p) {
        return mitCharge(p, null);
    }

    @Test
    void entscheidungOhneAehnlichePositionWirdBeimProjektDerRechnungOffen() {
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl());
        Long zeugnis = zeugnis(1, flachstahl());
        verknuepfe(zeugnis, rechnung);
        entscheiden.ordneZu(ersteZeile(zeugnis).id(), List.of(positionId(rechnung, 1)), max, ALLES);
        liesNeuAus(rechnung, ware(null, "Schrauben M8", "5", null, null, null), flachstahl());
        bucheNachPositionen(rechnung, a, b);

        for (Long projekt : List.of(a, b)) {
            assertThat(materialien(projekt)).isEmpty();
            assertThat(projektZeugnisse.offen(projekt, SEITE, ALLES).eintraege()).singleElement()
                    .satisfies(o -> assertThat(o.zeile().zuordnung().herkunft()).isEqualTo("HAND"));
        }
    }

    /** Fall A: Das Material im Zeugnis passt zu keiner Position der Belege. */
    @Test
    void zeileOhnePassendePositionBleibtBeiAllenProjektenDerRechnungOffen() {
        Long rechnung = rechnung("R-1", rundstahl(), edelstahl());
        Long zeugnis = zeugnis(1, flachstahl());
        verknuepfe(zeugnis, rechnung);
        bucheNachPositionen(rechnung, a, b);

        for (Long projekt : List.of(a, b)) {
            assertThat(materialien(projekt)).isEmpty();
            erwarteOffen(projekt, "OFFEN");
        }
        entscheiden.ordneZu(ersteZeile(zeugnis).id(), List.of(), max, ALLES);
        for (Long projekt : List.of(a, b)) {
            assertThat(projektZeugnisse.liste(projekt, SEITE, ALLES).offeneVorschlaege()).as("entschieden").isZero();
            assertThat(projektZeugnisse.offen(projekt, SEITE, ALLES).eintraege()).isEmpty();
        }
    }

    /** Fall B: Die Zeile gehört sicher zum Lieferschein, aber auf der Rechnung findet sich nichts dazu. */
    @Test
    void nurAufDemLieferscheinZugeordnetBleibtBeiAllenProjektenDerRechnungOffen() {
        Long lieferschein = lieferschein("L-1", flachstahl());
        Long rechnung = rechnung("R-1", rundstahl(), edelstahl());
        verknuepfe(rechnung, lieferschein);
        verknuepfe(zeugnis(1, flachstahl()), lieferschein);
        bucheNachPositionen(rechnung, a, b);

        for (Long projekt : List.of(a, b)) {
            assertThat(materialien(projekt)).isEmpty();
            erwarteOffen(projekt, "ZUGEORDNET");
            assertThat(projektZeugnisse.offen(projekt, SEITE, ALLES).eintraege().getFirst().zeile().zuordnung()
                    .positionen()).extracting(p -> p.dokumentTyp()).containsExactly(LieferantDokumentTyp.LIEFERSCHEIN);
        }
        Long zeile = projektZeugnisse.offen(a, SEITE, ALLES).eintraege().getFirst().zeile().id();
        entscheiden.ordneZu(zeile, List.of(), max, ALLES);
        for (Long projekt : List.of(a, b)) {
            assertThat(projektZeugnisse.liste(projekt, SEITE, ALLES).offeneVorschlaege()).as("entschieden").isZero();
            assertThat(projektZeugnisse.offen(projekt, SEITE, ALLES).eintraege()).isEmpty();
        }
    }

    @Test
    void nichtGelesenesFehltNichtStillUndNachProzentGibtEsNichtsZuEntscheiden() {
        Long rechnung = rechnung("R-1", rundstahl());
        verknuepfe(zeugnis(1), rechnung);
        bucheNachPositionen(rechnung, a);
        erwarteOffen(a, "OFFEN");

        Long nachProzent = rechnung("R-2", rundstahl());
        verknuepfe(zeugnis(1, flachstahl()), nachProzent);
        setzeAnteile(nachProzent, b);
        assertThat(materialien(b)).hasSize(1);
        assertThat(projektZeugnisse.liste(b, SEITE, ALLES).offeneVorschlaege()).isZero();
    }

    private void erwarteOffen(Long projekt, String stand) {
        assertThat(projektZeugnisse.liste(projekt, SEITE, ALLES).offeneVorschlaege()).isEqualTo(1);
        assertThat(projektZeugnisse.offen(projekt, SEITE, ALLES).eintraege()).singleElement()
                .satisfies(o -> assertThat(o.zeile().zuordnung().stand()).isEqualTo(stand));
    }

    @Test
    void platzhalterStehtNichtNebenEchtemMaterial() {
        Long zeugnis = zeugnis(1);
        entscheiden.ordneZu(ersteZeile(zeugnis).id(), List.of(), max, ALLES);
        Long teil = zeige(zeugnis).teile().getFirst().id();
        lager.fuegeHinzu(a, teil, max);
        assertThat(materialien(a)).containsExactly("Werkstoffzeugnis");
        material.trageEin(teil, new ZeileEingabe("Flachstahl", null, null, null, null, null, null), max);
        assertThat(materialien(a)).containsExactly("Flachstahl");
    }

    /** Während des Wartens auf die Sperre verschwindet der Teil. */
    @Test
    void hinzufuegenZuGeradeGeloeschtemTeil() throws Exception {
        Long zeugnis = zeugnis(1, flachstahl());
        Long teil = zeige(zeugnis).teile().getFirst().id();
        CompletableFuture<Void> hinzu = tx.execute(s -> {
            aufteilungen.sperre(zeugnis);
            CompletableFuture<Void> f = CompletableFuture.runAsync(() -> lager.fuegeHinzu(a, teil, max));
            warte(700);
            em.createNativeQuery("DELETE FROM zeugnis_zeile WHERE teil_id = :id").setParameter("id", teil).executeUpdate();
            em.createNativeQuery("DELETE FROM zeugnis_teil WHERE id = :id").setParameter("id", teil).executeUpdate();
            return f;
        });
        assertThatThrownBy(hinzu::join).cause().isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
