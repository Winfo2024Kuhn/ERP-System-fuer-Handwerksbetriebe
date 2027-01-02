package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.domain.WareneingangVerlaufArt;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Dokument;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Eintrag;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Nachweis;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Position;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

/** Der Nachweis einer Lieferung am Bildschirm. */
public class NachweisAbfrageTest extends WareneingangBueroTestBasis {

    @Test
    @DisplayName("Ohne Kontrolle kommen die Positionen live aus dem Vergleich, mit schon Geliefertem")
    void ohneKontrolle() {
        Long ab = bestellung("AB-1", ware(ROHR, "10"));
        Long frueher = lieferschein("LS-1", ware(ROHR, "3"));
        Long ls = lieferschein("LS-2", ware(ROHR, "5"));
        verknuepfe(frueher, ab);
        verknuepfe(ls, ab);

        Nachweis nachweis = nachweis(ls);

        assertThat(nachweis.kontrolle()).isNull();
        assertThat(nachweis.verlauf()).isEmpty();
        assertThat(nachweis.fotos()).isEmpty();
        assertThat(nachweis.bestellung().nummer()).isEqualTo("AB-1");
        assertThat(nachweis.nurTeil()).isFalse();
        Position p = nachweis.positionen().getFirst();
        assertThat(p.id()).isNull();
        assertThat(p.bestellt()).isEqualByComparingTo("10");
        assertThat(p.lautLieferschein()).isEqualByComparingTo("5");
        assertThat(p.schonGeliefert()).isEqualByComparingTo("3");
        assertThat(p.angekommen()).isNull();
        assertThat(p.mangelOffen()).isFalse();
        assertThat(p.hinweis()).isEqualTo(WareneingangHinweis.NOCH_OFFEN);
    }

    @Test
    @DisplayName("Mit Kontrolle gilt die Kopie von damals, auch wenn später noch etwas geliefert wird")
    void schonGeliefertVonDamals() {
        Long ab = bestellung("AB-1", ware(ROHR, "10"));
        Long frueher = lieferschein("LS-1", ware(ROHR, "3"));
        Long ls = lieferschein("LS-2", ware(ROHR, "5"));
        verknuepfe(frueher, ab);
        verknuepfe(ls, ab);
        kontrolliere(ls);
        verknuepfe(lieferschein("LS-3", ware(ROHR, "2")), ab);

        assertThat(zeile(ls, ROHR).schonGeliefert()).isEqualByComparingTo("3");
        assertThat(zeile(ls, ROHR).angekommen()).isEqualByComparingTo("5");
        assertThat(nachweis(ls).lieferung().stand()).isEqualTo(LieferungStand.TEILLIEFERUNG);

        tx.executeWithoutResult(s -> em.createQuery("UPDATE WareneingangPosition p SET p.schonGeliefert = NULL")
                .executeUpdate());
        assertThat(zeile(ls, ROHR).schonGeliefert()).as("Kontrolle von vor V490").isNull();
    }

    @Test
    void nichtGefunden() {
        Long rechnung = rechnung("RE-1");
        Long weg = lieferschein("LS-1", ware(ROHR, "1"));
        aendere(weg, d -> d.setAusgeblendet(true));
        for (Long id : new Long[] {0L, -1L, Long.MAX_VALUE, rechnung, weg}) {
            erwarte(HttpStatus.NOT_FOUND, "gibt es nicht", () -> nachweis(id));
        }
    }

    @Test
    @DisplayName("Belege: Lieferschein, geltende AB, Zeugnisse und Rechnungen, nur in sichtbaren Arten")
    void belege() {
        Long alt = bestellung("AB-1", ware(ROHR, "10"));
        Long neu = bestellung("AB-1", ware(ROHR, "10"));
        verknuepfe(neu, alt);
        Long ls = lieferschein("LS-1", ware(ROHR, "10"));
        verknuepfe(ls, alt);
        Long zeugnisLs = dokument(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Z-1", LocalDateTime.now());
        Long zeugnisAb = dokument(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Z-2", LocalDateTime.now());
        verknuepfe(zeugnisLs, ls);
        verknuepfe(zeugnisAb, neu);
        Long re = rechnung("RE-1", ware(ROHR, "10"));
        verknuepfe(re, neu);

        assertThat(nachweis(ls).dokumente()).extracting(Dokument::id)
                .containsExactly(ls, neu, zeugnisLs, zeugnisAb, re);
        assertThat(nachweis(ls).dokumente()).allSatisfy(d -> assertThat(d.pdfUrl()).isNotBlank());
        assertThat(nachweis(ls).dokumente()).filteredOn(d -> d.typ() != LieferantDokumentTyp.RECHNUNG)
                .allSatisfy(d -> assertThat(d.zurueckgestellt()).isNull());

        assertThat(nachweise.lade(ls, null, EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN,
                LieferantDokumentTyp.WERKSTOFFZEUGNIS), false).dokumente()).extracting(Dokument::id)
                .containsExactly(ls, zeugnisLs, zeugnisAb);
        assertThat(nachweise.lade(ls, null, ALLE, false).darfBearbeiten()).isFalse();
    }

    @Test
    @DisplayName("Rechnung: Wird sie frei, wenn die Reklamation dieser Lieferung geklärt ist?")
    void freiNachKlaerung() {
        Long ls1 = lieferschein("LS-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        Long nurEine = rechnung("RE-1", ware(ROHR, "10"));
        verknuepfe(nurEine, ls1);
        meldeFalscheMenge(ls1, ROHR, "8");
        assertThat(rechnungIn(ls1, nurEine)).extracting(Dokument::zurueckgestellt, Dokument::freiNachKlaerung)
                .containsExactly(true, true);
        assertThat(rechnungIn(ls1, nurEine).zurueckgestelltGrund()).as("wie in den Offenen Posten")
                .isEqualTo(zurueckgestellt(nurEine)).isNotNull();
        assertThat(nachweis(ls1).dokumente().getFirst().zurueckgestelltGrund()).as("Lieferschein").isNull();

        Long ls2 = lieferschein("LS-2", ware(ROHR, "10"));
        Long ueberZwei = rechnung("RE-2", ware(FLACHSTAHL, "1"));
        verknuepfe(ueberZwei, ls1);
        verknuepfe(ueberZwei, ls2);
        meldeFalscheMenge(ls2, ROHR, "8");
        assertThat(rechnungIn(ls1, ueberZwei)).extracting(Dokument::zurueckgestellt, Dokument::freiNachKlaerung)
                .containsExactly(true, false);

        Long dazuFehltWare = rechnung("RE-3", ware(FLACHSTAHL, "9"));
        verknuepfe(dazuFehltWare, ls1);
        assertThat(rechnungIn(ls1, dazuFehltWare)).extracting(Dokument::zurueckgestellt, Dokument::freiNachKlaerung)
                .containsExactly(true, false);

        bezahlt(nurEine);
        assertThat(rechnungIn(ls1, nurEine).zurueckgestelltGrund()).isNull();
        assertThat(rechnungIn(ls1, nurEine)).extracting(Dokument::zurueckgestellt, Dokument::freiNachKlaerung)
                .containsExactly(false, false);
        einstellung.speichere(false);
        assertThat(rechnungIn(ls1, ueberZwei)).extracting(Dokument::zurueckgestellt, Dokument::freiNachKlaerung)
                .containsExactly(false, false);
    }

    @Test
    void ohneRechnungsrechtKeineRechnung() {
        Long ls = lieferschein("LS-1", ware(ROHR, "10"));
        verknuepfe(rechnung("RE-1", ware(ROHR, "10")), ls);
        meldeFalscheMenge(ls, ROHR, "8");

        assertThat(nachweise.lade(ls, null, EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN), true).dokumente())
                .extracting(Dokument::typ).containsExactly(LieferantDokumentTyp.LIEFERSCHEIN);
    }

    @Test
    @DisplayName("Nach Positionen aufgeteilt: nur die Ware dieses Projekts; sonst die ganze Lieferung")
    void nurDieWareDesProjekts() {
        Long halle = projekt("Halle");
        Long tor = projekt("Tor");
        Long ls = lieferschein("LS-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        Long re = rechnung("RE-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"),
                new Zeile(PositionsArt.NEBENKOSTEN, "Fracht", "1", "Stk"));
        verknuepfe(re, ls);
        ordneZu(re, halle);
        ordneZu(re, tor);
        kontrolliere(ls, mangel(position(ls, FLACHSTAHL), WareneingangMangel.BESCHAEDIGT, "5", null));
        assertThat(fuerProjekt(ls, halle).nurTeil()).as("nach Prozent aufgeteilt").isFalse();
        assertThat(fuerProjekt(ls, halle).positionen()).hasSize(2);

        ordneZeileZu(re, ROHR, halle);
        assertThat(fuerProjekt(ls, halle).nurTeil()).as("Flachstahl nach neuem Auslesen ohne Ziel").isFalse();
        assertThat(fuerProjekt(ls, tor).positionen()).hasSize(2);
        ordneZeileZu(re, FLACHSTAHL, tor);
        assertThat(fuerProjekt(ls, halle).nurTeil()).isTrue();
        assertThat(fuerProjekt(ls, halle).positionen()).extracting(Position::bezeichnung).containsExactly(ROHR);
        assertThat(fuerProjekt(ls, tor).positionen()).extracting(Position::bezeichnung).containsExactly(FLACHSTAHL);
        assertThat(fuerProjekt(ls, 999_999L).nurTeil()).isFalse();
        assertThat(nachweis(ls).positionen()).hasSize(2);
    }

    @Test
    @DisplayName("Lässt sich eine Zeile nicht sicher zuordnen, kommt die ganze Lieferung")
    void nichtSicherZugeordnet() {
        Long halle = projekt("Halle");
        Long ls = lieferschein("LS-1", ware(ROHR, "10"), ware("Flachstahl 60x5 S235JR", "5"));
        Long re = rechnung("RE-1", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        verknuepfe(re, ls);
        ordneZu(re, halle);
        ordneZeileZu(re, ROHR, halle);

        assertThat(fuerProjekt(ls, halle).nurTeil()).isFalse();
        assertThat(fuerProjekt(ls, halle).positionen()).hasSize(2);
    }

    @Test
    @DisplayName("Langer Verlauf in Seiten: Jeder Eintrag genau einmal, die Kontrolle als letzter")
    void langerVerlauf() {
        Long ls = lieferschein("LS-1", ware(ROHR, "10"));
        meldeFalscheMenge(ls, ROHR, "8");
        Long reklamation = reklamation(ls);
        IntStream.range(0, 101).forEach(i -> reklamationen.aendereStatus(reklamation,
                i % 2 == 0 ? ReklamationStatus.ABGESCHLOSSEN : ReklamationStatus.OFFEN, BUERO));

        Nachweis nachweis = nachweis(ls);
        Seite<Eintrag> erste = verlaufSeite(ls, 0, 100);
        Seite<Eintrag> zweite = verlaufSeite(ls, 1, 100);

        assertThat(nachweis.verlaufGesamt()).isEqualTo(102);
        assertThat(nachweis.verlauf()).hasSize(100).isEqualTo(erste.eintraege());
        assertThat(erste.gesamt()).isEqualTo(102);
        assertThat(zweite.gesamt()).isEqualTo(102);
        assertThat(zweite.eintraege()).hasSize(2);
        assertThat(Stream.concat(erste.eintraege().stream(), zweite.eintraege().stream()).map(Eintrag::id)).hasSize(102)
                .doesNotHaveDuplicates().endsWith(0L);
        assertThat(erste.eintraege().getFirst().text()).contains("abgeschlossen");
        assertThat(verlaufSeite(ls, 2, 34).eintraege().getLast().art()).isEqualTo(WareneingangVerlaufArt.KONTROLLIERT);
        assertThat(verlaufSeite(ls, 1, 101).eintraege()).extracting(Eintrag::id).containsExactly(0L);
        assertThat(verlaufSeite(ls, 9, 100).eintraege()).isEmpty();
        assertThat(verlaufSeite(ls, 9, 100).gesamt()).isEqualTo(102);
    }

    @Test
    void verlaufOhneKontrolleOderLieferung() {
        Long offen = lieferschein("LS-1", ware(ROHR, "1"));
        assertThat(verlaufSeite(offen, 0, 100)).isEqualTo(new Seite<>(List.of(), 0, 0, 100));
        assertThat(nachweis(offen).verlaufGesamt()).isZero();
        kontrolliere(offen);
        assertThat(verlaufSeite(offen, 0, 100).eintraege()).extracting(Eintrag::id).containsExactly(0L);
        for (Long id : new Long[] {0L, -1L, Long.MAX_VALUE, rechnung("RE-1")}) {
            erwarte(HttpStatus.NOT_FOUND, "gibt es nicht", () -> verlaufSeite(id, 0, 100));
        }
    }

    @Test
    @DisplayName("Darf keine Auftragsbestätigungen sehen: Auch Nummer und Datum der Bestellung bleiben weg")
    void bestellungNurMitRecht() {
        Long ls = lieferschein("LS-1", ware(ROHR, "10"));
        verknuepfe(ls, bestellung("AB-1", ware(ROHR, "10")));

        assertThat(nachweis(ls).bestellung().nummer()).isEqualTo("AB-1");
        assertThat(nachweise.lade(ls, null, EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN), true).bestellung()).isNull();
    }

    private Seite<Eintrag> verlaufSeite(Long lieferung, int seite, int groesse) {
        return nachweise.verlauf(lieferung, PageRequest.of(seite, groesse));
    }

    private Nachweis fuerProjekt(Long lieferung, Long projekt) {
        return nachweise.lade(lieferung, projekt, ALLE, true);
    }

    private Dokument rechnungIn(Long lieferung, Long rechnung) {
        return nachweis(lieferung).dokumente().stream().filter(d -> d.id().equals(rechnung)).findFirst().orElseThrow();
    }
}
