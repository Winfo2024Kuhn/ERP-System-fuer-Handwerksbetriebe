package org.example.kalkulationsprogramm.service.nummern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AuftragsNummernTest {

    private static final LocalDate DEZEMBER = LocalDate.of(2026, 12, 23);

    /** Das heutige Schema aus Bausteinen (Vertrag, Nachtrag 1). */
    private static final NummernRegelWerte NACHGEBAUT = muster("{JJJJ}/{MM}/{KJ:3}{NR:2}", NummernZeitraum.JAHR,
            NummernZaehlbereich.KUNDE, 0);

    private static NummernRegelWerte muster(String muster, NummernZeitraum neu, NummernZaehlbereich je, int erste) {
        return new NummernRegelWerte(NummernBereich.AUFTRAG, NummernFormat.MUSTER, muster, "", "", neu, je, erste, false, Map.of());
    }

    private static NummernKunde kunde(long id) {
        return new NummernKunde(id, String.valueOf(1000 + id));
    }

    private static String standard(TestNummern t, LocalDate tag, long kunde) {
        return t.auftrag(t.auftraegeNummern.standard(tag, kunde).auftragsnummer(), kunde);
    }

    private static String eigene(TestNummern t, LocalDate tag, long kunde) {
        return t.auftrag(t.auftraegeNummern.vergib(tag, kunde(kunde)), kunde);
    }

    /** Oberstes Gebot: Das nachgebaute Schema liefert dieselbe Folge, über Monats- und Jahreswechsel. */
    @Test
    void nachgebautesSchemaLiefertDieselbenNummernWieMitgeliefert() {
        TestNummern alt = new TestNummern();
        TestNummern neu = new TestNummern().regel(NACHGEBAUT);
        Random zufall = new Random(519);
        LocalDate tag = LocalDate.of(2026, 10, 1);
        List<String> altFolge = new ArrayList<>();
        List<String> neuFolge = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            tag = tag.plusDays(zufall.nextInt(2));
            long kunde = 1 + zufall.nextInt(60);
            altFolge.add(standard(alt, tag, kunde));
            neuFolge.add(eigene(neu, tag, kunde));
        }
        assertThat(tag.getYear()).isEqualTo(2027);
        assertThat(neuFolge).isEqualTo(altFolge).doesNotHaveDuplicates();
        assertThat(neuFolge.getFirst()).isEqualTo("2026/10/00100");
    }

    @Test
    void wechselMittenImJahrBehaeltKundenzahlenUndZaehltDahinterWeiter() {
        TestNummern t = new TestNummern();
        t.auftrag("2026/03/09500", 7);
        t.auftrag("2026/11/09600", 8);
        t.auftrag("2026/11/09601", 8);
        t.regel(NACHGEBAUT);

        assertThat(eigene(t, DEZEMBER, 8)).isEqualTo("2026/12/09602");
        assertThat(eigene(t, DEZEMBER, 9)).isEqualTo("2026/12/09700");
        assertThat(eigene(t, DEZEMBER, 7)).isEqualTo("2026/12/09501");
        assertThat(eigene(t, DEZEMBER, 9)).isEqualTo("2026/12/09701");
        assertThat(eigene(t, LocalDate.of(2027, 1, 2), 9)).isEqualTo("2027/01/00100");
    }

    @Test
    void rueckwechselAufMitgeliefertBehaeltDieKundenzahlen() {
        TestNummern t = new TestNummern();
        t.auftrag("2026/11/09600", 8);
        // Anderes Aussehen: Die Zahl steht nur in der Tabelle, nicht lesbar in der Nummer
        t.regel(muster("A-{JJJJ}-{KJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.KUNDE, 0));
        assertThat(eigene(t, DEZEMBER, 8)).isEqualTo("A-2026-96-1");
        assertThat(eigene(t, DEZEMBER, 9)).isEqualTo("A-2026-97-0");
        t.regel(NummernRegelWerte.auslieferung(NummernBereich.AUFTRAG));

        assertThat(standard(t, DEZEMBER, 9)).isEqualTo("2026/12/09701");
        assertThat(standard(t, DEZEMBER, 8)).isEqualTo("2026/12/09602");
        assertThat(standard(t, DEZEMBER, 10)).isEqualTo("2026/12/09800");
        // und noch einmal hin: hinter dem, was mitgeliefert vergeben wurde
        t.regel(NACHGEBAUT);
        assertThat(eigene(t, DEZEMBER, 9)).isEqualTo("2026/12/09702");
        assertThat(eigene(t, DEZEMBER, 11)).isEqualTo("2026/12/09900");
    }

    @Test
    void ueberlaufErgibtLaengereNummernNieDoppelte() {
        TestNummern t = new TestNummern().regel(NACHGEBAUT);
        List<String> folge = new ArrayList<>();
        for (int i = 0; i < 105; i++) {
            folge.add(eigene(t, DEZEMBER, 1));
        }
        assertThat(folge).doesNotHaveDuplicates().contains("2026/12/00199", "2026/12/001100");

        TestNummern voll = new TestNummern();
        voll.auftrag("2026/01/99900", 1);
        voll.regel(NACHGEBAUT);
        assertThat(eigene(voll, DEZEMBER, 2)).isEqualTo("2026/12/100000");
        assertThat(eigene(voll, DEZEMBER, 3)).isEqualTo("2026/12/100100");
        // Mitgeliefert: ab Kunde 1000 einfach fortlaufend, wie bisher
        TestNummern standard = new TestNummern();
        standard.auftrag("2026/01/99900", 1);
        assertThat(standard(standard, DEZEMBER, 2)).isEqualTo("2026/12/00001");
    }

    @Test
    void mitgeliefertUeberspringtBelegteNummernBeimFortlaufendenZaehlen() {
        TestNummern t = new TestNummern();
        t.auftrag("2026/12/VON-HAND", 1);
        t.auftrag("2026/12/00001", 1);
        assertThat(t.auftraegeNummern.standard(DEZEMBER, null).auftragsnummer()).isEqualTo("2026/12/00002");
    }

    @Test
    void vorschauVerbrauchtNichts() {
        TestNummern t = new TestNummern().regel(NACHGEBAUT);
        assertThat(t.auftraegeNummern.voraussichtlich(DEZEMBER, kunde(5))).isEqualTo("2026/12/00100");
        assertThat(t.auftraegeNummern.voraussichtlich(DEZEMBER, kunde(6))).isEqualTo("2026/12/00100");
        assertThat(eigene(t, DEZEMBER, 6)).isEqualTo("2026/12/00100");
        assertThat(t.auftraegeNummern.voraussichtlich(DEZEMBER, kunde(5))).isEqualTo("2026/12/00200");
    }

    @Test
    void jahrKommtAusDemAnlagedatumOhneDatumGiltHeute() {
        TestNummern t = new TestNummern().regel(muster("{JJJJ}-{NR:3}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, 1));
        assertThat(eigene(t, LocalDate.of(2025, 5, 1), 1)).isEqualTo("2025-001");
        assertThat(eigene(t, null, 1)).isEqualTo("2026-001");
        assertThat(eigene(t, LocalDate.of(2025, 6, 1), 1)).isEqualTo("2025-002");
    }

    @Test
    void schonVergebeneNummernWerdenUebersprungen() {
        TestNummern t = new TestNummern().regel(muster("{JJJJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, 1));
        t.auftrag("2026-1", 1);
        t.auftrag("2026-2", 1);
        assertThat(eigene(t, DEZEMBER, 1)).isEqualTo("2026-3");
        assertThat(eigene(t, DEZEMBER, 1)).isEqualTo("2026-4");
    }

    /** {KN} und {NR} ohne Trennzeichen: Kunde 104 Auftrag 21 und Kunde 1042 Auftrag 1 lauten gleich. */
    @Test
    void mehrdeutigesMusterErgibtTrotzdemKeineDoppelten() {
        TestNummern t = new TestNummern().regel(muster("{KN}{NR}", NummernZeitraum.NIE, NummernZaehlbereich.KUNDE, 1));
        for (int i = 0; i < 21; i++) {
            t.auftrag(t.auftraegeNummern.vergib(DEZEMBER, new NummernKunde(1L, "104")), 1);
        }
        assertThat(t.auftraegeNummern.vergib(DEZEMBER, new NummernKunde(2L, "1042"))).isEqualTo("10422");
    }

    @Test
    void ohneKundenKlareMeldung() {
        TestNummern t = new TestNummern().regel(NACHGEBAUT);
        assertThatThrownBy(() -> t.auftraegeNummern.vergib(DEZEMBER, null)).isInstanceOfSatisfying(
                ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo("Bitte zuerst einen Kunden auswählen.");
                });
    }

    @Test
    void kundennummerWirdBereinigtLeereAbgelehnt() {
        TestNummern t = new TestNummern().regel(muster("{KN}-{NR}", NummernZeitraum.NIE, NummernZaehlbereich.KUNDE, 1));
        assertThat(t.auftraegeNummern.vergib(DEZEMBER, new NummernKunde(1L, " =K 10;42 "))).isEqualTo("K-10-42-1");
        for (String unbrauchbar : new String[] { null, " ", "-/-" }) {
            assertThatThrownBy(() -> t.auftraegeNummern.vergib(DEZEMBER, new NummernKunde(2L, unbrauchbar)))
                    .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Kundennummer");
        }
        assertThatThrownBy(() -> t.auftraegeNummern.vergib(DEZEMBER, new NummernKunde(3L, "9".repeat(60))))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("60");
    }

    @Test
    void automatischNurWennEineNummerMoeglichIst() {
        TestNummern t = new TestNummern();
        assertThat(t.auftraegeNummern.automatischMoeglich(DEZEMBER, kunde(1))).isFalse();
        t.regel(muster("{KN}-{NR}", NummernZeitraum.NIE, NummernZaehlbereich.KUNDE, 1));
        assertThat(t.auftraegeNummern.automatischMoeglich(DEZEMBER, kunde(1))).isTrue();
        assertThat(t.auftraegeNummern.automatischMoeglich(DEZEMBER, null)).isFalse();
        assertThat(t.auftraegeNummern.automatischMoeglich(DEZEMBER, new NummernKunde(1L, null))).isFalse();
    }

    @Test
    void sucheBrichtMitMeldungAbStattEndlosZuLaufen() {
        TestNummern t = new TestNummern().regel(muster("{JJJJ}-{NR}", NummernZeitraum.JAHR, NummernZaehlbereich.BETRIEB, 1));
        for (int i = 1; i <= MusterNummern.MAX_VERSUCHE; i++) {
            t.auftrag("2026-" + i, 1);
        }
        assertThatThrownBy(() -> t.auftraegeNummern.vergib(DEZEMBER, null)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("keine freie Nummer");
    }
}
