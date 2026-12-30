package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisBelegTestdaten;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisQuellen;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * „Neue Artikelnummern“ eines Lieferanten (natives SQL im Fragment): Filter, Gruppierung je Nummer,
 * Sortierung, Seitenschnitt, Ausblenden. Dieselben Fälle auf H2 ({@link OffeneArtikelnummernRepositoryTest})
 * und gegen echtes PostgreSQL ({@link DatenbankKompatibilitaetOffeneArtikelnummernTest}). Jeder Test legt
 * eigene Lieferanten an, damit andere Daten der Wegwerfdatenbank nicht stören.
 */
@Transactional
abstract class OffeneArtikelnummernTestfaelle {

    private static final Set<LieferantDokumentTyp> ALLE = PreisQuellen.PREIS_TYPEN;
    private static final LieferantDokumentTyp AB = LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG;

    @Autowired LieferantArtikelnummerIgnoriertRepository offene;
    @Autowired PreisUebernahmeBelegRepository belege;
    @Autowired LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    @Autowired EntityManager em;

    private PreisBelegTestdaten daten;
    private Lieferanten lieferant;

    @BeforeEach
    void setUp() {
        daten = new PreisBelegTestdaten(em);
        lieferant = daten.lieferant("Muster Stahl KG");
        Artikel bekannt = daten.artikel("Rundrohr 33,7x2,6", Verrechnungseinheit.KILOGRAMM);
        daten.preis(bekannt, lieferant, "ALT-1", "1.80", LocalDate.of(2026, 1, 10));

        LieferantDokument re1 = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 9, 1));
        daten.position(re1, 1, PositionsArt.WARE, "NEU-1", "Flachstahl 50x5 alt", "2.30", "1 kg");
        daten.position(re1, 2, PositionsArt.WARE, " alt-1 ", "Rundrohr", "1.90", "1 kg");
        daten.position(re1, 3, PositionsArt.NEBENKOSTEN, "FR-1", "Fracht", "15.00", null);
        daten.position(re1, 4, PositionsArt.WARE, "NULL-1", "Muster gratis", "0", null);
        daten.position(re1, 5, PositionsArt.WARE, null, "ohne Nummer", "3.00", null);
        daten.position(re1, 6, PositionsArt.WARE, "   ", "leere Nummer", "3.00", null);
        LieferantDokument re2 = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-2", LocalDate.of(2026, 10, 1));
        daten.position(re2, 1, PositionsArt.WARE, " neu-1", "Flachstahl 50x5", "2.50", "1 kg");
        LieferantDokument an = daten.beleg(lieferant, LieferantDokumentTyp.ANGEBOT, "AN-1", LocalDate.of(2026, 9, 15));
        daten.position(an, 1, PositionsArt.WARE, "NEU-2", "Winkelstahl 40x4", "1.70", "1 kg");
        LieferantDokument ls = daten.beleg(lieferant, LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", LocalDate.of(2026, 11, 1));
        daten.position(ls, 1, PositionsArt.WARE, "LS-1", "Lieferschein-Ware", "9.00", null);

        Lieferanten anderer = daten.lieferant("Andere Muster GmbH");
        LieferantDokument fremd = daten.beleg(anderer, LieferantDokumentTyp.RECHNUNG, "X-1", LocalDate.of(2026, 12, 1));
        daten.position(fremd, 1, PositionsArt.WARE, "NEU-3", "fremd", "4.00", null);
        em.flush();
    }

    @Test
    void gruppiertJeNummerMitNeuestemBelegZuerst() {
        assertThat(offene.anzahlOffene(lieferant.getId(), ALLE)).isEqualTo(2);

        List<OffeneArtikelnummerZeile> seite = offene.offeneSeite(lieferant.getId(), ALLE, 0, 10);

        assertThat(seite).extracting(OffeneArtikelnummerZeile::externeArtikelnummer).containsExactly("neu-1", "NEU-2");
        OffeneArtikelnummerZeile neu1 = seite.get(0);
        assertThat(neu1.bezeichnung()).isEqualTo("Flachstahl 50x5");
        assertThat(neu1.einzelpreis()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(neu1.preiseinheit()).isEqualTo("1 kg");
        assertThat(neu1.belegnummer()).isEqualTo("RE-2");
        assertThat(neu1.belegDatum()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(neu1.anzahlBelege()).isEqualTo(2);
        assertThat(seite.get(1).anzahlBelege()).isEqualTo(1);
    }

    @Test
    void seitenschnittInDerDatenbank() {
        assertThat(offene.offeneSeite(lieferant.getId(), ALLE, 1, 1))
                .extracting(OffeneArtikelnummerZeile::externeArtikelnummer).containsExactly("NEU-2");
        assertThat(offene.offeneSeite(lieferant.getId(), ALLE, 2, 1)).isEmpty();
    }

    @Test
    void ohneBelegdatumZuletztSonstNummerAufsteigend() {
        LieferantDokument ohneDatum = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-X", null,
                LocalDateTime.of(2026, 12, 1, 8, 0));
        daten.position(ohneDatum, 1, PositionsArt.WARE, "AAA-0", "ohne Datum", "1.00", null);
        LieferantDokument gleicherTag = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-3",
                LocalDate.of(2026, 10, 1));
        daten.position(gleicherTag, 1, PositionsArt.WARE, "MMM-1", "gleicher Tag", "1.00", null);
        em.flush();

        assertThat(offene.offeneSeite(lieferant.getId(), ALLE, 0, 10))
                .extracting(OffeneArtikelnummerZeile::externeArtikelnummer)
                .containsExactly("MMM-1", "neu-1", "NEU-2", "AAA-0");
    }

    @Test
    void ausblendenIstIdempotentUndZaehltOhneGrossKlein() {
        offene.ignoriere(lieferant.getId(), "NEU-1", LocalDateTime.of(2026, 12, 20, 10, 0));
        offene.ignoriere(lieferant.getId(), "NEU-1", LocalDateTime.of(2026, 12, 20, 10, 5));
        em.flush();

        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NEU-1")).isFalse();
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NEU-2")).isTrue();
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "ALT-1")).isFalse();
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "'; DROP TABLE lieferanten; --")).isFalse();
        assertThat(offene.anzahlOffene(lieferant.getId(), ALLE)).isEqualTo(1);
        assertThat(offene.count()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void nurSichtbareBelegarten() {
        Set<LieferantDokumentTyp> nurAngebote = Set.of(LieferantDokumentTyp.ANGEBOT);
        assertThat(offene.anzahlOffene(lieferant.getId(), nurAngebote)).isEqualTo(1);
        assertThat(offene.offeneSeite(lieferant.getId(), nurAngebote, 0, 10))
                .extracting(OffeneArtikelnummerZeile::externeArtikelnummer).containsExactly("NEU-2");
        assertThat(offene.istOffen(lieferant.getId(), nurAngebote, "NEU-1")).isFalse();
        assertThat(offene.istOffen(lieferant.getId(), nurAngebote, "NEU-2")).isTrue();

        assertThat(offene.anzahlOffene(lieferant.getId(), Set.of())).isZero();
        assertThat(offene.offeneSeite(lieferant.getId(), Set.of(), 0, 10)).isEmpty();
        assertThat(offene.istOffen(lieferant.getId(), Set.of(), "NEU-2")).isFalse();
        // Lieferschein ist keine Preis-Belegart, auch wenn der Aufrufer ihn sehen darf
        assertThat(offene.istOffen(lieferant.getId(), Set.of(LieferantDokumentTyp.LIEFERSCHEIN), "LS-1")).isFalse();
    }

    /** Eine überholte Auftragsbestätigung liefert keine Preise mehr, weder offene Nummern noch den Nachlauf. */
    @Test
    void ueberholteAuftragsbestaetigungZaehltNicht() {
        LieferantDokument alt = daten.beleg(lieferant, AB, "1184", LocalDate.of(2026, 9, 2));
        daten.position(alt, 1, PositionsArt.WARE, "NUR-ALT", "Rundrohr verzinkt", "9.00", "1 kg");
        LieferantDokument neu = daten.beleg(lieferant, AB, " 1184", LocalDate.of(2026, 9, 5));
        daten.position(neu, 1, PositionsArt.WARE, "NUR-NEU", "Rundrohr roh", "8.00", "1 kg");
        neu.getVerknuepfteDokumente().add(alt);
        em.flush();

        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NUR-ALT")).isFalse();
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NUR-NEU")).isTrue();
        assertThat(preisbelege("NUR-ALT")).isEmpty();
        assertThat(preisbelege("NUR-NEU")).containsExactly(neu.getId());
        assertThat(nachlauf()).contains(neu.getId()).doesNotContain(alt.getId());
    }

    /** Verknüpft und andere Nummer heißt noch nicht ersetzt: Das entscheidet erst die Bestätigung. */
    @Test
    void andereNummerZaehltBisZurBestaetigung() {
        LieferantDokument alt = daten.beleg(lieferant, AB, "1184", LocalDate.of(2026, 9, 2));
        daten.position(alt, 1, PositionsArt.WARE, "NUR-ALT", "Rundrohr verzinkt", "9.00", "1 kg");
        LieferantDokument neu = daten.beleg(lieferant, AB, "1201", LocalDate.of(2026, 9, 5));
        neu.getVerknuepfteDokumente().add(alt);
        em.flush();
        assertThat(preisbelege("NUR-ALT")).containsExactly(alt.getId());
        assertThat(geschaeftsdaten.countBestellungenByLieferantId(lieferant.getId())).isEqualTo(2);

        em.persist(new LieferantDokumentErsetzung(neu.getId(), alt.getId(), ErsetzungsEntscheidung.NEUE_VERSION, null,
                false));
        em.flush();

        assertThat(preisbelege("NUR-ALT")).isEmpty();
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NUR-ALT")).isFalse();
        assertThat(nachlauf()).doesNotContain(alt.getId());
        assertThat(geschaeftsdaten.countBestellungenByLieferantId(lieferant.getId())).isEqualTo(1);
    }

    /** Anzahl der Bestellungen in der Auswertung: eine geänderte Bestellung ist eine. */
    @Test
    void statistikZaehltNurDieGeltende() {
        zweiFassungen();

        assertThat(geschaeftsdaten.countBestellungenByLieferantId(lieferant.getId())).isEqualTo(1);
        assertThat(geschaeftsdaten.getLieferantenPerformance()).filteredOn(z -> "Muster Stahl KG".equals(z[0]))
                .extracting(z -> ((Number) z[1]).intValue()).contains(1).doesNotContain(2);
    }

    /** Lieferzeit der alten Fassung zehn Tage, der neuen vier. */
    Long zweiFassungen() {
        LieferantDokument alt = daten.beleg(lieferant, AB, "1184", LocalDate.of(2026, 9, 2));
        alt.getGeschaeftsdaten().setLiefertermin(LocalDate.of(2026, 9, 12));
        LieferantDokument neu = daten.beleg(lieferant, AB, "1184", LocalDate.of(2026, 9, 5));
        neu.getGeschaeftsdaten().setLiefertermin(LocalDate.of(2026, 9, 9));
        neu.getVerknuepfteDokumente().add(alt);
        em.flush();
        return lieferant.getId();
    }

    private List<Long> preisbelege(String schluessel) {
        return belege.findeBelegeMitArtikelnummer(lieferant.getId(), ALLE, schluessel, PageRequest.of(0, 10));
    }

    private List<Long> nachlauf() {
        return belege.findeBelegeAb(ALLE, LocalDateTime.of(2000, 1, 1, 0, 0), PageRequest.of(0, 500));
    }
}
