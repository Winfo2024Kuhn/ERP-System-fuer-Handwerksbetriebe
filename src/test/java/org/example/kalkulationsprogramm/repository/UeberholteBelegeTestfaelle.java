package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.ANGEBOT;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.service.LieferantDokumentKette;
import org.example.kalkulationsprogramm.service.fassung.Fassungen;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisBelegTestdaten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * Welcher Beleg ist überholt? Die Regel steht zweimal im Programm: in Java ({@link Fassungen}) und für Abfragen
 * ({@link UeberholteBelege}). Jeder Fall prüft beide gegen dieselbe Erwartung, auf H2 und auf PostgreSQL.
 */
@Transactional
abstract class UeberholteBelegeTestfaelle {

    private static final LocalDate TAG = LocalDate.of(2026, 9, 1);

    @Autowired EntityManager em;
    @Autowired LieferantDokumentErsetzungRepository ersetzungen;

    private PreisBelegTestdaten daten;
    private Lieferanten lieferant;

    @BeforeEach
    void lieferantAnlegen() {
        daten = new PreisBelegTestdaten(em);
        lieferant = daten.lieferant("Muster Stahl KG");
    }

    private LieferantDokument beleg(LieferantDokumentTyp typ, String nummer, LocalDate datum) {
        LieferantDokument d = daten.beleg(lieferant, typ, nummer, datum);
        em.flush();
        return d;
    }

    private LieferantDokument ab(String nummer, LocalDate datum) {
        return beleg(AUFTRAGSBESTAETIGUNG, nummer, datum);
    }

    private static void verknuepfe(LieferantDokument von, LieferantDokument auf) {
        von.getVerknuepfteDokumente().add(auf);
    }

    private void bestaetige(LieferantDokument neu, LieferantDokument alt) {
        em.persist(new LieferantDokumentErsetzung(neu.getId(), alt.getId(), ErsetzungsEntscheidung.NEUE_VERSION, null,
                false));
    }

    private void ueberholt(LieferantDokument... erwartet) {
        em.flush();
        em.clear();
        Set<Long> ids = Arrays.stream(erwartet).map(LieferantDokument::getId)
                .collect(Collectors.toCollection(TreeSet::new));
        assertThat(nachJava()).as("Fassungen (Java)").isEqualTo(ids);
        assertThat(nachAbfrage()).as("UeberholteBelege (SQL)").isEqualTo(ids);
    }

    private Set<Long> nachJava() {
        List<LieferantDokument> alle = em.createQuery("FROM LieferantDokument d WHERE d.lieferant.id = :id",
                LieferantDokument.class).setParameter("id", lieferant.getId()).getResultList();
        Set<Long> ergebnis = new TreeSet<>();
        for (LieferantDokument d : alle) {
            List<LieferantDokument> kette = LieferantDokumentKette.sammle(d);
            ergebnis.addAll(Fassungen.nachfolgerVon(kette,
                    ersetzungen.bestaetigte(kette.stream().map(LieferantDokument::getId).toList())).keySet());
        }
        return ergebnis;
    }

    private Set<Long> nachAbfrage() {
        List<?> ids = em.createNativeQuery("SELECT d.id FROM lieferant_dokument d WHERE d.lieferant_id = :id AND NOT "
                + UeberholteBelege.GILT_NOCH_SQL).setParameter("id", lieferant.getId()).getResultList();
        return ids.stream().map(id -> ((Number) id).longValue()).collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    @DisplayName("Gleiche Nummer: das spätere Datum gilt, bei gleichem Datum der spätere Eingang")
    void gleicheNummer() {
        var alt = ab("1184", TAG);
        var mitte = ab("1184", TAG.plusDays(3));
        var neu = ab("1184", TAG.plusDays(3));
        verknuepfe(mitte, alt);
        verknuepfe(neu, mitte);

        ueberholt(alt, mitte);
    }

    @Test
    @DisplayName("Datum nachträglich korrigiert: das Datum entscheidet, nicht die Richtung der Verknüpfung")
    void korrigiertesDatum() {
        var erste = ab("1184", TAG);
        var zweite = ab("1184", TAG.plusDays(3));
        verknuepfe(zweite, erste);
        erste.getGeschaeftsdaten().setDokumentDatum(TAG.plusDays(9));

        ueberholt(zweite);
    }

    @Test
    @DisplayName("Die älteste von dreien wird durch eine Korrektur die neueste")
    void korrigiertesDatumBeiDreien() {
        var erste = ab("1184", TAG);
        var zweite = ab("1184", TAG.plusDays(3));
        var dritte = ab("1184", TAG.plusDays(5));
        verknuepfe(zweite, erste);
        verknuepfe(dritte, zweite);
        erste.getGeschaeftsdaten().setDokumentDatum(TAG.plusDays(9));

        ueberholt(zweite, dritte);
    }

    @Test
    @DisplayName("Mittlere Fassung gelöscht: Der gemeinsame Lieferschein hält die beiden anderen zusammen")
    void geloeschteMitteMitLieferschein() {
        var erste = ab("1184", TAG);
        var zweite = ab("1184", TAG.plusDays(3));
        var dritte = ab("1184", TAG.plusDays(5));
        var ls = beleg(LIEFERSCHEIN, "LS-1", TAG.plusDays(7));
        verknuepfe(zweite, erste);
        verknuepfe(dritte, zweite);
        verknuepfe(ls, erste);
        verknuepfe(ls, dritte);
        em.flush();
        dritte.getVerknuepfteDokumente().clear();
        zweite.getVerknuepfteDokumente().clear();
        em.flush();
        em.remove(zweite);

        ueberholt(erste);
    }

    @Test
    @DisplayName("Mittlere Fassung gelöscht und sonst nichts Gemeinsames: zwei Bestellungen, beide gelten")
    void geloeschteMitteOhneVerbindung() {
        ab("1184", TAG);
        ab("1184", TAG.plusDays(5));

        ueberholt();
    }

    @Test
    @DisplayName("Fehlt einer Fassung das Datum, entscheidet für alle der Eingang")
    void ohneDatum() {
        var ohne = ab("1184", null);
        var spaeter = ab("1184", TAG.plusDays(9));
        var zuletzt = ab("1184", TAG);
        verknuepfe(spaeter, ohne);
        verknuepfe(zuletzt, spaeter);

        ueberholt(ohne, spaeter);
    }

    @Test
    @DisplayName("Leerraum jeder Art und Groß-/Kleinschreibung in der Nummer sind egal")
    void leerraum() {
        List<LieferantDokument> fassungen = new ArrayList<>();
        for (String nummer : List.of("AB 1184", "ab\t1184", "AB\n1184", "Ab\r\n1184", " AB1184 ")) {
            var naechste = ab(nummer, TAG.plusDays(fassungen.size()));
            if (!fassungen.isEmpty()) {
                verknuepfe(naechste, fassungen.getLast());
            }
            fassungen.add(naechste);
        }

        ueberholt(fassungen.subList(0, 4).toArray(LieferantDokument[]::new));
    }

    @Test
    @DisplayName("Leere Nummer, andere Art und Rechnungen ersetzen nichts")
    void keineFassungen() {
        var ab = ab("1184", TAG);
        verknuepfe(ab, beleg(ANGEBOT, "1184", TAG.minusDays(5)));
        verknuepfe(ab("1190", TAG.plusDays(1)), ab);
        verknuepfe(ab(" \t", TAG), ab);
        verknuepfe(ab("", TAG.plusDays(2)), ab);
        verknuepfe(ab(null, TAG.plusDays(2)), ab);
        var rechnung = beleg(RECHNUNG, "RE-1", TAG);
        verknuepfe(rechnung, ab);
        verknuepfe(beleg(RECHNUNG, "RE-1", TAG.plusDays(1)), rechnung);

        ueberholt();
    }

    @Test
    @DisplayName("Bestätigt: 1184, 1201, 1215; auch die erste Fassung von 1201 ist dann überholt")
    void bestaetigt() {
        var ab1184 = ab("1184", TAG);
        var ab1201 = ab("1201", TAG.plusDays(1));
        var ab1201neu = ab("1201", TAG.plusDays(2));
        var ab1215 = ab("1215", TAG.plusDays(3));
        verknuepfe(ab1201, ab1184);
        bestaetige(ab1201, ab1184);
        verknuepfe(ab1201neu, ab1201);
        verknuepfe(ab1215, ab1201neu);
        bestaetige(ab1215, ab1201neu);

        ueberholt(ab1184, ab1201, ab1201neu);
    }

    @Test
    @DisplayName("Bestätigt, danach war es doch keine Auftragsbestätigung: die alte gilt wieder")
    void bestaetigtDannArtwechsel() {
        var alt = ab("1184", TAG);
        var neu = ab("1201", TAG.plusDays(1));
        verknuepfe(neu, alt);
        bestaetige(neu, alt);
        neu.setTyp(ANGEBOT);

        ueberholt();
    }

    @Test
    @DisplayName("Bestätigt, aber nicht mehr verbunden: beide gelten")
    void bestaetigtOhneVerbindung() {
        bestaetige(ab("1201", TAG.plusDays(1)), ab("1184", TAG));

        ueberholt();
    }

    @Test
    @DisplayName("Die Bestätigung geht vor dem Datum, auch bei drei Fassungen gleicher Nummer")
    void bestaetigungGehtVorDatum() {
        var erste = ab("1184", TAG);
        var zweite = ab("1184", TAG.plusDays(3));
        verknuepfe(zweite, erste);
        bestaetige(erste, zweite);
        ueberholt(zweite);

        var dritte = ab("1184", TAG.plusDays(5));
        verknuepfe(dritte, em.find(LieferantDokument.class, zweite.getId()));
        ueberholt(erste, zweite);
    }
}
