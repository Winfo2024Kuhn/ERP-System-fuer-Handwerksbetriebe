package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.AufteilungRequest;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.PositionsZiel;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.Teilmenge;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService.Anteil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** Was von einer Aufteilung nach Positionen übrig ist, wenn der Beleg neu ausgelesen wird (Issue #660). */
@Import(LieferantDokumentZuordnungService.class)
public class AufteilungNachAuslesenTest extends ZeugnisTestBasis {

    private static final String NEU_GELESEN = "Die Rechnung wurde neu ausgelesen";

    private static final AusgelesenePosition FLACH = zeile("Flachstahl 50x5 S235JR", "S235JR", "50x5", "5", "100.00");
    private static final AusgelesenePosition RUND = zeile("Rundstahl 20 S355J2", "S355J2", "20", "6", "60.00");
    private static final AusgelesenePosition EDEL = zeile("Edelstahl Rundrohr 42,4x2 1.4301", "1.4301", "42,4x2",
            "10", "200.00");
    private static final AusgelesenePosition FRACHT = fracht("36.00");

    @Autowired LieferantDokumentZuordnungService zuordnung;

    private Long a;
    private Long b;

    @BeforeEach
    void projekte() {
        a = projekt("2026/09/00001");
        b = projekt("2026/09/00002");
    }

    private static AusgelesenePosition zeile(String text, String werkstoff, String abmessung, String menge,
            String preis) {
        return new AusgelesenePosition(PositionsArt.WARE, null, text, menge == null ? null : new BigDecimal(menge),
                "Stk", new BigDecimal("1.00"), "Stk", preis == null ? null : new BigDecimal(preis), werkstoff, null,
                abmessung);
    }

    private static AusgelesenePosition fracht(String preis, String... gehoertZu) {
        return new AusgelesenePosition(PositionsArt.NEBENKOSTEN, null, "Fracht", null, null, null, null,
                new BigDecimal(preis), null, null, null, null, List.of(gehoertZu));
    }

    /** Flach- und Rundstahl an A, vom Edelstahl 6 an A und 4 an B, Fracht auf alle. */
    private Long aufgeteilteRechnung() {
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "396.00", "471.24", FLACH, RUND, EDEL, FRACHT);
        speichere(id, ziel(id, 0, a), ziel(id, 1, a), geteilt(id, 2, "6", "4"));
        return id;
    }

    private Long beleg(LieferantDokumentTyp typ, String netto, String brutto, AusgelesenePosition... zeilen) {
        Long id = dokument(typ, "R-660", zeilen);
        setzeBetrag(id, netto, brutto);
        return id;
    }

    private void setzeBetrag(Long id, String netto, String brutto) {
        aendere(id, d -> {
            d.getGeschaeftsdaten().setBetragNetto(new BigDecimal(netto));
            d.getGeschaeftsdaten().setBetragBrutto(new BigDecimal(brutto));
        });
    }

    private PositionsZiel ziel(Long beleg, int index, Long projekt) {
        return new PositionsZiel(positionId(beleg, index), projekt, null, null);
    }

    private PositionsZiel geteilt(Long beleg, int index, String fuerA, String fuerB) {
        return new PositionsZiel(positionId(beleg, index), null, null, null, List.of(
                new Teilmenge(a, null, new BigDecimal(fuerA)), new Teilmenge(b, null, new BigDecimal(fuerB))));
    }

    private void speichere(Long beleg, PositionsZiel... ziele) {
        zuordnung.speichereNachPositionen(beleg, new AufteilungRequest(List.of(ziele), null), null);
    }

    /** Je Position ihre Ziele, z. B. „A 6.000, B 4.000“; leer = ohne Ziel. */
    private List<String> ziele(Long beleg) {
        return tx.execute(s -> positionenVon(beleg).stream().map(p -> String.join(", ", p.zielanteile().stream()
                .map(z -> (z.projektId().equals(a) ? "A " : "B ") + (z.menge() == null ? "-"
                        : z.menge().stripTrailingZeros().toPlainString())).sorted().toList())).toList());
    }

    private Map<String, BigDecimal> anteile(Long beleg) {
        Map<String, BigDecimal> summen = new TreeMap<>();
        tx.executeWithoutResult(s -> em.createQuery("SELECT x.projekt.id, x.berechneterBetrag FROM "
                + "LieferantDokumentProjektAnteil x WHERE x.dokument.id = :id", Object[].class)
                .setParameter("id", beleg).getResultList()
                .forEach(z -> summen.put(z[0].equals(a) ? "A" : "B", (BigDecimal) z[1])));
        return summen;
    }

    private LocalDateTime pruefenSeit(Long beleg) {
        return tx.execute(s -> em.find(LieferantGeschaeftsdokument.class, beleg).getAufteilungPruefenSeit());
    }

    private String hinweis(Long beleg) {
        return zuordnung.positionsUebersicht(beleg).neuAufteilenHinweis();
    }

    private void erwarteAllesBehalten(Long beleg, String... ziele) {
        assertThat(ziele(beleg)).containsExactly(ziele);
        assertThat(pruefenSeit(beleg)).isNull();
        assertThat(hinweis(beleg)).isNull();
    }

    private void erwarteOhneZiel(Long beleg, int anzahl) {
        assertThat(pruefenSeit(beleg)).isNotNull();
        assertThat(hinweis(beleg)).isEqualTo(NEU_GELESEN + (anzahl == 1
                ? ". Eine Position ließ sich nicht sicher wiedererkennen. Ordne sie neu zu und speichere."
                : ". " + anzahl + " Positionen ließen sich nicht sicher wiedererkennen. Ordne sie neu zu und speichere."));
    }

    // ------------------------------------------------------------ alles wiedererkannt

    @Test
    void gleicheRechnungBehaeltZieleTeilmengenBetraegeUndZeugnisse() {
        Long id = aufgeteilteRechnung();
        kiAntwortet(ki(kiTeil("1", "Flachstahl", "1"), kiTeil("2", "Edelstahl", "2")));
        verknuepfe(zeugnis(2, flachstahl(), edelstahl()), id);
        Map<String, BigDecimal> vorher = anteile(id);
        List<String> zeugnisseVonB = materialien(b);
        assertThat(zeugnisseVonB).containsExactly("Edelstahl Rundrohr 42,4x2 1.4301");

        liesNeuAus(id, FLACH, RUND, EDEL, FRACHT);

        erwarteAllesBehalten(id, "A 5", "A 6", "A 6, B 4", "");
        assertThat(anteile(id)).isEqualTo(vorher);
        assertThat(materialien(b)).isEqualTo(zeugnisseVonB);
        assertThat(materialien(a)).hasSize(2);
        assertThat(projektZeugnisse.liste(b, SEITE, ALLES).offeneVorschlaege()).isZero();
    }

    @Test
    void andereReihenfolgeUndKostenzeileDavor() {
        Long id = aufgeteilteRechnung();
        liesNeuAus(id, FRACHT, EDEL, FLACH, RUND);
        erwarteAllesBehalten(id, "", "A 6, B 4", "A 5", "A 6");
    }

    @Test
    void textAndersGelesenAberEindeutig() {
        Long id = aufgeteilteRechnung();
        liesNeuAus(id, FLACH, RUND, zeile("Edelstahl-Rundrohr 42,4 x 2 mm, 1.4301", "1.4301", "42,4x2", "10", "200.00"),
                FRACHT);
        erwarteAllesBehalten(id, "A 5", "A 6", "A 6, B 4", "");
    }

    @Test
    void zweiGleicheZeilenMitVerschiedenenProjektenNachRang() {
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "200.01", "238.01", FLACH, FLACH);
        speichere(id, ziel(id, 0, a), ziel(id, 1, b));

        liesNeuAus(id, FLACH, FLACH);
        erwarteAllesBehalten(id, "A 5", "B 5");

        liesNeuAus(id, FLACH, FLACH, FLACH);
        assertThat(ziele(id)).containsExactly("", "", "");
        erwarteOhneZiel(id, 3);
    }

    @Test
    void ausZweiGleichenZeilenWirdEine() {
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "200.00", "238.00", FLACH, FLACH);
        speichere(id, ziel(id, 0, a), ziel(id, 1, a));
        liesNeuAus(id, FLACH);
        assertThat(ziele(id)).containsExactly("");
        erwarteOhneZiel(id, 1);
    }

    /** Die Reihenfolge entscheidet, wer den Rundungscent bekommt; das ist kein geänderter Betrag. */
    @Test
    void rundungscentBeiAndererReihenfolgeIstKeinHinweis() {
        AusgelesenePosition rundGleichTeuer = zeile("Rundstahl 20 S355J2", "S355J2", "20", "6", "100.00");
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "200.00", "238.01", FLACH, rundGleichTeuer);
        speichere(id, ziel(id, 0, a), ziel(id, 1, b));
        liesNeuAus(id, rundGleichTeuer, FLACH);
        erwarteAllesBehalten(id, "B 6", "A 5");

        Long geteilt = beleg(LieferantDokumentTyp.RECHNUNG, "200.00", "238.01", EDEL);
        speichere(geteilt, geteilt(geteilt, 0, "5", "5"));
        for (int i = 0; i < 5; i++) {
            liesNeuAus(geteilt, EDEL);
            erwarteAllesBehalten(geteilt, "A 5, B 5");
        }
    }

    @Test
    void gutschriftMitMinusBehaeltAlles() {
        AusgelesenePosition zurueck = zeile("Flachstahl 50x5 S235JR", "S235JR", "50x5", "-5", "-100.00");
        Long id = beleg(LieferantDokumentTyp.GUTSCHRIFT, "-100.00", "-119.00", zurueck);
        speichere(id, geteilt(id, 0, "2", "3"));
        liesNeuAus(id, zurueck);
        erwarteAllesBehalten(id, "A 2, B 3");

        liesNeuAus(id);
        assertThat(hinweis(id)).startsWith("Die Gutschrift wurde neu ausgelesen, dabei kamen keine Positionen heraus.");
    }

    // ------------------------------------------------------------ nicht sicher

    @Test
    void neueZeileOhneZielWirdGemeldetDerRestBleibt() {
        Long id = aufgeteilteRechnung();
        liesNeuAus(id, zeile("Quadratrohr 40x40x3 S235JRH", "S235JRH", "40x40x3", "2", "50.00"), FLACH, RUND, EDEL,
                FRACHT);
        assertThat(ziele(id)).containsExactly("", "A 5", "A 6", "A 6, B 4", "");
        erwarteOhneZiel(id, 1);
    }

    @Test
    void andereMengeAndererPreisAndereCharge() {
        Long id = aufgeteilteRechnung();
        Map<String, BigDecimal> vorher = anteile(id);
        liesNeuAus(id, zeile("Flachstahl 50x5 S235JR", "S235JR", "50x5", "4", "100.00"),
                zeile("Rundstahl 20 S355J2", "S355J2", "20", "6", "61.00"), EDEL, FRACHT);
        assertThat(ziele(id)).containsExactly("", "", "A 6, B 4", "");
        erwarteOhneZiel(id, 2);
        assertThat(anteile(id)).as("gespeicherte Beträge ändert das Auslesen nie").isEqualTo(vorher);
    }

    @Test
    void andereCharge() {
        AusgelesenePosition eins = mitPreisUndCharge("471100");
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "100.00", "119.00", eins);
        speichere(id, ziel(id, 0, a));
        liesNeuAus(id, mitPreisUndCharge("471199"));
        erwarteOhneZiel(id, 1);
    }

    private static AusgelesenePosition mitPreisUndCharge(String charge) {
        return new AusgelesenePosition(PositionsArt.WARE, null, "Flachstahl 50x5", new BigDecimal("5"), "Stk", null,
                null, new BigDecimal("100.00"), "S235JR", charge, "50x5");
    }

    @Test
    void zweiKandidaten() {
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "100.00", "119.00", FLACH);
        speichere(id, ziel(id, 0, a));
        liesNeuAus(id, zeile("Flachstahl 50 x 5 S235JR", "S235JR", "50x5", "5", "100.00"),
                zeile("Flachstahl 50 x 5 S235JR lang", "S235JR", "50x5", "3", "70.00"));
        assertThat(ziele(id)).containsExactly("", "");
        erwarteOhneZiel(id, 2);
    }

    @Test
    void uebrigeEinzelneTeilmengeBleibtTeilmenge() {
        Long id = aufgeteilteRechnung();
        tx.executeWithoutResult(s -> {
            em.createQuery("DELETE FROM LieferantDokumentProjektAnteil x WHERE x.projekt.id = :id")
                    .setParameter("id", b).executeUpdate();
            em.createQuery("DELETE FROM Projekt p WHERE p.id = :id").setParameter("id", b).executeUpdate();
        });

        liesNeuAus(id, FLACH, RUND, EDEL, FRACHT);

        tx.executeWithoutResult(s -> {
            LieferantDokumentPosition edel = positionenVon(id).get(2);
            assertThat(edel.getProjekt()).isNull();
            assertThat(edel.zielanteile()).singleElement()
                    .satisfies(z -> assertThat(z.menge()).isEqualByComparingTo("6"));
        });
        assertThat(pruefenSeit(id)).isNotNull();
        assertThat(hinweis(id)).contains("Beträge je Projekt passen nicht mehr");
    }

    @Test
    void keinePositionenMehr() {
        Long id = aufgeteilteRechnung();
        liesNeuAus(id);
        LocalDateTime seit = pruefenSeit(id);
        assertThat(seit).isNotNull();
        assertThat(hinweis(id)).isEqualTo(NEU_GELESEN + ", dabei kamen keine Positionen heraus. Lies die Positionen neu "
                + "aus oder teile nach Prozent oder Betrag auf.");

        warte(5);
        liesNeuAus(id, FLACH, RUND, EDEL, FRACHT);
        assertThat(pruefenSeit(id)).as("ein zweiter Lauf vergisst den Verlust nicht").isEqualTo(seit);
        erwarteOhneZiel(id, 3);
    }

    @Test
    void typOhnePositionenMeldetSichAuch() {
        Long id = aufgeteilteRechnung();
        aendere(id, d -> d.setTyp(LieferantDokumentTyp.SONSTIG));
        liesNeuAus(id, FLACH);
        assertThat(pruefenSeit(id)).isNotNull();
    }

    @Test
    void nichtAusgelesenLaesstAllesStehen() {
        Long id = aufgeteilteRechnung();
        ohnePositionen(id);
        erwarteAllesBehalten(id, "A 5", "A 6", "A 6, B 4", "");
    }

    /** Nur die Kopfdaten kamen neu: Positionen, Ziele und gebuchte Beträge bleiben, die Abweichung wird gemeldet. */
    @Test
    void nurDerBelegbetragNeuGelesenWirdGemeldet() {
        Long id = aufgeteilteRechnung();
        Map<String, BigDecimal> vorher = anteile(id);
        Long ersteZeile = positionId(id, 0);
        setzeBetrag(id, "400.00", "476.00");

        ohnePositionen(id);

        assertThat(ziele(id)).containsExactly("A 5", "A 6", "A 6, B 4", "");
        assertThat(positionId(id, 0)).isEqualTo(ersteZeile);
        assertThat(anteile(id)).isEqualTo(vorher);
        LocalDateTime erster = pruefenSeit(id);
        assertThat(erster).isNotNull();
        assertThat(hinweis(id)).contains("Beträge je Projekt passen nicht mehr");

        warte(5);
        ohnePositionen(id);
        assertThat(pruefenSeit(id)).as("kein neuer Verlust").isEqualTo(erster);

        setzeBetrag(id, "396.00", "471.24");
        ohnePositionen(id);
        assertThat(pruefenSeit(id)).as("ein offener Hinweis bleibt, auch wenn wieder alles passt").isEqualTo(erster);
    }

    @Test
    void nurDerBelegbetragNeuOhneAufteilungNachPositionen() {
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "100.00", "119.00", FLACH);
        setzeAnteile(id, a, b);
        setzeBetrag(id, "200.00", "238.00");
        ohnePositionen(id);
        erwarteAllesBehalten(id, "");
    }

    private void ohnePositionen(Long id) {
        tx.executeWithoutResult(s -> positionen.ersetzePositionen(em.find(LieferantGeschaeftsdokument.class, id),
                LieferantDokumentTyp.RECHNUNG, null));
    }

    // ------------------------------------------------------------ Beträge und Nebenkosten

    @Test
    void geaenderterBelegbetragWirdGemeldet() {
        Long id = aufgeteilteRechnung();
        Map<String, BigDecimal> vorher = anteile(id);
        setzeBetrag(id, "400.00", "476.00");
        liesNeuAus(id, FLACH, RUND, EDEL, FRACHT);
        assertThat(ziele(id)).containsExactly("A 5", "A 6", "A 6, B 4", "");
        assertThat(pruefenSeit(id)).isNotNull();
        assertThat(hinweis(id)).isEqualTo(NEU_GELESEN + ", und die Beträge je Projekt passen nicht mehr dazu. Prüf die "
                + "Aufteilung und speichere.");
        assertThat(anteile(id)).isEqualTo(vorher);
    }

    @Test
    void bezugVonHandBleibt() {
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "396.00", "471.24", FLACH, RUND, EDEL, FRACHT);
        speichere(id, ziel(id, 0, a), ziel(id, 1, a), ziel(id, 2, b), new PositionsZiel(positionId(id, 3), null, null,
                List.of(positionId(id, 2))));

        liesNeuAus(id, EDEL, FRACHT, FLACH, RUND);

        erwarteAllesBehalten(id, "B 10", "", "A 5", "A 6");
        assertThat(bezug(id, 1)).containsExactly(positionId(id, 0));
    }

    /** Auf dem Beleg steht „zu Pos. 1“, von Hand gilt die Zeile aber für alle. */
    @Test
    void auchEinLeererBezugVonHandBleibt() {
        AusgelesenePosition flachMitNummer = mitNummer(FLACH, "1");
        AusgelesenePosition zuschlag = fracht("36.00", "1");
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "196.00", "233.24", flachMitNummer, RUND, zuschlag);
        assertThat(bezug(id, 2)).containsExactly(positionId(id, 0));
        speichere(id, ziel(id, 0, a), ziel(id, 1, b), new PositionsZiel(positionId(id, 2), null, null, List.of()));

        liesNeuAus(id, flachMitNummer, RUND, zuschlag);

        erwarteAllesBehalten(id, "A 5", "B 6", "");
        assertThat(bezug(id, 2)).isEmpty();
    }

    /** Die Bezugsposition ist weg: Dann gilt, was neu auf dem Beleg steht. */
    @Test
    void bezugAufNichtWiedererkanntesKommtVomBeleg() {
        AusgelesenePosition flachMitNummer = mitNummer(FLACH, "1");
        AusgelesenePosition zuschlag = fracht("36.00", "1");
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "196.00", "233.24", flachMitNummer, RUND, zuschlag);
        speichere(id, ziel(id, 0, a), ziel(id, 1, b), new PositionsZiel(positionId(id, 2), null, null,
                List.of(positionId(id, 1))));

        liesNeuAus(id, flachMitNummer, zeile("Rundstahl 20 S355J2", "S355J2", "20", "7", "60.00"), zuschlag);

        assertThat(bezug(id, 2)).containsExactly(positionId(id, 0));
        erwarteOhneZiel(id, 1);
    }

    private static AusgelesenePosition mitNummer(AusgelesenePosition p, String nummer) {
        return new AusgelesenePosition(p.positionsArt(), null, p.bezeichnung(), p.menge(), p.mengeneinheit(),
                p.einzelpreis(), p.preiseinheit(), p.gesamtpreisNetto(), p.werkstoff(), null, p.abmessung(), nummer,
                List.of());
    }

    private List<Long> bezug(Long beleg, int index) {
        return tx.execute(s -> new ArrayList<>(positionenVon(beleg).get(index).getBezugPositionIds()));
    }

    // ------------------------------------------------------------ Hinweis bleibt und geht

    @Test
    void zweitesAuslesenOhneNeuenVerlustBehaeltDenZeitpunktMitNeuemNicht() {
        Long id = aufgeteilteRechnung();
        AusgelesenePosition flachAnders = zeile("Flachstahl 50x5 S235JR", "S235JR", "50x5", "4", "100.00");
        liesNeuAus(id, flachAnders, RUND, EDEL, FRACHT);
        LocalDateTime erster = pruefenSeit(id);

        warte(5);
        liesNeuAus(id, flachAnders, RUND, EDEL, FRACHT);
        assertThat(pruefenSeit(id)).isEqualTo(erster);

        warte(5);
        liesNeuAus(id, flachAnders, zeile("Rundstahl 20 S355J2", "S355J2", "20", "5", "60.00"), EDEL, FRACHT);
        assertThat(pruefenSeit(id)).isAfter(erster);
        erwarteOhneZiel(id, 2);
    }

    @Test
    void bleibtDerBetragFalschBleibtDerZeitpunkt() {
        Long id = aufgeteilteRechnung();
        setzeBetrag(id, "400.00", "476.00");
        liesNeuAus(id, FLACH, RUND, EDEL, FRACHT);
        LocalDateTime erster = pruefenSeit(id);
        warte(5);
        liesNeuAus(id, FLACH, RUND, EDEL, FRACHT);
        assertThat(pruefenSeit(id)).isNotNull().isEqualTo(erster);
    }

    @Test
    void speichernUndAufhebenRaeumtDenHinweisAb() {
        Long id = aufgeteilteRechnung();
        liesNeuAus(id);
        liesNeuAus(id, FLACH, RUND, EDEL, FRACHT);
        speichere(id, ziel(id, 0, a), ziel(id, 1, a), geteilt(id, 2, "6", "4"));
        erwarteAllesBehalten(id, "A 5", "A 6", "A 6, B 4", "");

        liesNeuAus(id);
        zuordnung.speichereAnteile(id, List.of(new Anteil(a, null, null, new BigDecimal("100"), null, null)), null);
        assertThat(pruefenSeit(id)).isNull();

        liesNeuAus(id, FLACH);
        speichere(id, ziel(id, 0, a));
        liesNeuAus(id);
        assertThat(pruefenSeit(id)).isNotNull();
        zuordnung.hebeZuordnungAuf(id);
        assertThat(pruefenSeit(id)).isNull();
    }

    @Test
    void lieferscheinUndNichtAufgeteilteRechnungBleibenWieBisher() {
        Long lieferschein = lieferschein("L-1", FLACH);
        liesNeuAus(lieferschein, RUND);
        erwarteAllesBehalten(lieferschein, "");

        Long nachProzent = beleg(LieferantDokumentTyp.RECHNUNG, "100.00", "119.00", FLACH);
        setzeAnteile(nachProzent, a, b);
        liesNeuAus(nachProzent, RUND);
        erwarteAllesBehalten(nachProzent, "");
        liesNeuAus(nachProzent);
        assertThat(pruefenSeit(nachProzent)).isNull();
    }

    // ------------------------------------------------------------ Zeugnisse

    @Test
    void zeugnisZurPositionOhneZielIstBeiAllenProjektenOffen() {
        Long id = aufgeteilteRechnung();
        verknuepfe(zeugnis(1, rundstahl()), id);
        assertThat(materialien(a)).hasSize(1);

        liesNeuAus(id, FLACH, zeile("Rundstahl 20 S355J2", "S355J2", "20", "5", "60.00"), EDEL, FRACHT);

        for (Long projekt : Arrays.asList(a, b)) {
            var liste = projektZeugnisse.liste(projekt, SEITE, ALLES);
            assertThat(liste.zeugnisse().eintraege()).isEmpty();
            assertThat(liste.offeneVorschlaege()).isEqualTo(1);
            assertThat(liste.rechnungenNeuAufteilen()).isEqualTo(1);
            assertThat(projektZeugnisse.offen(projekt, SEITE, ALLES).eintraege()).hasSize(1);
        }

        aendere(id, d -> d.setAusgeblendet(true));
        assertThat(projektZeugnisse.liste(a, SEITE, ALLES).rechnungenNeuAufteilen()).isZero();
    }

    @Test
    void vorschlagZurPositionOhneZielIstBeiAllenProjektenOffen() {
        Long id = beleg(LieferantDokumentTyp.RECHNUNG, "300.00", "357.00", FLACH, EDEL);
        speichere(id, ziel(id, 0, a), ziel(id, 1, b));
        // Ohne Maß passt das Zeugnis nur vielleicht.
        verknuepfe(zeugnis(1, ware(null, "Flachstahl S235JR", "5", "S235JR", null, null)), id);
        assertThat(projektZeugnisse.liste(a, SEITE, ALLES).offeneVorschlaege()).isEqualTo(1);
        assertThat(projektZeugnisse.liste(b, SEITE, ALLES).offeneVorschlaege()).isZero();

        liesNeuAus(id, zeile("Flachstahl 50x5 S235JR", "S235JR", "50x5", "4", "100.00"), EDEL);

        assertThat(projektZeugnisse.liste(a, SEITE, ALLES).offeneVorschlaege()).isEqualTo(1);
        assertThat(projektZeugnisse.liste(b, SEITE, ALLES).offeneVorschlaege()).isEqualTo(1);
    }

    @Test
    void geloeschtesProjektAmEinzigenZielBleibtOhneZiel() {
        Long id = aufgeteilteRechnung();
        tx.executeWithoutResult(s -> {
            LieferantDokumentPosition rund = positionenVon(id).get(1);
            rund.setProjekt((Projekt) null);
        });
        liesNeuAus(id, FLACH, RUND, EDEL, FRACHT);
        assertThat(ziele(id)).containsExactly("A 5", "", "A 6, B 4", "");
        erwarteOhneZiel(id, 1);
    }
}
