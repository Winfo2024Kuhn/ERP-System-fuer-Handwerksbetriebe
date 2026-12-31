package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.KostenstellenTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Filter;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.JahresSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.LieferantSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.MonatsSumme;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Quelle;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sicht;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sortierung;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Summe;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Zeile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * Testfälle für die Buchungen einer Kostenstelle ({@link KostenstellenBuchungRepositoryErweiterung}).
 * Dieselben Fälle laufen auf H2 ({@link KostenstellenBuchungRepositoryTest}) und gegen echtes
 * PostgreSQL ({@link DatenbankKompatibilitaetKostenstellenBuchungenTest}).
 *
 * <p>{@code @Transactional} steht hier, weil Spring die Annotation an der Klasse sucht, die die
 * Testmethode deklariert – die von {@code @DataJpaTest} an der Unterklasse reicht dafür nicht.</p>
 */
@Transactional
abstract class KostenstellenBuchungenTestfaelle {

    static final Sicht ALLES = new Sicht(EnumSet.allOf(LieferantDokumentTyp.class), true);

    @Autowired KostenstelleRepository repo;
    @Autowired EntityManager em;

    Kostenstelle ks;
    Lieferanten muster;

    @BeforeEach
    void grunddaten() {
        ks = kostenstelle("Fuhrpark");
        muster = lieferant("Muster GmbH");
    }

    // ---------- Abbildung der drei Quellen ----------

    @Test
    @DisplayName("Alle drei Quellen kommen mit ihren Feldern")
    void dreiQuellenMitFeldern() {
        LieferantDokumentProjektAnteil dok = dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG,
                LocalDate.of(2026, 3, 14), "RE-4711", "300.00", 50, 1, null);
        dok.setBeschreibung("Reifen");
        Beleg gesplittet = beleg(muster, LocalDate.of(2026, 2, 1), "B-1", "200.00");
        BelegKostenstellenAnteil split = split(ks, gesplittet, "80.00", null, 1, null);
        Beleg direkt = beleg(null, LocalDate.of(2026, 1, 5), "B-2", "10.00");
        direkt.setBeschreibung("Parkschein");
        direkt.setKostenstelle(ks);
        fertig();

        List<Zeile> zeilen = repo.findeBuchungen(ALLES, alle(ks), Sortierung.DATUM_AB, 0, 50);

        assertThat(zeilen).extracting(Zeile::quelle)
                .containsExactly("LIEFERANT_DOKUMENT", "BELEG_SPLIT", "BELEG_DIREKT");
        Zeile z = zeilen.get(0);
        assertThat(z.id()).isEqualTo(dok.getId());
        assertThat(z.datum()).isEqualTo(LocalDate.of(2026, 3, 14));
        assertThat(z.lieferantId()).isEqualTo(muster.getId());
        assertThat(z.lieferantName()).isEqualTo(muster.getLieferantenname());
        assertThat(z.nummer()).isEqualTo("RE-4711");
        assertThat(z.beschreibung()).isEqualTo("Reifen");
        assertThat(z.betrag()).isEqualByComparingTo("300.00");
        assertThat(z.betragImZeitraum()).isEqualByComparingTo("300.00");
        assertThat(z.prozent()).isEqualTo(50);
        assertThat(z.streckungJahre()).isEqualTo(1);
        assertThat(z.dokumentTyp()).isEqualTo("RECHNUNG");
        assertThat(z.dokumentId()).isEqualTo(dok.getDokument().getId());
        assertThat(z.belegId()).isNull();
        assertThat(z.dateiName()).isEqualTo("rechnung.pdf");
        assertThat(z.hatDatei()).isTrue();

        Zeile s = zeilen.get(1);
        assertThat(s.id()).isEqualTo(split.getId());
        assertThat(s.belegId()).isEqualTo(gesplittet.getId());
        assertThat(s.dokumentId()).isNull();
        assertThat(s.dokumentTyp()).isNull();
        assertThat(s.prozent()).isNull();
        assertThat(s.betrag()).isEqualByComparingTo("80.00");
        assertThat(s.nummer()).isEqualTo("B-1");
        assertThat(s.mimeType()).isEqualTo("application/pdf");

        Zeile d = zeilen.get(2);
        assertThat(d.id()).isEqualTo(direkt.getId());
        assertThat(d.belegId()).isEqualTo(direkt.getId());
        assertThat(d.lieferantId()).isNull();
        assertThat(d.lieferantName()).isNull();
        assertThat(d.prozent()).isEqualTo(100);
        assertThat(d.beschreibung()).isEqualTo("Parkschein");
        assertThat(d.betrag()).isEqualByComparingTo("10.00");
        assertThat(d.hatDatei()).isTrue();
    }

    @Test
    @DisplayName("Beleg mit Privatanteil zählt nur mit dem Firmenanteil; ohne Netto gilt Brutto")
    void belegFirmenanteilUndBruttoRueckfall() {
        Beleg misch = beleg(null, LocalDate.of(2026, 1, 5), "B-1", "100.00");
        misch.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
        misch.setBetragFirmaNetto(new BigDecimal("40.00"));
        misch.setKostenstelle(ks);
        Beleg nurBrutto = beleg(null, LocalDate.of(2026, 1, 6), "B-2", null);
        nurBrutto.setBetragBrutto(new BigDecimal("11.90"));
        nurBrutto.setKostenstelle(ks);
        fertig();

        assertThat(repo.findeBuchungen(ALLES, alle(ks), Sortierung.DATUM_AUF, 0, 50)).extracting(Zeile::betrag)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("40.00"), new BigDecimal("11.90"));
    }

    @Test
    @DisplayName("Dokument ohne ausgelesene Daten: kein Datum, zählt in keinem Jahr, aber in „alle Jahre“")
    void dokumentOhneGeschaeftsdaten() {
        LieferantDokument dok = dokument(muster, LieferantDokumentTyp.RECHNUNG);
        anteil(ks, dok, "50.00", 100, 1, null);
        fertig();

        assertThat(repo.findeBuchungen(ALLES, alle(ks), Sortierung.DATUM_AB, 0, 50)).singleElement()
                .satisfies(z -> {
                    assertThat(z.datum()).isNull();
                    assertThat(z.nummer()).isNull();
                });
        assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, 2026, null)).anzahl()).isZero();
        assertThat(repo.zaehleBuchungenOhneDatum(ALLES, ks.getId())).isEqualTo(1);
    }

    // ---------- Zeitraum und Kostenstreckung ----------

    @Test
    @DisplayName("Streckung: gleiche Summen wie die bisherige Rechnung im Speicher, für alle Fälle")
    void streckungWieBisherImSpeicher() {
        record Fall(LocalDate datum, BigDecimal betrag, Integer jahre, Integer start) {
        }
        List<Fall> faelle = new ArrayList<>();
        Integer[] startJahre = { null, 2024, 2025, 2026 };
        Integer[] streckungen = { 1, 0, 3, 7 };
        LocalDate[] daten = { LocalDate.of(2025, 5, 4), LocalDate.of(2026, 5, 31), LocalDate.of(2026, 12, 1), null };
        for (Integer start : startJahre) {
            for (Integer jahre : streckungen) {
                for (LocalDate datum : daten) {
                    Fall f = new Fall(datum, new BigDecimal("1000.00"), jahre, start);
                    faelle.add(f);
                    dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, datum, null, "1000.00", 100, jahre, start);
                }
            }
        }
        faelle.add(new Fall(LocalDate.of(2026, 5, 1), null, 1, null));
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 5, 1), null, null, 100, 1, null);
        fertig();

        for (int jahr = 2023; jahr <= 2033; jahr++) {
            for (Integer monat : new Integer[] { null, 5, 12, 1 }) {
                BigDecimal erwartet = BigDecimal.ZERO;
                long anzahl = 0;
                for (Fall f : faelle) {
                    // die Regel, wie sie bis Dezember 2026 im BestellungsUebersichtController stand
                    if (f.datum == null || f.betrag == null
                            || (monat != null && f.datum.getMonthValue() != monat)) {
                        continue;
                    }
                    int jahre = f.jahre != null && f.jahre >= 1 ? f.jahre : 1;
                    int start = f.start != null ? f.start : f.datum.getYear();
                    BigDecimal anteil = jahre <= 1 ? f.betrag
                            : f.betrag.divide(BigDecimal.valueOf(jahre), 2, RoundingMode.HALF_UP);
                    if (jahr >= start && jahr < start + jahre) {
                        erwartet = erwartet.add(anteil);
                        anzahl++;
                    }
                }
                Summe summe = repo.summiereBuchungen(ALLES, zeitraum(ks, jahr, monat));
                assertThat(summe.summe()).as("Summe %d/%s", jahr, monat).isEqualByComparingTo(erwartet);
                assertThat(summe.anzahl()).as("Anzahl %d/%s", jahr, monat).isEqualTo(anzahl);
            }
        }
    }

    @Test
    @DisplayName("3.000 € über 3 Jahre ab 2026: je 1.000 € in 2026–2028, Monat = Monat des Dokumentdatums")
    void streckungZaehltInJedemJahrMitJahresanteil() {
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 5, 4), "RE-1", "3000.00", 100, 3,
                2026);
        fertig();

        for (int jahr = 2026; jahr <= 2028; jahr++) {
            assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, jahr, null)).summe())
                    .isEqualByComparingTo("1000.00");
            assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, jahr, 5)).summe()).isEqualByComparingTo("1000.00");
            assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, jahr, 6)).summe()).isEqualByComparingTo("0");
        }
        assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, 2025, null)).anzahl()).isZero();
        assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, 2029, null)).anzahl()).isZero();

        Zeile zeile = repo.findeBuchungen(ALLES, zeitraum(ks, 2027, null), Sortierung.DATUM_AB, 0, 10).get(0);
        assertThat(zeile.betrag()).isEqualByComparingTo("3000.00");
        assertThat(zeile.betragImZeitraum()).isEqualByComparingTo("1000.00");
        assertThat(zeile.streckungJahre()).isEqualTo(3);
        assertThat(zeile.streckungStartJahr()).isEqualTo(2026);
        // ohne Jahr: der ganze Betrag
        assertThat(repo.findeBuchungen(ALLES, alle(ks), Sortierung.DATUM_AB, 0, 10).get(0).betragImZeitraum())
                .isEqualByComparingTo("3000.00");
    }

    @Test
    @DisplayName("Gutschriften mindern die Kostenstelle, auch ältere mit positivem Betrag und gestreckte")
    void gutschriftenMindern() {
        LocalDate tag = LocalDate.of(2026, 5, 4);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, tag, "RE-1", "1000.00", 100, 1, 2026);
        dokAnteil(ks, muster, LieferantDokumentTyp.GUTSCHRIFT, tag, "GU-1", "-200.00", 100, 1, 2026);
        dokAnteil(ks, muster, LieferantDokumentTyp.GUTSCHRIFT, tag, "GU-ALT", "50.00", 100, 1, 2026);
        dokAnteil(ks, muster, LieferantDokumentTyp.GUTSCHRIFT, tag, "GU-2", "-300.00", 100, 3, 2026);
        fertig();

        assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, 2026, null)).summe()).isEqualByComparingTo("650.00");
        assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, 2027, null)).summe()).isEqualByComparingTo("-100.00");
    }

    @Test
    @DisplayName("Jahresanteil wird kaufmännisch auf Cent gerundet")
    void jahresanteilGerundet() {
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 5, 4), null, "100.00", 100, 3, 2026);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 5, 4), null, "0.05", 100, 2, 2026);
        fertig();

        // 33,33 + 0,03 (0,025 aufgerundet)
        assertThat(repo.summiereBuchungen(ALLES, zeitraum(ks, 2026, null)).summe()).isEqualByComparingTo("33.36");
    }

    @Test
    @DisplayName("Ohne Jahr: alle Buchungen samt denen ohne Datum; Summe über die ganzen Beträge")
    void ohneJahrAlles() {
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2024, 1, 1), null, "10.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, null, null, "5.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1), null, null, 100, 1, null);
        fertig();

        Summe summe = repo.summiereBuchungen(ALLES, alle(ks));
        assertThat(summe.anzahl()).isEqualTo(3);
        assertThat(summe.summe()).isEqualByComparingTo("15.00");
        // ohne Betrag: 0 statt leer
        assertThat(repo.findeBuchungen(ALLES, alle(ks), Sortierung.BETRAG_AUF, 0, 10).get(0).betrag())
                .isEqualByComparingTo("0");
        assertThat(repo.zaehleBuchungenOhneDatum(ALLES, ks.getId())).isEqualTo(1);
    }

    // ---------- Seiten, Sortierung ----------

    @Test
    @DisplayName("Zweite Seite liefert andere Einträge; Anzahl und Summe gelten für alle Treffer")
    void seiten() {
        for (int i = 1; i <= 30; i++) {
            dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1).plusDays(i % 7), "RE-" + i,
                    "10.00", 100, 1, null);
        }
        fertig();

        List<Zeile> erste = repo.findeBuchungen(ALLES, zeitraum(ks, 2026, null), Sortierung.DATUM_AB, 0, 25);
        List<Zeile> zweite = repo.findeBuchungen(ALLES, zeitraum(ks, 2026, null), Sortierung.DATUM_AB, 25, 25);

        assertThat(erste).hasSize(25);
        assertThat(zweite).hasSize(5);
        List<Long> ids = new ArrayList<>(erste.stream().map(Zeile::id).toList());
        ids.addAll(zweite.stream().map(Zeile::id).toList());
        assertThat(ids).doesNotHaveDuplicates().hasSize(30);
        Summe summe = repo.summiereBuchungen(ALLES, zeitraum(ks, 2026, null));
        assertThat(summe.anzahl()).isEqualTo(30);
        assertThat(summe.summe()).isEqualByComparingTo("300.00");
    }

    @Test
    @DisplayName("Sortierung nach Datum und Betrag, ohne Datum beim Absteigen zuletzt")
    void sortierungen() {
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1), "A", "30.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 3, 1), "B", "10.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, null, "C", "20.00", 100, 1, null);
        fertig();

        assertThat(nummern(Sortierung.DATUM_AB)).containsExactly("B", "A", "C");
        assertThat(nummern(Sortierung.DATUM_AUF)).containsExactly("C", "A", "B");
        assertThat(nummern(Sortierung.BETRAG_AB)).containsExactly("A", "C", "B");
        assertThat(nummern(Sortierung.BETRAG_AUF)).containsExactly("B", "C", "A");
    }

    private List<String> nummern(Sortierung sortierung) {
        return repo.findeBuchungen(ALLES, alle(ks), sortierung, 0, 10).stream().map(Zeile::nummer).toList();
    }

    // ---------- Filter ----------

    @Test
    @DisplayName("Suche: Groß-/Kleinschreibung egal, in Lieferant, Nummer und Beschreibung; % und _ wörtlich")
    void suche() {
        Lieferanten anderer = lieferant("Beispiel AG");
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1), "RE-1", "1.00", 100, 1, null);
        dokAnteil(ks, anderer, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 2), "XY-77", "1.00", 100, 1, null);
        dokAnteil(ks, anderer, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 3), "RE-3", "1.00", 100, 1, null)
                .setBeschreibung("50% Rabatt_Aktion");
        fertig();

        assertThat(gefunden("muster gmbh")).containsExactly("RE-1");
        assertThat(gefunden("xy-7")).containsExactly("XY-77");
        assertThat(gefunden("RABATT")).containsExactly("RE-3");
        assertThat(gefunden("50%")).containsExactly("RE-3");
        assertThat(gefunden("t_a")).containsExactly("RE-3");
        assertThat(gefunden("5_%")).isEmpty();
        assertThat(gefunden("%")).containsExactly("RE-3");
    }

    @Test
    @DisplayName("SQL-Injection im Suchbegriff findet nichts und zerstört nichts")
    void sucheSqlInjection() {
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1), "RE-1", "1.00", 100, 1, null);
        fertig();

        assertThat(gefunden("'; DROP TABLE firma_kostenstelle; --")).isEmpty();
        assertThat(gefunden("' OR '1'='1")).isEmpty();
        assertThat(gefunden("\\")).isEmpty();
        assertThat(repo.findeBuchungen(ALLES, alle(ks), Sortierung.DATUM_AB, 0, 10)).hasSize(1);
    }

    private List<String> gefunden(String suche) {
        Filter filter = new Filter(ks.getId(), null, null, suche, null, null);
        List<String> nummern = repo.findeBuchungen(ALLES, filter, Sortierung.DATUM_AUF, 0, 50).stream()
                .map(Zeile::nummer).toList();
        assertThat(repo.summiereBuchungen(ALLES, filter).anzahl()).isEqualTo(nummern.size());
        return nummern;
    }

    @Test
    @DisplayName("Filter nach Lieferant und nach Art der Buchung")
    void lieferantUndQuelle() {
        Lieferanten anderer = lieferant("Beispiel AG");
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1), "DOK", "1.00", 100, 1, null);
        split(ks, beleg(anderer, LocalDate.of(2026, 1, 2), "SPLIT", "5.00"), "2.00", null, 1, null);
        beleg(muster, LocalDate.of(2026, 1, 3), "DIREKT", "4.00").setKostenstelle(ks);
        fertig();

        assertThat(nummern(new Filter(ks.getId(), null, null, null, muster.getId(), null)))
                .containsExactlyInAnyOrder("DOK", "DIREKT");
        assertThat(nummern(new Filter(ks.getId(), null, null, null, Long.MAX_VALUE, null))).isEmpty();
        assertThat(nummern(new Filter(ks.getId(), null, null, null, null, Quelle.LIEFERANTENRECHNUNG)))
                .containsExactly("DOK");
        assertThat(nummern(new Filter(ks.getId(), null, null, null, null, Quelle.BELEG)))
                .containsExactlyInAnyOrder("SPLIT", "DIREKT");
        assertThat(nummern(new Filter(ks.getId(), 2026, 1, "direkt", muster.getId(), Quelle.BELEG)))
                .containsExactly("DIREKT");
    }

    private List<String> nummern(Filter filter) {
        return repo.findeBuchungen(ALLES, filter, Sortierung.DATUM_AB, 0, 50).stream().map(Zeile::nummer).toList();
    }

    @Test
    @DisplayName("Andere Kostenstellen und Projekt-Anteile bleiben draußen")
    void nurDieseKostenstelle() {
        Kostenstelle andere = kostenstelle("Werkstatt");
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1), "MEINE", "1.00", 100, 1, null);
        dokAnteil(andere, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1), "FREMD", "1.00", 100, 1,
                null);
        beleg(muster, LocalDate.of(2026, 1, 3), "FREMD-B", "4.00").setKostenstelle(andere);
        fertig();

        assertThat(nummern(alle(ks))).containsExactly("MEINE");
        assertThat(repo.findeBuchungen(ALLES, alle(Long.MAX_VALUE), Sortierung.DATUM_AB, 0, 10)).isEmpty();
        assertThat(repo.findeBuchungen(ALLES, alle(-1L), Sortierung.DATUM_AB, 0, 10)).isEmpty();
    }

    // ---------- Rechte und Ausschlüsse ----------

    @Test
    @DisplayName("Ohne Belegrecht fehlen Belege; nicht sichtbare Dokumenttypen fehlen; ganz ohne Rechte: nichts")
    void rechte() {
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, 1), "RECHNUNG", "1.00", 100, 1,
                null);
        dokAnteil(ks, muster, LieferantDokumentTyp.LIEFERSCHEIN, LocalDate.of(2026, 1, 1), "LIEFERSCHEIN", "2.00",
                100, 1, null);
        split(ks, beleg(muster, LocalDate.of(2026, 1, 2), "SPLIT", "5.00"), "4.00", null, 1, null);
        beleg(muster, LocalDate.of(2026, 1, 3), "DIREKT", "8.00").setKostenstelle(ks);
        fertig();

        Sicht ohneBelege = new Sicht(EnumSet.allOf(LieferantDokumentTyp.class), false);
        Sicht nurLieferscheine = new Sicht(EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN), false);
        Sicht nurBelege = new Sicht(Set.of(), true);
        Sicht nichts = new Sicht(Set.of(), false);
        Filter jahr = zeitraum(ks, 2026, null);

        assertThat(nummern(ohneBelege, jahr)).containsExactlyInAnyOrder("RECHNUNG", "LIEFERSCHEIN");
        assertThat(repo.summiereBuchungen(ohneBelege, jahr).summe()).isEqualByComparingTo("3.00");
        assertThat(nummern(nurLieferscheine, jahr)).containsExactly("LIEFERSCHEIN");
        assertThat(repo.jahresSummenJeKostenstelle(nurLieferscheine, 2026, null)).filteredOn(
                s -> s.kostenstelleId() == ks.getId()).singleElement()
                .satisfies(s -> assertThat(s.summe()).isEqualByComparingTo("2.00"));
        assertThat(nummern(nurBelege, jahr)).containsExactlyInAnyOrder("SPLIT", "DIREKT");
        assertThat(repo.groessteLieferanten(ohneBelege, jahr, 5)).singleElement()
                .satisfies(l -> assertThat(l.summe()).isEqualByComparingTo("3.00"));
        assertThat(repo.monatsSummen(nurLieferscheine, ks.getId(), 2026)).singleElement()
                .satisfies(m -> assertThat(m.summe()).isEqualByComparingTo("2.00"));

        assertThat(nummern(nichts, jahr)).isEmpty();
        assertThat(repo.summiereBuchungen(nichts, jahr)).satisfies(s -> {
            assertThat(s.anzahl()).isZero();
            assertThat(s.summe()).isEqualByComparingTo("0");
        });
        assertThat(repo.monatsSummen(nichts, ks.getId(), 2026)).isEmpty();
        assertThat(repo.groessteLieferanten(nichts, jahr, 5)).isEmpty();
        assertThat(repo.zaehleBuchungenOhneDatum(nichts, ks.getId())).isZero();
        assertThat(repo.jahresSummenJeKostenstelle(nichts, 2026, null)).isEmpty();
        // Art „Lieferantenrechnung“ gewählt, aber nur Belege sichtbar
        assertThat(nummern(nurBelege, new Filter(ks.getId(), null, null, null, null, Quelle.LIEFERANTENRECHNUNG)))
                .isEmpty();
    }

    private List<String> nummern(Sicht sicht, Filter filter) {
        return repo.findeBuchungen(sicht, filter, Sortierung.DATUM_AB, 0, 50).stream().map(Zeile::nummer).toList();
    }

    @Test
    @DisplayName("Verworfene Belege und Belege, die schon als Lieferantenrechnung zählen, bleiben draußen")
    void ausschluesse() {
        Beleg verworfen = beleg(muster, LocalDate.of(2026, 1, 1), "VERWORFEN", "1.00");
        verworfen.setStatus(BelegStatus.VERWORFEN);
        verworfen.setKostenstelle(ks);
        Beleg verworfenSplit = beleg(muster, LocalDate.of(2026, 1, 1), "VERWORFEN-SPLIT", "1.00");
        verworfenSplit.setStatus(BelegStatus.VERWORFEN);
        split(ks, verworfenSplit, "1.00", null, 1, null);

        Beleg alsRechnung = beleg(muster, LocalDate.of(2026, 1, 1), "ALS-RECHNUNG", "1.00");
        alsRechnung.setKostenstelle(ks);
        dokument(muster, LieferantDokumentTyp.RECHNUNG).setBeleg(alsRechnung);
        Beleg alsRechnungSplit = beleg(muster, LocalDate.of(2026, 1, 1), "ALS-RECHNUNG-SPLIT", "1.00");
        split(ks, alsRechnungSplit, "1.00", null, 1, null);
        dokument(muster, LieferantDokumentTyp.GUTSCHRIFT).setBeleg(alsRechnungSplit);

        Beleg alsLieferschein = beleg(muster, LocalDate.of(2026, 1, 2), "ALS-LIEFERSCHEIN", "1.00");
        alsLieferschein.setKostenstelle(ks);
        dokument(muster, LieferantDokumentTyp.LIEFERSCHEIN).setBeleg(alsLieferschein);

        // Ungeprüfte Rechnung oder Gutschrift: Ihre Kosten bekommt erst das Dokument, das beim Prüfen entsteht.
        for (LieferantDokumentTyp art : new LieferantDokumentTyp[] {null, LieferantDokumentTyp.SONSTIG,
                LieferantDokumentTyp.RECHNUNG, LieferantDokumentTyp.GUTSCHRIFT}) {
            ungeprueft(art, muster, "UNGEPRUEFT").setKostenstelle(ks);
            split(ks, ungeprueft(art, muster, "UNGEPRUEFT-SPLIT"), "1.00", null, 1, null);
        }
        ungeprueft(null, null, "OHNE-ART").setKostenstelle(ks);
        split(ks, ungeprueft(LieferantDokumentTyp.BELEG, muster, "BON"), "1.00", null, 1, null);

        // direkte Kostenstelle UND Aufteilung: nur die Aufteilung zählt
        Beleg beides = beleg(muster, LocalDate.of(2026, 1, 3), "BEIDES", "10.00");
        beides.setKostenstelle(ks);
        split(ks, beides, "6.00", null, 1, null);
        fertig();

        List<Zeile> zeilen = repo.findeBuchungen(ALLES, alle(ks), Sortierung.DATUM_AB, 0, 50);
        assertThat(zeilen).extracting(Zeile::nummer).containsExactly("BEIDES", "ALS-LIEFERSCHEIN", "BON", "OHNE-ART");
        assertThat(zeilen.get(0).quelle()).isEqualTo("BELEG_SPLIT");
        assertThat(zeilen.get(0).betrag()).isEqualByComparingTo("6.00");
    }

    // ---------- Kennzahlen ----------

    @Test
    @DisplayName("Monatssummen mit Vorjahr; der Monat ist der des Dokumentdatums")
    void monatsSummen() {
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 3, 1), null, "100.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 3, 31), null, "50.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2025, 3, 9), null, "80.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2025, 11, 9), null, "900.00", 100, 3, 2025);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2020, 7, 9), null, "7.00", 100, 1, null);
        fertig();

        List<MonatsSumme> monate = repo.monatsSummen(ALLES, ks.getId(), 2026);

        assertThat(monate).extracting(MonatsSumme::monat).containsExactly(3, 11);
        assertThat(monate.get(0).summe()).isEqualByComparingTo("150.00");
        assertThat(monate.get(0).summeVorjahr()).isEqualByComparingTo("80.00");
        assertThat(monate.get(1).summe()).isEqualByComparingTo("300.00");
        assertThat(monate.get(1).summeVorjahr()).isEqualByComparingTo("300.00");
    }

    @Test
    @DisplayName("Größte Lieferanten im Zeitraum: höchstens so viele wie verlangt, ohne Lieferant als ein Eintrag")
    void groessteLieferanten() {
        for (int i = 1; i <= 6; i++) {
            Lieferanten l = lieferant("Lieferant " + i);
            dokAnteil(ks, l, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 1, i), null, i + "00.00", 100, 1,
                    null);
        }
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 2, 1), null, "400.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 2, 2), null, "400.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2025, 2, 2), null, "9999.00", 100, 1, null);
        beleg(null, LocalDate.of(2026, 4, 1), "B1", "350.00").setKostenstelle(ks);
        beleg(null, LocalDate.of(2026, 4, 2), "B2", "300.00").setKostenstelle(ks);
        fertig();

        List<LieferantSumme> top = repo.groessteLieferanten(ALLES, zeitraum(ks, 2026, null), 5);

        assertThat(top).hasSize(5);
        assertThat(top.get(0).lieferantId()).isEqualTo(muster.getId());
        assertThat(top.get(0).name()).isEqualTo(muster.getLieferantenname());
        assertThat(top.get(0).summe()).isEqualByComparingTo("800.00");
        assertThat(top.get(0).anzahl()).isEqualTo(2);
        assertThat(top.get(1).lieferantId()).isNull();
        assertThat(top.get(1).name()).isNull();
        assertThat(top.get(1).summe()).isEqualByComparingTo("650.00");
        assertThat(top.get(1).anzahl()).isEqualTo(2);
        assertThat(top.get(2).summe()).isEqualByComparingTo("600.00");
        assertThat(top.get(4).summe()).isEqualByComparingTo("400.00");
        // nur Februar
        assertThat(repo.groessteLieferanten(ALLES, zeitraum(ks, 2026, 2), 5)).singleElement()
                .satisfies(l -> assertThat(l.summe()).isEqualByComparingTo("800.00"));
    }

    @Test
    @DisplayName("Übersicht aller Kostenstellen zeigt dieselben Summen wie die Detailseite")
    void uebersichtGleichDetail() {
        Kostenstelle andere = kostenstelle("Werkstatt");
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 3, 10), null, "100.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2025, 4, 4), null, "40.00", 100, 1, null);
        dokAnteil(ks, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2025, 9, 4), null, "3000.00", 100, 3, 2025);
        split(ks, beleg(muster, LocalDate.of(2026, 3, 2), "S", "50.00"), "25.00", null, 1, null);
        beleg(null, LocalDate.of(2026, 6, 3), "D", "8.00").setKostenstelle(ks);
        dokAnteil(andere, muster, LieferantDokumentTyp.RECHNUNG, LocalDate.of(2026, 3, 10), null, "7.00", 100, 1,
                null);
        fertig();

        for (Integer monat : new Integer[] { null, 3, 9 }) {
            JahresSumme uebersicht = repo.jahresSummenJeKostenstelle(ALLES, 2026, monat).stream()
                    .filter(s -> s.kostenstelleId() == ks.getId()).findFirst().orElseThrow();
            Summe detail = repo.summiereBuchungen(ALLES, zeitraum(ks, 2026, monat));
            Summe detailVorjahr = repo.summiereBuchungen(ALLES, zeitraum(ks, 2025, monat));

            assertThat(uebersicht.summe()).as("Monat %s", monat).isEqualByComparingTo(detail.summe());
            assertThat(uebersicht.anzahl()).as("Monat %s", monat).isEqualTo(detail.anzahl());
            assertThat(uebersicht.summeVorjahr()).as("Monat %s", monat).isEqualByComparingTo(detailVorjahr.summe());
        }
        JahresSumme jahr = repo.jahresSummenJeKostenstelle(ALLES, 2026, null).stream()
                .filter(s -> s.kostenstelleId() == ks.getId()).findFirst().orElseThrow();
        assertThat(jahr.summe()).isEqualByComparingTo("1133.00");
        assertThat(jahr.summeVorjahr()).isEqualByComparingTo("1040.00");
        assertThat(jahr.anzahl()).isEqualTo(4);
        assertThat(repo.jahresSummenJeKostenstelle(ALLES, 2026, null)).filteredOn(
                s -> s.kostenstelleId() == andere.getId()).singleElement()
                .satisfies(s -> assertThat(s.summe()).isEqualByComparingTo("7.00"));
    }

    // ---------- Testdaten (nur Dummy-Daten) ----------

    static Filter alle(Kostenstelle kostenstelle) {
        return alle(kostenstelle.getId());
    }

    static Filter alle(long kostenstelleId) {
        return new Filter(kostenstelleId, null, null, null, null, null);
    }

    static Filter zeitraum(Kostenstelle kostenstelle, int jahr, Integer monat) {
        return Filter.zeitraum(kostenstelle.getId(), jahr, monat);
    }

    void fertig() {
        em.flush();
        em.clear();
    }

    Kostenstelle kostenstelle(String name) {
        Kostenstelle k = new Kostenstelle();
        k.setBezeichnung(name + " " + UUID.randomUUID());
        k.setTyp(KostenstellenTyp.GEMEINKOSTEN);
        em.persist(k);
        return k;
    }

    Lieferanten lieferant(String name) {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname(name + " " + UUID.randomUUID());
        em.persist(l);
        return l;
    }

    LieferantDokument dokument(Lieferanten lieferant, LieferantDokumentTyp typ) {
        LieferantDokument dok = new LieferantDokument();
        dok.setLieferant(lieferant);
        dok.setTyp(typ);
        dok.setOriginalDateiname("rechnung.pdf");
        dok.setGespeicherterDateiname(UUID.randomUUID() + ".pdf");
        em.persist(dok);
        return dok;
    }

    LieferantDokumentProjektAnteil dokAnteil(Kostenstelle kostenstelle, Lieferanten lieferant,
            LieferantDokumentTyp typ, LocalDate datum, String nummer, String betrag, Integer prozent,
            Integer streckungJahre, Integer startJahr) {
        LieferantDokument dok = dokument(lieferant, typ);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokument(dok);
        gd.setDokumentDatum(datum);
        gd.setDokumentNummer(nummer);
        dok.setGeschaeftsdaten(gd);
        em.persist(gd);
        return anteil(kostenstelle, dok, betrag, prozent, streckungJahre, startJahr);
    }

    LieferantDokumentProjektAnteil anteil(Kostenstelle kostenstelle, LieferantDokument dok, String betrag,
            Integer prozent, Integer streckungJahre, Integer startJahr) {
        LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
        a.setDokument(dok);
        a.setKostenstelle(kostenstelle);
        a.setProzent(prozent);
        a.setBerechneterBetrag(betrag == null ? null : new BigDecimal(betrag));
        a.setStreckungJahre(streckungJahre);
        a.setStreckungStartJahr(startJahr);
        em.persist(a);
        return a;
    }

    Beleg beleg(Lieferanten lieferant, LocalDate datum, String nummer, String netto) {
        Beleg b = new Beleg();
        b.setLieferant(lieferant);
        b.setBelegDatum(datum);
        b.setBelegNummer(nummer);
        b.setBetragNetto(netto == null ? null : new BigDecimal(netto));
        b.setOriginalDateiname("beleg.pdf");
        b.setGespeicherterDateiname(UUID.randomUUID() + ".pdf");
        b.setMimeType("application/pdf");
        b.setStatus(BelegStatus.VALIDIERT);
        em.persist(b);
        return b;
    }

    private Beleg ungeprueft(LieferantDokumentTyp art, Lieferanten lieferant, String nummer) {
        Beleg b = beleg(lieferant, LocalDate.of(2026, 1, "BON".equals(nummer) ? 2 : 1), nummer, "1.00");
        b.setStatus(BelegStatus.NEU);
        b.setDokumentTyp(art);
        return b;
    }

    BelegKostenstellenAnteil split(Kostenstelle kostenstelle, Beleg beleg, String betrag, Integer prozent,
            Integer streckungJahre, Integer startJahr) {
        BelegKostenstellenAnteil a = new BelegKostenstellenAnteil();
        a.setBeleg(beleg);
        a.setKostenstelle(kostenstelle);
        if (prozent != null) {
            a.setProzent(prozent);
        } else {
            a.setAbsoluterBetrag(new BigDecimal(betrag));
        }
        a.setBerechneterBetrag(new BigDecimal(betrag));
        a.setStreckungJahre(streckungJahre);
        a.setStreckungStartJahr(startJahr);
        em.persist(a);
        return a;
    }
}
