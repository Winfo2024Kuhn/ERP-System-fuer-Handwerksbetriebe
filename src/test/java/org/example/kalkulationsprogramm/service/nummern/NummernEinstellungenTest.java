package org.example.kalkulationsprogramm.service.nummern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.dto.Nummern.DokumentPraefixDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernVorschauDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernVorschauDto.Beispiel;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class NummernEinstellungenTest {

    private final TestNummern t = new TestNummern();

    private NummernRegelDto regel(String bereich) {
        return t.einstellungen.lade().regeln().stream().filter(r -> r.bereich().equals(bereich)).findFirst().orElseThrow();
    }

    private static NummernRegelDto mitNaechster(NummernRegelDto r, Long naechste) {
        return new NummernRegelDto(r.bereich(), r.format(), r.muster(), r.praefix(), r.suffix(), r.zaehltNeu(), r.zaehltJe(),
                r.ersteZahl(), naechste, r.folgedokumenteUebernehmen(), r.dokumentPraefixe(), r.version());
    }

    private static NummernRegelDto dokument(String muster, String neu, String je, boolean uebernehmen, Long naechste, long version) {
        return new NummernRegelDto("DOKUMENT", "MUSTER", muster, "", "", neu, je, 1, naechste, uebernehmen, null, version);
    }

    private static NummernRegelDto auftrag(String muster, String neu, String je, int erste, long version) {
        return new NummernRegelDto("AUFTRAG", "MUSTER", muster, "", "", neu, je, erste, null, false, List.of(), version);
    }

    private void dokumente(int anzahl) {
        for (int i = 0; i < anzahl; i++) {
            AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
            d.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            t.dokumentNummern.vergib(d);
        }
    }

    @Test
    void ladeLiefertDieDreiAusgeliefertenRegelnInFesterReihenfolge() {
        dokumente(42);
        List<NummernRegelDto> regeln = t.einstellungen.lade().regeln();
        assertThat(regeln).extracting(NummernRegelDto::bereich, NummernRegelDto::format, NummernRegelDto::naechsteNummer,
                NummernRegelDto::version).containsExactly(tuple("AUFTRAG", "STANDARD", null, 0L),
                        tuple("DOKUMENT", "MUSTER", 43L, 0L), tuple("ANFRAGE", "STANDARD", null, 0L));
        assertThat(regeln.get(1).dokumentPraefixe()).hasSize(9)
                .contains(new DokumentPraefixDto("ANGEBOT", "Angebot", "AG-"));
        assertThat(regeln.get(0).dokumentPraefixe()).isEmpty();
    }

    @Test
    void speichernProtokolliertAltUndNeuUndZaehltDieVersionHoch() {
        NummernRegelDto neu = t.einstellungen.speichere("DOKUMENT",
                dokument("{JJJJ}-{NR}", "JAHR", "BETRIEB", true, null, 0), "Max Mustermann");
        assertThat(neu.version()).isEqualTo(1);
        assertThat(neu.muster()).isEqualTo("{JJJJ}-{NR}");
        assertThat(t.protokoll).singleElement().satisfies(e -> {
            assertThat(e.getBenutzer()).isEqualTo("Max Mustermann");
            assertThat(e.getBeschreibung()).isEqualTo("Muster: {JJJJ}/{MM}/{NR:5} → {JJJJ}-{NR}; "
                    + "Zählt neu: jeden Monat → jedes Jahr; Folgedokumente übernehmen die Nummer: nein → ja");
        });
    }

    @Test
    void ersteZahlUndKuerzelStehenImProtokoll() {
        t.einstellungen.speichere("AUFTRAG", auftrag("{JJJJ}/{MM}/{KJ:3}{NR:2}", "JAHR", "KUNDE", 1, 0), "Max Mustermann");
        t.einstellungen.speichere("DOKUMENT", new NummernRegelDto("DOKUMENT", "MUSTER", "{JJJJ}/{MM}/{NR:5}", "", "-BS", "MONAT",
                "BETRIEB", 1, null, false, List.of(new DokumentPraefixDto("RECHNUNG", null, "")), 0L), null);
        assertThat(t.protokoll).extracting(e -> e.getBeschreibung()).containsExactly(
                "Nummer: wie mitgeliefert → eigenes Muster; Erste Zahl: 0 → 1",
                "Text hinter der Nummer: leer → -BS; Kürzel Rechnung: RE- → leer");
        assertThat(t.protokoll.getLast().getBenutzer()).isEqualTo("Unbekannt");
    }

    @Test
    void ohneEchteAenderungKeinEintragUndKeineNeueVersion() {
        dokumente(3);
        NummernRegelDto unveraendert = regel("DOKUMENT");
        assertThat(t.einstellungen.speichere("DOKUMENT", unveraendert, "Max Mustermann")).isEqualTo(unveraendert);
        assertThat(t.protokoll).isEmpty();
    }

    @Test
    void veralteteVersionIst409() {
        t.einstellungen.speichere("DOKUMENT", dokument("{JJJJ}-{NR}", "JAHR", "BETRIEB", false, null, 0), "Max Mustermann");
        for (Long version : new Long[] { 0L, null }) {
            NummernRegelDto alt = new NummernRegelDto("DOKUMENT", "MUSTER", "{NR}", "", "", "NIE", "BETRIEB", 1, null, false, null, version);
            assertThatThrownBy(() -> t.einstellungen.speichere("DOKUMENT", alt, "Max Mustermann")).isInstanceOfSatisfying(
                    ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        }
    }

    @Test
    void naechsteNummerNurUeberDerHoechstenWirklichVergebenen() {
        dokumente(42);
        NummernRegelDto hoch = t.einstellungen.speichere("DOKUMENT", mitNaechster(regel("DOKUMENT"), 500L), "Max Mustermann");
        assertThat(hoch.naechsteNummer()).isEqualTo(500);
        assertThat(t.protokoll.getLast().getBeschreibung()).isEqualTo("Nächste Nummer (2026/12): 43 → 500");
        assertThatThrownBy(() -> t.einstellungen.speichere("DOKUMENT", mitNaechster(hoch, 42L), "Max Mustermann"))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("42");
        // 500 war zu hoch gegriffen und nie benutzt: zurück geht
        NummernRegelDto zurueck = t.einstellungen.speichere("DOKUMENT", mitNaechster(hoch, 43L), "Max Mustermann");
        assertThat(zurueck.naechsteNummer()).isEqualTo(43);
        dokumente(1);
        assertThat(regel("DOKUMENT").naechsteNummer()).isEqualTo(44);
    }

    @ParameterizedTest
    @CsvSource({ "0,0,true", "0,-1,false", "1,0,false", "1,1,true", "1,1000000000,false" })
    void startwertBeachtetDieErsteZahl(int ersteZahl, long gewuenscht, boolean erlaubt) {
        NummernRegelDto dto = new NummernRegelDto("ANFRAGE", "MUSTER", "{JJJJ}-{NR}", "", "", "JAHR", "BETRIEB", ersteZahl,
                gewuenscht, false, null, 0L);
        NummernVorschauDto vorschau = t.einstellungen.vorschau("ANFRAGE", dto);
        assertThat(vorschau.gueltig()).isEqualTo(erlaubt);
        if (erlaubt) {
            assertThat(vorschau.naechsteNummer()).isEqualTo(gewuenscht);
            assertThat(t.einstellungen.speichere("ANFRAGE", dto, "Max Mustermann").naechsteNummer()).isEqualTo(gewuenscht);
        } else {
            assertThat(vorschau.naechsteNummer()).isNull();
            assertThatThrownBy(() -> t.einstellungen.speichere("ANFRAGE", dto, "Max Mustermann"))
                    .isInstanceOf(UngueltigeEingabeException.class);
        }
    }

    @Test
    void naechsteNummerWirdBeiZaehlungJeKundeIgnoriert() {
        NummernRegelDto gespeichert = t.einstellungen.speichere("DOKUMENT",
                dokument("{JJJJ}-{KN}-{NR}", "JAHR", "KUNDE", false, 99L, 0), "Max Mustermann");
        assertThat(gespeichert.naechsteNummer()).isNull();
        assertThat(t.protokoll.getLast().getBeschreibung()).doesNotContain("Nächste Nummer");
    }

    @Test
    void vorschauDokumenteOhneUebernahmeZeigtEchteNaechsteNummernUndVerbrauchtNichts() {
        dokumente(42);
        for (int i = 0; i < 2; i++) {
            NummernVorschauDto v = t.einstellungen.vorschau("DOKUMENT", mitNaechster(regel("DOKUMENT"), null));
            assertThat(v.gueltig()).isTrue();
            assertThat(v.naechsteNummer()).isEqualTo(43);
            assertThat(v.zaehlerErklaerung()).isEqualTo("Zählt jeden Monat neu bei 1, gemeinsam für den ganzen Betrieb.");
            assertThat(v.beispiele()).containsExactly(new Beispiel("Angebot", "AG-2026/12/00043"),
                    new Beispiel("Auftragsbestätigung", "AB-2026/12/00044"), new Beispiel("Rechnung", "RE-2026/12/00045"));
        }
    }

    @Test
    void vorschauMitUebernahmeZeigtDieselbeZahlUndDieEndung() {
        NummernVorschauDto v = t.einstellungen.vorschau("DOKUMENT", dokument("{JJJJ}-{NR}", "JAHR", "BETRIEB", true, 7L, 0));
        assertThat(v.beispiele()).containsExactly(new Beispiel("Angebot", "AG-2026-7"), new Beispiel("Auftragsbestätigung", "AB-2026-7"),
                new Beispiel("Rechnung", "RE-2026-7"), new Beispiel("Teilrechnung", "TR-2026-7"),
                new Beispiel("Zweite Teilrechnung", "TR-2026-7-2"));
        assertThat(v.zaehlerErklaerung()).contains("Folgedokumente");
    }

    @Test
    void vorschauJeKundeZeigtZweiAuftraegeUndEinenAnderenKunden() {
        t.auftrag("2026/11/09600", 8);
        NummernVorschauDto v = t.einstellungen.vorschau("AUFTRAG", auftrag("{JJJJ}/{MM}/{KJ:3}{NR:2}", "JAHR", "KUNDE", 0, 0));
        assertThat(v.naechsteNummer()).isNull();
        assertThat(v.beispiele()).containsExactly(new Beispiel("Erster Auftrag eines Kunden", "2026/12/09700"),
                new Beispiel("Zweiter Auftrag desselben Kunden", "2026/12/09701"),
                new Beispiel("Erster Auftrag eines anderen Kunden", "2026/12/09800"));
        assertThat(v.zaehlerErklaerung()).startsWith("Zählt jedes Jahr neu bei 0, für jeden Kunden einzeln.");
        assertThat(t.einstellungen.vorschau("AUFTRAG", auftrag("{JJJJ}-{KN}-{NR}", "JAHR", "KUNDE", 1, 0)).beispiele())
                .extracting(Beispiel::nummer).containsExactly("2026-1042-1", "2026-1042-2", "2026-1043-1");
    }

    @Test
    void vorschauDesMitgeliefertenVerhaltens() {
        NummernVorschauDto auftrag = t.einstellungen.vorschau("AUFTRAG", regel("AUFTRAG"));
        assertThat(auftrag.gueltig()).isTrue();
        assertThat(auftrag.naechsteNummer()).isNull();
        assertThat(auftrag.beispiele()).extracting(Beispiel::nummer).containsExactly("2026/12/00100", "2026/12/00101", "2026/12/00200");
        assertThat(auftrag.zaehlerErklaerung()).isNotBlank();
        NummernVorschauDto anfrage = t.einstellungen.vorschau("ANFRAGE", regel("ANFRAGE"));
        assertThat(anfrage.gueltig()).isTrue();
        assertThat(anfrage.beispiele()).isEmpty();
        assertThat(anfrage.zaehlerErklaerung()).isEqualTo("Anfragen bekommen keine eigene Nummer.");
    }

    @Test
    void vorschauFortlaufenderAuftraege() {
        assertThat(t.einstellungen.vorschau("AUFTRAG", auftrag("{JJ}-{NR:3}", "JAHR", "BETRIEB", 1, 0)).beispiele())
                .containsExactly(new Beispiel("Nächster Auftrag", "26-001"), new Beispiel("Danach", "26-002"));
    }

    @Test
    void ungueltigerEntwurfIstKeinFehlerSondernEineMeldung() {
        NummernVorschauDto v = t.einstellungen.vorschau("DOKUMENT", dokument("{NR}{NR}", "NIE", "BETRIEB", false, null, 0));
        assertThat(v.gueltig()).isFalse();
        assertThat(v.meldung()).isNotBlank();
        assertThat(v.beispiele()).isEmpty();
        assertThat(v.naechsteNummer()).isNull();
    }

    @Test
    void unbekannterBereichIst400() {
        assertThatThrownBy(() -> t.einstellungen.vorschau("BESTELLUNG", regel("AUFTRAG"))).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> t.einstellungen.speichere("auftrag", regel("AUFTRAG"), "x")).isInstanceOf(UngueltigeEingabeException.class);
    }

    /** Alle Zahlen bis 20000 sind weg, der Zähler steht (nach einem Wechsel) aber wieder vorne. */
    private void allesBelegtBis20000() {
        when(t.dokumentRepository.existsByNummerBasis(anyString())).thenAnswer(i -> {
            String basis = i.getArgument(0);
            return Long.parseLong(basis.substring(basis.lastIndexOf('/') + 1)) <= 20_000;
        });
    }

    @Test
    void ohneFreieZahlInSichtBleibenLadenUndVorschauBenutzbar() {
        allesBelegtBis20000();
        assertThat(t.einstellungen.lade().regeln()).hasSize(3);
        assertThat(regel("DOKUMENT").naechsteNummer()).isNull();
        NummernVorschauDto v = t.einstellungen.vorschau("DOKUMENT", regel("DOKUMENT"));
        assertThat(v.gueltig()).isTrue();
        assertThat(v.naechsteNummer()).isNull();
        assertThat(v.beispiele()).isEmpty();
        assertThat(v.zaehlerErklaerung()).contains("keine freie Nummer", "höhere nächste Nummer");
    }

    @Test
    void ausDerSackgasseHilftEineEingetippteZahl() {
        allesBelegtBis20000();
        NummernRegelDto mitZahl = mitNaechster(regel("DOKUMENT"), 20_001L);
        NummernVorschauDto v = t.einstellungen.vorschau("DOKUMENT", mitZahl);
        assertThat(v.gueltig()).isTrue();
        assertThat(v.naechsteNummer()).isEqualTo(20_001);
        assertThat(v.beispiele().getFirst().nummer()).isEqualTo("AG-2026/12/20001");
        assertThat(t.einstellungen.speichere("DOKUMENT", mitZahl, "Max Mustermann").naechsteNummer()).isEqualTo(20_001);
        assertThat(t.protokoll).singleElement()
                .satisfies(e -> assertThat(e.getBeschreibung()).isEqualTo("Nächste Nummer (2026/12): 1 → 20001"));
        dokumente(1);
        assertThat(regel("DOKUMENT").naechsteNummer()).isEqualTo(20_002);
    }

    /** Der Zähler steht auf 1, die Seite zeigt wegen belegter Zahlen 4. Speichern ohne Änderung bleibt folgenlos. */
    @Test
    void zurueckgeschickterVorschlagIstKeineAenderung() {
        when(t.dokumentRepository.existsByNummerBasis(anyString())).thenAnswer(i -> i.<String>getArgument(0).compareTo("2026/12/00003") <= 0);
        NummernRegelDto geladen = regel("DOKUMENT");
        assertThat(geladen.naechsteNummer()).isEqualTo(4);
        assertThat(t.einstellungen.speichere("DOKUMENT", geladen, "Max Mustermann")).isEqualTo(geladen);
        assertThat(t.protokoll).isEmpty();
    }
}
