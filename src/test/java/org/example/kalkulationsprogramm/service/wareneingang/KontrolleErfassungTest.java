package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.example.kalkulationsprogramm.domain.WareneingangMangel.BESCHAEDIGT;
import static org.example.kalkulationsprogramm.domain.WareneingangMangel.FALSCHE_WARE;
import static org.example.kalkulationsprogramm.domain.WareneingangMangel.MENGE_FALSCH;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Eingabe;
import org.example.kalkulationsprogramm.dto.WareneingangDto.KontrolleErgebnis;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.example.kalkulationsprogramm.dto.WareneingangDto.PositionEingabe;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Kontrolle speichern: Kopie der Positionen, höchstens eine Reklamation, nie zwei Kontrollen. */
class KontrolleErfassungTest extends WareneingangTestBasis {

    private static final String SCHON = "Diese Lieferung wurde schon kontrolliert.";

    // ===================== Passt und Mangel =====================

    @Test
    void allesPasstErgibtKeineReklamation() {
        Long ls = zweiteLieferung();

        KontrolleErgebnis ergebnis = erfassung.speichere(max, ls, allesPasst(ls));

        assertThat(ergebnis.kontrolle().ergebnis()).isEqualTo(WareneingangErgebnis.PASST);
        assertThat(ergebnis.kontrolle().von()).isEqualTo("Max Mustermann");
        assertThat(ergebnis.kontrolle().reklamationId()).isNull();
        assertThat(ergebnis.positionen()).isEmpty();
        assertThat(zaehle("LieferantReklamation")).isZero();
        assertThat(gespeichert()).extracting(WareneingangPosition::getBezeichnung, p -> zahl(p.getBestellt()),
                p -> zahl(p.getLautLieferschein()), p -> zahl(p.getAngekommen())).containsExactly(
                        tuple(FLACHSTAHL, "10", "4", "4"), tuple(ROHR, "4", "4", "4"));
        assertThat(abfrage.liste(max, null, 0, 25).eintraege()).extracting(l -> l.nummer()).containsExactly("LS-1");
        assertThat(abfrage.detail(max, ls).kontrolle()).isEqualTo(ergebnis.kontrolle());
    }

    @Test
    void verbogenesRohrErgibtGenauEineReklamationAmLieferschein() {
        Long ls = zweiteLieferung();

        KontrolleErgebnis ergebnis = erfassung.speichere(max, ls,
                eingabe(ls, mangel(position(ls, ROHR), BESCHAEDIGT, null, " Ein Rohr ist verbogen ")));

        assertThat(ergebnis.kontrolle().ergebnis()).isEqualTo(WareneingangErgebnis.MANGEL);
        tx.executeWithoutResult(s -> {
            LieferantReklamation r = em.createQuery("FROM LieferantReklamation", LieferantReklamation.class)
                    .getSingleResult();
            assertThat(r.getId()).isEqualTo(ergebnis.kontrolle().reklamationId());
            assertThat(r.getStatus()).isEqualTo(ReklamationStatus.OFFEN);
            assertThat(r.getLieferschein().getId()).isEqualTo(ls);
            assertThat(r.getLieferant().getId()).isEqualTo(lieferant);
            assertThat(r.getErstelltVon().getId()).isEqualTo(max);
            assertThat(r.getBeschreibung()).contains("Lieferschein LS-2", ROHR, "beschädigt",
                    "Laut Lieferschein 4 Stk, angekommen 4 Stk", "Ein Rohr ist verbogen").doesNotContain(FLACHSTAHL, "888");
        });
    }

    @Test
    void mehrereMaengelErgebenEineReklamationMitEinerZeileJePosition() {
        Long ls = zweiteLieferung();
        KontrolleErgebnis ergebnis = erfassung.speichere(max, ls, eingabe(ls,
                mangel(position(ls, ROHR), MENGE_FALSCH, "3", null),
                mangel(position(ls, FLACHSTAHL), BESCHAEDIGT, null, null),
                new PositionEingabe(null, "Winkel 40x40", "Stk", null, new BigDecimal("2"), FALSCHE_WARE, null)));

        assertThat(zaehle("LieferantReklamation")).isEqualTo(1);
        assertThat(ergebnis.positionen()).extracting(p -> p.eingabeIndex()).containsExactly(0, 1, 2);
        assertThat(gespeichert()).filteredOn(p -> p.getEingabeIndex() != null)
                .extracting(WareneingangPosition::getEingabeIndex, WareneingangPosition::getId)
                .containsExactlyInAnyOrderElementsOf(ergebnis.positionen().stream()
                        .map(p -> tuple(p.eingabeIndex(), p.id())).toList());
        String text = tx.execute(s -> em.createQuery("SELECT r.beschreibung FROM LieferantReklamation r", String.class)
                .getSingleResult());
        assertThat(text.lines().filter(z -> z.startsWith("- "))).hasSize(3).anyMatch(z -> z.contains("Winkel 40x40")
                && z.contains("falsche Ware") && z.contains("nicht auf dem Lieferschein") && z.contains("angekommen 2 Stk"));
    }

    @Test
    void fehlendePositionIstNurMitAngabeEinMangel() {
        Long ab = bestellung("AB-1", ware(FLACHSTAHL, "10"), ware(ROHR, "4"));
        Long ls = lieferschein("LS-1", ware(FLACHSTAHL, "10"));
        verknuepfe(ls, ab);

        assertThat(erfassung.speichere(max, ls, allesPasst(ls)).kontrolle().ergebnis()).isEqualTo(WareneingangErgebnis.PASST);
        assertThat(gespeichert()).filteredOn(p -> p.getHinweis() == WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN)
                .singleElement().satisfies(p -> {
                    assertThat(p.getLautLieferschein()).isNull();
                    assertThat(zahl(p.getAngekommen())).isEqualTo("0");
                    assertThat(p.getMangel()).isNull();
                });

        Long zweiter = lieferschein("LS-3", ware("Sechskantschraube M12", "5"));
        verknuepfe(zweiter, ab);
        assertThat(erfassung.speichere(max, zweiter, eingabe(zweiter, mangel(position(zweiter, ROHR), MENGE_FALSCH, "0", null)))
                .kontrolle().ergebnis()).isEqualTo(WareneingangErgebnis.MANGEL);
    }

    @Test
    void korrekturFalschGelesenerWerteIstKeinMangel() {
        Long ls = lieferschein("LS-1", ware("Flachstah1", "40"));
        PositionEingabe korrektur = new PositionEingabe(position(ls, "Flachstah1").schluessel(), "Flachstahl", "m",
                new BigDecimal("4"), null, null, "  ");

        assertThat(erfassung.speichere(max, ls, eingabe(ls, korrektur)).kontrolle().ergebnis())
                .isEqualTo(WareneingangErgebnis.PASST);
        assertThat(gespeichert()).singleElement().satisfies(p -> {
            assertThat(p.getBezeichnung()).isEqualTo("Flachstahl");
            assertThat(p.getEinheit()).isEqualTo("m");
            assertThat(zahl(p.getLautLieferschein())).isEqualTo("4");
            assertThat(zahl(p.getAngekommen())).isEqualTo("4");
            assertThat(p.getBemerkung()).isNull();
        });
    }

    /** Das Handy braucht die ID auch dann, wenn es zu einer passenden Position nur ein Foto oder eine Bemerkung gibt. */
    @Test
    void genanntePositionOhneMangelKommtMitIdZurueck() {
        Long ls = zweiteLieferung();
        Position flach = position(ls, FLACHSTAHL);
        KontrolleErgebnis ergebnis = erfassung.speichere(max, ls, eingabe(ls,
                new PositionEingabe(flach.schluessel(), flach.bezeichnung(), flach.einheit(), flach.lautLieferschein(),
                        flach.lautLieferschein(), null, "Folie war offen"),
                new PositionEingabe(position(ls, ROHR).schluessel(), null, null, null, null, null, null)));

        assertThat(ergebnis.kontrolle().ergebnis()).isEqualTo(WareneingangErgebnis.PASST);
        assertThat(zaehle("LieferantReklamation")).isZero();
        assertThat(ergebnis.positionen()).extracting(p -> p.eingabeIndex()).containsExactly(0, 1);
        assertThat(ergebnis.positionen()).extracting(p -> p.id()).doesNotContainNull().doesNotHaveDuplicates();
        assertThat(gespeichert()).extracting(WareneingangPosition::getBezeichnung, WareneingangPosition::getBemerkung,
                p -> zahl(p.getAngekommen())).containsExactlyInAnyOrder(tuple(FLACHSTAHL, "Folie war offen", "4"),
                        tuple(ROHR, null, "4"));
    }

    @Test
    void groessteEingabenDesHandysPassen() {
        Long ls = lieferschein("LS-1");
        BigDecimal menge = new BigDecimal("999999.999");
        erfassung.speichere(max, ls, eingabe(ls, new PositionEingabe(null, "x".repeat(255), "y".repeat(20), menge, menge,
                BESCHAEDIGT, "z".repeat(500))));
        assertThat(gespeichert()).singleElement().satisfies(p -> {
            assertThat(zahl(p.getAngekommen())).isEqualTo("999999.999");
            assertThat(p.getBezeichnung()).hasSize(255);
            assertThat(p.getEinheit()).hasSize(20);
        });
    }

    @Test
    void ohneGelesenePositionenGehtAllesPasstUndErgaenzen() {
        Long eins = lieferschein("LS-1");
        Long zwei = lieferschein("LS-2");
        assertThat(erfassung.speichere(max, eins, allesPasst(eins)).positionen()).isEmpty();
        assertThat(erfassung.speichere(max, zwei,
                eingabe(zwei, new PositionEingabe(null, "Blech", null, null, null, BESCHAEDIGT, null))).positionen()).hasSize(1);
    }

    /** Beim erneuten Auslesen verschwinden die Zeilen des Lieferscheins. */
    @Test
    void kopieBleibtWennDerLieferscheinNeuGelesenWird() {
        Long ls = lieferschein("LS-1", ware(FLACHSTAHL, "4"));
        erfassung.speichere(max, ls, allesPasst(ls));
        tx.executeWithoutResult(s -> em.createQuery("DELETE FROM LieferantDokumentPosition").executeUpdate());
        assertThat(gespeichert()).singleElement().extracting(WareneingangPosition::getBezeichnung).isEqualTo(FLACHSTAHL);
    }

    // ===================== Wiederholen und gleichzeitig =====================

    @Test
    void derselbeVorgangLiefertDieselbeAntwort() {
        Long ls = zweiteLieferung();
        Eingabe eingabe = eingabe(ls, mangel(position(ls, ROHR), BESCHAEDIGT, null, null));
        KontrolleErgebnis erste = erfassung.speichere(max, ls, eingabe);
        einstellung.speichere(false);

        assertThat(erfassung.speichere(max, ls, eingabe)).isEqualTo(erste);
        assertThat(zaehle("WareneingangKontrolle")).isEqualTo(1);
        assertThat(zaehle("LieferantReklamation")).isEqualTo(1);
        einstellung.speichere(true);
        erwarte(HttpStatus.CONFLICT, SCHON, () -> erfassung.speichere(max, ls, allesPasst(ls)));
        erwarte(HttpStatus.CONFLICT, SCHON, () -> erfassung.speichere(erika, ls, eingabe));
        Long andere = lieferschein("LS-9");
        erwarte(HttpStatus.CONFLICT, "anderen Lieferung", () -> erfassung.speichere(max, andere, eingabe));
    }

    /** Netz weg nach dem Speichern, dann hat der Mitarbeiter noch etwas geändert: Die erste Fassung gilt. */
    @Test
    void derselbeVorgangMitAnderemInhaltLiefertDieErsteAntwort() {
        Long ls = zweiteLieferung();
        Eingabe zuerst = eingabe(ls, mangel(position(ls, ROHR), BESCHAEDIGT, null, "verbogen"));
        KontrolleErgebnis erste = erfassung.speichere(max, ls, zuerst);

        Eingabe geaendert = new Eingabe(zuerst.vorgangId(), "inzwischen anders", List.of(
                mangel(position(ls, FLACHSTAHL), MENGE_FALSCH, "1", "fehlt"),
                new PositionEingabe("L999999", null, null, null, null, null, null)));
        assertThat(erfassung.speichere(max, ls, geaendert)).isEqualTo(erste);

        assertThat(gespeichert()).filteredOn(p -> p.getMangel() != null).singleElement()
                .extracting(WareneingangPosition::getBemerkung).isEqualTo("verbogen");
        assertThat(zaehle("LieferantReklamation")).isEqualTo(1);
    }

    @Test
    void gleichzeitigGewinntGenauEine() throws Exception {
        Long ls = zweiteLieferung();
        Position rohr = position(ls, ROHR);
        List<Object> antworten = gleichzeitig(
                () -> erfassung.speichere(max, ls, eingabe(ls, mangel(rohr, BESCHAEDIGT, null, null))),
                () -> erfassung.speichere(erika, ls, eingabe(ls, mangel(rohr, BESCHAEDIGT, null, null))));

        assertThat(antworten).filteredOn(KontrolleErgebnis.class::isInstance).hasSize(1);
        assertThat(antworten).filteredOn(ResponseStatusException.class::isInstance).singleElement()
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(zaehle("LieferantReklamation")).isEqualTo(1);
    }

    @Test
    void derselbeVorgangGleichzeitigBekommtZweimalDieselbeAntwort() throws Exception {
        Long ls = lieferschein("LS-1", ware(ROHR, "4"));
        Eingabe eingabe = allesPasst(ls);
        List<Object> antworten = gleichzeitig(() -> erfassung.speichere(max, ls, eingabe),
                () -> erfassung.speichere(max, ls, eingabe));
        assertThat(antworten).hasSize(2).allMatch(KontrolleErgebnis.class::isInstance);
        assertThat(antworten.get(0)).isEqualTo(antworten.get(1));
    }

    @Test
    void neuGelesenerLieferscheinMitAltemSchluessel409() {
        Long ls = lieferschein("LS-1", ware(ROHR, "4"));
        PositionEingabe alt = mangel(position(ls, ROHR), BESCHAEDIGT, null, null);
        tx.executeWithoutResult(s -> {
            LieferantDokumentPosition vorher = em.createQuery("FROM LieferantDokumentPosition",
                    LieferantDokumentPosition.class).getSingleResult();
            LieferantDokumentPosition neu = new LieferantDokumentPosition();
            neu.setGeschaeftsdokument(vorher.getGeschaeftsdokument());
            neu.setPositionNr(2);
            neu.setBezeichnung(ROHR);
            em.remove(vorher);
            em.persist(neu);
        });
        erwarte(HttpStatus.CONFLICT, "Der Lieferschein wurde inzwischen neu gelesen. Bitte noch einmal prüfen.",
                () -> erfassung.speichere(max, ls, eingabe(ls, alt)));
        assertThat(zaehle("WareneingangKontrolle")).isZero();
    }

    // ===================== Rechte, Einstellung, Eingaben =====================

    @Test
    void rechteEinstellungUndFehlendeLieferung() {
        Long ls = lieferschein("LS-1");
        erwarte(HttpStatus.NOT_FOUND, "gibt es nicht mehr", () -> erfassung.speichere(max, 999_999L, allesPasst(999_999L)));
        einstellung.speichere(false);
        erwarte(HttpStatus.CONFLICT, "ausgeschaltet", () -> erfassung.speichere(max, ls, allesPasst(ls)));
        darf(LieferantDokumentTyp.RECHNUNG);
        erwarte(HttpStatus.FORBIDDEN, "Lieferscheine", () -> erfassung.speichere(max, ls, allesPasst(ls)));
        erwarte(HttpStatus.FORBIDDEN, "Lieferscheine", () -> erfassung.speichere(max, 999_999L, allesPasst(999_999L)));
    }

    @Test
    void ungueltigeEingaben400() {
        Long ls = lieferschein("LS-1", ware(ROHR, "4"));
        String rohr = position(ls, ROHR).schluessel();
        ungueltig(ls, null);
        ungueltig(ls, new Eingabe(null, stand(ls), List.of()));
        ungueltig(ls, new Eingabe(UUID.randomUUID(), stand(ls), null));
        ungueltig(ls, new Eingabe(UUID.randomUUID(), stand(ls), Collections.singletonList(null)));
        ungueltig(ls, new Eingabe(UUID.randomUUID(), stand(ls),
                Collections.nCopies(301, new PositionEingabe(null, "Blech", null, null, null, null, null))));
        for (String menge : List.of("-1", "1000001", "1e999999999", "1e-999999999")) {
            ungueltig(ls, eingabe(ls, new PositionEingabe(rohr, null, null, null, new BigDecimal(menge), null, null)));
            ungueltig(ls, eingabe(ls, new PositionEingabe(rohr, null, null, new BigDecimal(menge), null, null, null)));
        }
        ungueltig(ls, eingabe(ls, new PositionEingabe(rohr, null, null, null, null, MENGE_FALSCH, null)));
        ungueltig(ls, eingabe(ls, new PositionEingabe(null, " ", null, null, null, null, null)));
        ungueltig(ls, eingabe(ls, new PositionEingabe(rohr, null, null, null, null, null, "x".repeat(501))));
        ungueltig(ls, eingabe(ls, new PositionEingabe(rohr, "x".repeat(501), null, null, null, null, null)));
        ungueltig(ls, eingabe(ls, new PositionEingabe(rohr, null, "x".repeat(21), null, null, null, null)));
        PositionEingabe einmal = new PositionEingabe(rohr, null, null, null, null, null, null);
        ungueltig(ls, eingabe(ls, einmal, einmal));
        assertThat(zaehle("WareneingangKontrolle")).isZero();
    }

    @Test
    void schadhafterTextIstNurText() {
        Long ls = lieferschein("LS-1");
        String text = "<script>alert(1)</script>'; DROP TABLE wareneingang_kontrolle; --";
        erfassung.speichere(max, ls, eingabe(ls, new PositionEingabe(null, text, null, null, null, BESCHAEDIGT, text)));
        assertThat(gespeichert()).singleElement().extracting(WareneingangPosition::getBemerkung).isEqualTo(text);
    }

    // ===================== Hilfen =====================

    private void ungueltig(Long ls, Eingabe eingabe) {
        erwarte(HttpStatus.BAD_REQUEST, "", () -> erfassung.speichere(max, ls, eingabe));
    }

    /** Bestellt 10 Flachstahl und 4 Rohre, davon kamen 6 Flachstahl schon mit LS-1. */
    private Long zweiteLieferung() {
        Long ab = bestellung("AB-1", ware(FLACHSTAHL, "10"), ware(ROHR, "4"));
        verknuepfe(lieferschein("LS-1", ware(FLACHSTAHL, "6")), ab);
        Long ls = lieferschein("LS-2", ware(FLACHSTAHL, "4"), ware(ROHR, "4"));
        verknuepfe(ls, ab);
        return ls;
    }

    private List<WareneingangPosition> gespeichert() {
        return tx.execute(s -> em.createQuery("FROM WareneingangPosition ORDER BY kontrolle.id, positionNr",
                WareneingangPosition.class).getResultList());
    }

    private static List<Object> gleichzeitig(Callable<?> a, Callable<?> b) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        List<Object> antworten = new ArrayList<>();
        try (var threads = Executors.newFixedThreadPool(2)) {
            List<Future<Object>> laeufe = List.of(a, b).stream().map(aufruf -> threads.submit(() -> {
                start.await();
                try {
                    return (Object) aufruf.call();
                } catch (RuntimeException e) {
                    return e;
                }
            })).toList();
            for (Future<Object> lauf : laeufe) {
                antworten.add(lauf.get());
            }
        }
        return antworten;
    }

    private static String zahl(BigDecimal wert) {
        return wert == null ? null : wert.stripTrailingZeros().toPlainString();
    }
}
