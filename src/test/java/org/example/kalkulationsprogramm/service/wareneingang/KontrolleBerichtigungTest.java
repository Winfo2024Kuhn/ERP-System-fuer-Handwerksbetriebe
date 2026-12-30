package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.BerichtigungEingabe;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Nachweis;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.PositionBerichtigung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

/** Das Büro berichtigt eine Kontrolle. Der alte Wert bleibt immer im Verlauf. */
public class KontrolleBerichtigungTest extends WareneingangBueroTestBasis {

    @Autowired WareneingangSchutz schutz;
    private Long lieferung;

    @BeforeEach
    void kontrolliert() {
        lieferung = lieferschein("4711", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
    }

    @Test
    @DisplayName("Menge berichtigt: alter und neuer Wert mit Grund im Verlauf, Fassung zählt hoch")
    void mengeBerichtigen() {
        meldeFalscheMenge(lieferung, ROHR, "8");
        long vorher = version(lieferung);

        berichtige(lieferung, " Nachgezählt ", neu(lieferung, ROHR, "9", "MENGE_FALSCH", "eins verbogen"));

        assertThat(zeile(lieferung, ROHR).angekommen()).isEqualByComparingTo("9");
        assertThat(version(lieferung)).isGreaterThan(vorher);
        assertThat(verlauf(lieferung).getFirst()).isEqualTo("BERICHTIGT Erika Mustermann: " + ROHR
                + ": angekommen 8 → 9 Stk, Bemerkung keine → „eins verbogen“. Grund: Nachgezählt");
        assertThat(nachweis(lieferung).kontrolle().von()).isEqualTo("Max Mustermann");
        assertThat(nachweis(lieferung).kontrolle().reklamation().beschreibung()).contains("angekommen 9 Stk")
                .doesNotContain("angekommen 8 Stk");
    }

    @Test
    @DisplayName("Erster Mangel dazu: Eine Reklamation entsteht, erstellt vom Büro")
    void ersterMangel() {
        kontrolliere(lieferung);

        berichtige(lieferung, "Riss gesehen", neu(lieferung, FLACHSTAHL, "5", "BESCHAEDIGT", null));

        Nachweis danach = nachweis(lieferung);
        assertThat(danach.lieferung().stand()).isEqualTo(LieferungStand.REKLAMATION_OFFEN);
        assertThat(danach.kontrolle().ergebnis()).isEqualTo(WareneingangErgebnis.MANGEL);
        assertThat(danach.kontrolle().reklamation().beschreibung()).contains(FLACHSTAHL + ": beschädigt");
        assertThat(verlauf(lieferung)).startsWith("REKLAMATION Erika Mustermann: Reklamation Nr. " + reklamation(lieferung) + " angelegt.",
                "BERICHTIGT Erika Mustermann: " + FLACHSTAHL + ": Mangel keiner → beschädigt. Grund: Riss gesehen");
        assertThat(tx.<String>execute(s -> em.createQuery("SELECT r.erstelltVon.vorname FROM LieferantReklamation r",
                String.class).getSingleResult())).isEqualTo("Erika");
    }

    @Test
    @DisplayName("Zweiter Mangel dazu: dieselbe Reklamation, neue Beschreibung")
    void weitererMangel() {
        meldeFalscheMenge(lieferung, ROHR, "8");
        Long reklamation = reklamation(lieferung);

        berichtige(lieferung, "Auch das", neu(lieferung, FLACHSTAHL, "5", "FALSCHE_WARE", null));

        assertThat(reklamation(lieferung)).isEqualTo(reklamation);
        assertThat(nachweis(lieferung).kontrolle().reklamation().beschreibung())
                .contains(ROHR + ": falsche Menge", FLACHSTAHL + ": falsche Ware");
        assertThat(zaehle("LieferantReklamation")).isEqualTo(1);
    }

    @Test
    @DisplayName("Letzter Mangel weg: Reklamation storniert, Ergebnis passt")
    void letzterMangelWeg() {
        meldeFalscheMenge(lieferung, ROHR, "8");

        berichtige(lieferung, "Verzählt", neu(lieferung, ROHR, "10", null, null));

        Nachweis danach = nachweis(lieferung);
        assertThat(danach.kontrolle().ergebnis()).isEqualTo(WareneingangErgebnis.PASST);
        assertThat(danach.kontrolle().reklamation().status()).isEqualTo(ReklamationStatus.STORNIERT);
        assertThat(danach.lieferung().stand()).isEqualTo(LieferungStand.IN_ORDNUNG);
        assertThat(verlauf(lieferung)).startsWith(
                "REKLAMATION Erika Mustermann: Reklamation Nr. " + reklamation(lieferung)
                        + " storniert, es ist kein offener Mangel mehr übrig.",
                "BERICHTIGT Erika Mustermann: " + ROHR
                        + ": angekommen 8 → 10 Stk, Mangel falsche Menge → keiner. Grund: Verzählt");
    }

    @Test
    @DisplayName("Neuer Mangel nach einer geschlossenen Reklamation: Er bekommt eine eigene, sonst fiele er unter den Tisch")
    void neuerMangelNachDemKlaeren() {
        meldeFalscheMenge(lieferung, ROHR, "8");
        Long erste = reklamation(lieferung);
        klaere(lieferung, "NACHGELIEFERT");

        berichtige(lieferung, "Bemerkung ergänzt", neu(lieferung, ROHR, "8", "MENGE_FALSCH", "Rest folgte"));
        assertThat(reklamation(lieferung)).isEqualTo(erste);
        assertThat(nachweis(lieferung).lieferung().stand()).isEqualTo(LieferungStand.GEKLAERT);

        berichtige(lieferung, "Riss gesehen", neu(lieferung, FLACHSTAHL, "5", "BESCHAEDIGT", null));
        assertThat(reklamation(lieferung)).isNotEqualTo(erste);
        assertThat(nachweis(lieferung).lieferung().stand()).isEqualTo(LieferungStand.REKLAMATION_OFFEN);
        assertThat(nachweis(lieferung).kontrolle().klaerung()).isNull();
    }

    @Test
    @DisplayName("Neue Reklamation nach einer geklärten: Sie nennt nur den neuen Mangel, ebenso Offene Posten")
    void neueReklamationNurMitNeuemMangel() throws Exception {
        Long rechnung = rechnung("RE-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        verknuepfe(rechnung, lieferung);
        meldeFalscheMenge(lieferung, ROHR, "8");
        Long erste = reklamation(lieferung);
        klaere(lieferung, "SO_BEHALTEN");

        berichtige(lieferung, "Riss gesehen", neu(lieferung, FLACHSTAHL, "5", "BESCHAEDIGT", null));

        assertThat(beschreibung(lieferung)).contains(FLACHSTAHL).doesNotContain(ROHR);
        assertThat(zurueckgestellt(rechnung).text()).isEqualTo(
                "Reklamation offen: " + FLACHSTAHL + ", beschädigt (Lieferschein 4711).");

        berichtige(lieferung, "Notiz", neu(lieferung, ROHR, "8", "MENGE_FALSCH", "Kunde weiß es"));
        assertThat(beschreibung(lieferung)).as("geklärter Mangel bleibt draußen").doesNotContain(ROHR);
        Long bildRohr = fotografiere(lieferung, ROHR);
        assertThat(tx.<Long>execute(s -> em.createQuery("SELECT b.reklamation.id FROM LieferantBild b WHERE b.id = :id",
                Long.class).setParameter("id", bildRohr).getSingleResult())).isEqualTo(erste);
    }

    @ParameterizedTest
    @CsvSource({ "7, MENGE_FALSCH", "8, BESCHAEDIGT" })
    @DisplayName("Geklärter Mangel ist doch anders (Menge oder Art): wie ein neuer Mangel")
    void geklaerterMangelAendertSich(String angekommen, String mangel) {
        meldeFalscheMenge(lieferung, ROHR, "8");
        Long erste = reklamation(lieferung);
        klaere(lieferung, "GUTSCHRIFT");

        berichtige(lieferung, "Nachgezählt", neu(lieferung, ROHR, angekommen, mangel, null));

        assertThat(reklamation(lieferung)).isNotEqualTo(erste);
        assertThat(nachweis(lieferung).lieferung().stand()).isEqualTo(LieferungStand.REKLAMATION_OFFEN);
        assertThat(beschreibung(lieferung)).contains(ROHR, "angekommen " + angekommen + " Stk");
    }

    @Test
    @DisplayName("Letzter offener Mangel weg, ein geklärter bleibt: Die offene Reklamation wird storniert")
    void letzterOffenerMangelWeg() {
        meldeFalscheMenge(lieferung, ROHR, "8");
        klaere(lieferung, "SO_BEHALTEN");
        berichtige(lieferung, "Riss gesehen", neu(lieferung, FLACHSTAHL, "5", "BESCHAEDIGT", null));

        berichtige(lieferung, "War nur Schmutz", neu(lieferung, FLACHSTAHL, "5", null, null));

        assertThat(nachweis(lieferung).kontrolle().reklamation().status()).isEqualTo(ReklamationStatus.STORNIERT);
        assertThat(nachweis(lieferung).kontrolle().ergebnis()).isEqualTo(WareneingangErgebnis.MANGEL);
        assertThat(nachweis(lieferung).lieferung().stand()).isEqualTo(LieferungStand.GEKLAERT);
    }

    @Test
    @DisplayName("Alles passt, aber die Reklamation ist wieder offen: Eine Bemerkung ändert an ihr nichts")
    void bemerkungStorniertNicht() {
        meldeFalscheMenge(lieferung, ROHR, "8");
        berichtige(lieferung, "Verzählt", neu(lieferung, ROHR, "10", null, null));
        reklamationen.aendereStatus(reklamation(lieferung), ReklamationStatus.OFFEN, BUERO);
        String text = beschreibung(lieferung);

        berichtige(lieferung, "Notiz", neu(lieferung, ROHR, "10", null, "liegt in Halle 2"));

        assertThat(nachweis(lieferung).kontrolle().reklamation().status()).isEqualTo(ReklamationStatus.OFFEN);
        assertThat(beschreibung(lieferung)).isEqualTo(text);
        assertThat(verlauf(lieferung).getFirst()).startsWith("BERICHTIGT");
    }

    private String beschreibung(Long lieferung) {
        return nachweis(lieferung).kontrolle().reklamation().beschreibung();
    }

    @Test
    void ungueltigeAngaben() {
        kontrolliere(lieferung);
        PositionBerichtigung gut = neu(lieferung, ROHR, "9", null, null);
        Long id = gut.id();
        fehler("Grund", null, gut);
        fehler("Grund", "  ", gut);
        fehler("zu lang", "x".repeat(501), gut);
        fehler("mindestens eine Position", "Grund");
        fehler("gehört nicht", "Grund", new PositionBerichtigung(id + 1000, BigDecimal.ONE, null, null));
        fehler("doppelt", "Grund", gut, gut);
        fehler("negativ", "Grund", new PositionBerichtigung(id, new BigDecimal("-1"), null, null));
        fehler("zu groß", "Grund", new PositionBerichtigung(id, new BigDecimal("1000000.01"), null, null));
        fehler("zu groß", "Grund", new PositionBerichtigung(id, new BigDecimal("1e999999"), null, null));
        fehler("wie viel angekommen", "Grund", new PositionBerichtigung(id, null, "MENGE_FALSCH", null));
        fehler("Mangel", "Grund", new PositionBerichtigung(id, BigDecimal.ONE, "KAPUTT", null));
        fehler("zu lang", "Grund", new PositionBerichtigung(id, BigDecimal.ONE, null, "x".repeat(501)));
        fehler("nichts geändert", "Grund", neu(lieferung, ROHR, "10.000", null, " "));
        assertThat(verlauf(lieferung)).hasSize(1);
    }

    @Test
    void ohneKontrolleUndVeraltet() {
        erwarte(HttpStatus.NOT_FOUND, "noch nicht kontrolliert", () -> berichtigung.berichtige(lieferung, erika,
                new BerichtigungEingabe(0L, "Grund", List.of(new PositionBerichtigung(1L, BigDecimal.ONE, null,
                        null)))));
        kontrolliere(lieferung);
        PositionBerichtigung neu = neu(lieferung, ROHR, "9", null, null);
        erwarte(HttpStatus.CONFLICT, "inzwischen geändert", () -> berichtigung.berichtige(lieferung, erika,
                new BerichtigungEingabe(9999L, "Grund", List.of(neu))));
    }

    @Test
    @DisplayName("Zwei gleichzeitig mit derselben Fassung: Einer gewinnt, der andere bekommt 409")
    void zweiGleichzeitig() throws Exception {
        kontrolliere(lieferung);
        long version = version(lieferung);
        Long rohr = zeile(lieferung, ROHR).id();
        CountDownLatch los = new CountDownLatch(1);
        List<Future<HttpStatus>> ergebnisse = new ArrayList<>();
        try (var laeufer = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2; i++) {
                BigDecimal menge = BigDecimal.valueOf(i + 1L);
                Callable<HttpStatus> auftrag = () -> {
                    los.await();
                    try {
                        berichtigung.berichtige(lieferung, erika, new BerichtigungEingabe(version, "Grund",
                                List.of(new PositionBerichtigung(rohr, menge, null, null))));
                        return HttpStatus.OK;
                    } catch (ResponseStatusException e) {
                        return HttpStatus.valueOf(e.getStatusCode().value());
                    }
                };
                ergebnisse.add(laeufer.submit(auftrag));
            }
            los.countDown();
        }
        assertThat(List.of(ergebnisse.get(0).get(), ergebnisse.get(1).get()))
                .containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT);
        assertThat(zaehle("WareneingangVerlauf")).isEqualTo(1);
    }

    @Test
    @DisplayName("Zieht die Kontrolle auf ein Doppel um, kommt der Verlauf mit")
    void verlaufBleibtBeimUmhaengen() {
        meldeFalscheMenge(lieferung, ROHR, "8");
        klaere(lieferung, "SO_BEHALTEN");
        List<String> vorher = verlauf(lieferung);
        Long doppel = lieferschein("4711", ware(ROHR, "10"));

        tx.executeWithoutResult(s -> schutz.zieheUm(em.find(LieferantDokument.class, lieferung),
                em.find(LieferantDokument.class, doppel)));

        assertThat(verlauf(doppel)).hasSize(vorher.size() + 1).endsWith(vorher.toArray(String[]::new)).first()
                .isEqualTo("UMGEZOGEN Automatisch: Doppelter Lieferschein zusammengeführt. Die Kontrolle gehört jetzt "
                        + "zu Lieferschein 4711 (Dokument " + doppel + "), vorher zu Lieferschein 4711 (Dokument "
                        + lieferung + ").");
    }

    @Test
    @DisplayName("Führt jemand die Doppel zusammen, steht sein Name im Verlauf")
    void umzugNenntDenNamen() {
        kontrolliere(lieferung);
        Long doppel = lieferschein("4711", ware(ROHR, "10"));
        SecurityContextHolder.getContext().setAuthentication(BUERO);
        try {
            tx.executeWithoutResult(s -> schutz.zieheUm(em.find(LieferantDokument.class, lieferung),
                    em.find(LieferantDokument.class, doppel)));
        } finally {
            SecurityContextHolder.clearContext();
        }
        assertThat(verlauf(doppel).getFirst()).startsWith("UMGEZOGEN erika: ");
    }

    @Test
    @DisplayName("Ein Foto steht im Verlauf, ändert aber die Fassung nicht: Wer gerade berichtigt, wird nicht gestört")
    void fotoStoertNicht() throws Exception {
        meldeFalscheMenge(lieferung, ROHR, "8");
        klaere(lieferung, "SO_BEHALTEN");
        long version = version(lieferung);
        List<String> vorher = verlauf(lieferung);

        fotografiere(lieferung, ROHR);

        assertThat(version(lieferung)).isEqualTo(version);
        assertThat(verlauf(lieferung)).hasSize(vorher.size() + 1).endsWith(vorher.toArray(String[]::new))
                .startsWith("FOTO Max Mustermann: Foto zu " + ROHR + " hinzugefügt.");
        assertThat(nachweis(lieferung).fotos()).singleElement()
                .satisfies(f -> assertThat(f.positionId()).isEqualTo(zeile(lieferung, ROHR).id()));
        assertThat(nachweis(lieferung).lieferung().anzahlFotos()).isEqualTo(1);
    }

    @Test
    @DisplayName("Teillieferung auf die volle Menge berichtigt: in Ordnung, und beim Zurückändern wieder Teillieferung")
    void teillieferungWirdVollstaendig() {
        Long ls = lieferschein("LS-9", ware(ROHR, "8"));
        verknuepfe(ls, bestellung("AB-9", ware(ROHR, "10"), ware(FLACHSTAHL, "5")));
        kontrolliere(ls);
        assertThat(nachweis(ls).lieferung().stand()).isEqualTo(LieferungStand.TEILLIEFERUNG);

        berichtige(ls, "Zwei lagen daneben", neu(ls, ROHR, "10", null, null));
        assertThat(zeile(ls, ROHR).hinweis()).isNull();
        assertThat(nachweis(ls).lieferung().stand()).as("Flachstahl fehlt noch").isEqualTo(LieferungStand.TEILLIEFERUNG);

        berichtige(ls, "War doch dabei", neu(ls, FLACHSTAHL, "5", null, null));
        assertThat(nachweis(ls).lieferung().stand()).isEqualTo(LieferungStand.IN_ORDNUNG);

        berichtige(ls, "Verzählt", neu(ls, ROHR, "9", null, null), neu(ls, FLACHSTAHL, "0", null, null));
        assertThat(zeile(ls, ROHR).hinweis()).isEqualTo(WareneingangHinweis.NOCH_OFFEN);
        assertThat(zeile(ls, FLACHSTAHL).hinweis()).isEqualTo(WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN);
        assertThat(nachweis(ls).lieferung().stand()).isEqualTo(LieferungStand.TEILLIEFERUNG);

        berichtige(ls, "Zu viel", neu(ls, ROHR, "11", null, null));
        assertThat(zeile(ls, ROHR).hinweis()).isEqualTo(WareneingangHinweis.MEHR_ALS_BESTELLT);
    }

    private void fehler(String meldung, String grund, PositionBerichtigung... positionen) {
        erwarte(HttpStatus.BAD_REQUEST, meldung, () -> berichtige(lieferung, grund, positionen));
    }
}
