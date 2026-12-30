package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Projekt;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zahl;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tab „Wareneingang“: Stand, Reihenfolge, Suche, Projektfilter und Zählung. */
public class WareneingangListeTest extends WareneingangBueroTestBasis {

    @Test
    @DisplayName("Jeder Stand kommt vor; offene Reklamationen zuerst, dann nicht kontrollierte, dann der Rest")
    void standUndReihenfolge() {
        Long inOrdnung = vor(1, lieferschein("1", ware(ROHR, "10")));
        kontrolliere(inOrdnung);
        Long teil = vor(2, lieferschein("2", ware(ROHR, "4")));
        verknuepfe(teil, bestellung("AB-2", ware(ROHR, "10")));
        kontrolliere(teil);
        Long geklaert = vor(3, lieferschein("3", ware(ROHR, "10")));
        meldeFalscheMenge(geklaert, ROHR, "9");
        klaere(geklaert, "SO_BEHALTEN");
        Long altOffen = vor(9, lieferschein("4", ware(ROHR, "10")));
        meldeFalscheMenge(altOffen, ROHR, "9");
        Long neuOffen = vor(8, lieferschein("5", ware(ROHR, "10")));
        meldeFalscheMenge(neuOffen, ROHR, "9");
        reklamationen.aendereStatus(reklamation(neuOffen), ReklamationStatus.IN_BEARBEITUNG, BUERO);
        Long offen = vor(5, lieferschein("6", ware(ROHR, "10")));

        assertThat(alle().eintraege()).extracting(WareneingangBueroDto.Zeile::id)
                .containsExactly(neuOffen, altOffen, offen, inOrdnung, teil, geklaert);
        assertThat(alle().eintraege()).extracting(WareneingangBueroDto.Zeile::stand).containsExactly(LieferungStand.REKLAMATION_OFFEN,
                LieferungStand.REKLAMATION_OFFEN, LieferungStand.NICHT_KONTROLLIERT, LieferungStand.IN_ORDNUNG,
                LieferungStand.TEILLIEFERUNG, LieferungStand.GEKLAERT);
        for (WareneingangBueroDto.Zeile z : alle().eintraege()) {
            assertThat(nachweis(z.id()).lieferung()).isEqualTo(z);
            assertThat(finde(z.stand(), null, null)).extracting(WareneingangBueroDto.Zeile::id).contains(z.id());
            assertThat(finde(z.stand(), null, null)).extracting(WareneingangBueroDto.Zeile::stand).containsOnly(z.stand());
        }
        assertThat(liste.zahl()).isEqualTo(new Zahl(3, true));
    }

    @Test
    void felderEinerZeile() {
        Long id = lieferschein("LS-1", ware(ROHR, "10"));
        kontrolliere(id);

        WareneingangBueroDto.Zeile zeile = alle().eintraege().getFirst();

        assertThat(zeile.lieferantId()).isEqualTo(lieferant);
        assertThat(zeile.lieferantName()).isEqualTo("Muster GmbH");
        assertThat(zeile.nummer()).isEqualTo("LS-1");
        assertThat(zeile.kontrolliertVon()).isEqualTo("Max Mustermann");
        assertThat(zeile.kontrolliertAm()).isNotNull();
        assertThat(zeile.projekte()).isEmpty();
        assertThat(zeile.anzahlFotos()).isZero();
    }

    @Test
    @DisplayName("Kontrolle ausgeschaltet: nichts ist „nicht kontrolliert“, frühere Kontrollen bleiben sichtbar")
    void ausgeschaltet() {
        Long frueher = lieferschein("1", ware(ROHR, "10"));
        meldeFalscheMenge(frueher, ROHR, "9");
        Long ohne = lieferschein("2", ware(ROHR, "10"));
        einstellung.speichere(false);

        assertThat(alle().eintraege()).extracting(WareneingangBueroDto.Zeile::id).containsExactly(frueher);
        assertThat(finde(LieferungStand.NICHT_KONTROLLIERT, null, null)).isEmpty();
        assertThat(liste.zahl()).isEqualTo(new Zahl(1, false));
        assertThat(nachweis(ohne).lieferung().stand()).isNull();
    }

    @Test
    @DisplayName("Nicht kontrollierte nur aus 60 Tagen, außer jemand sucht; ausgeblendete nur mit Kontrolle")
    void alteUndAusgeblendete() {
        Long alt = vor(100, lieferschein("ALT-1", ware(ROHR, "10")));
        Long altKontrolliert = vor(100, lieferschein("ALT-2", ware(ROHR, "10")));
        kontrolliere(altKontrolliert);
        Long weg = lieferschein("ALT-3", ware(ROHR, "10"));
        Long wegKontrolliert = lieferschein("ALT-4", ware(ROHR, "10"));
        kontrolliere(wegKontrolliert);
        aendere(weg, d -> d.setAusgeblendet(true));
        aendere(wegKontrolliert, d -> d.setAusgeblendet(true));

        assertThat(alle().eintraege()).extracting(WareneingangBueroDto.Zeile::id)
                .containsExactlyInAnyOrder(altKontrolliert, wegKontrolliert);
        assertThat(finde(null, "alt-", null)).extracting(WareneingangBueroDto.Zeile::id)
                .containsExactlyInAnyOrder(alt, altKontrolliert, wegKontrolliert);
        assertThat(liste.zahl().zuTun()).isZero();
    }

    @Test
    void suche() {
        Long ls = lieferschein("LS_50%", ware(ROHR, "10"));
        aendere(ls, d -> em.createQuery("UPDATE LieferantDokumentPosition p SET p.werkstoff = 'S355J2', "
                + "p.charge = 'CH-77' WHERE p.geschaeftsdokument.id = :id").setParameter("id", ls).executeUpdate());
        Long kontrolliert = lieferschein("LS-2", ware(FLACHSTAHL, "1"));
        aendere(kontrolliert, d -> em.createQuery("UPDATE LieferantDokumentPosition p SET p.charge = 'CH-88' "
                + "WHERE p.geschaeftsdokument.id = :id").setParameter("id", kontrolliert).executeUpdate());
        kontrolliere(kontrolliert);
        // Neu ausgelesen: Die Zeilen am Lieferschein sind weg, die Kopie in der Kontrolle bleibt auffindbar.
        aendere(kontrolliert, d -> em.createQuery("DELETE FROM LieferantDokumentPosition p "
                + "WHERE p.geschaeftsdokument.id = :id").setParameter("id", kontrolliert).executeUpdate());

        for (String text : List.of("ls_50%", "RUNDROHR", "s355", "ch-77", " ch-77 ")) {
            assertThat(finde(null, text, null)).as(text).extracting(WareneingangBueroDto.Zeile::id).containsExactly(ls);
        }
        assertThat(finde(null, "ch-88", null)).extracting(WareneingangBueroDto.Zeile::id).containsExactly(kontrolliert);
        assertThat(finde(null, "muster", null)).hasSize(2);
        assertThat(finde(null, "' OR 1=1 --", null)).isEmpty();
        assertThat(finde(null, "ls-2" + " ".repeat(300) + "x", null)).isEmpty();
    }

    @Test
    @DisplayName("Projekt: Lieferungen seiner Rechnungen, unmittelbar oder über die Bestellung")
    void projekt() {
        Long halle = projekt("Halle");
        Long tor = projekt("Tor");
        Long direkt = lieferschein("1", ware(ROHR, "1"));
        Long re1 = rechnung("RE-1", ware(ROHR, "1"));
        verknuepfe(re1, direkt);
        ordneZu(re1, halle);
        ordneZu(re1, tor);
        Long ueberAb = vor(100, lieferschein("2", ware(ROHR, "1")));
        Long ab = bestellung("AB-1", ware(ROHR, "1"));
        Long re2 = rechnung("RE-2", ware(ROHR, "1"));
        verknuepfe(ueberAb, ab);
        verknuepfe(re2, ab);
        ordneZu(re2, halle);
        lieferschein("3", ware(ROHR, "1"));

        assertThat(finde(null, null, halle)).extracting(WareneingangBueroDto.Zeile::id).containsExactly(direkt, ueberAb);
        assertThat(finde(null, null, tor)).extracting(WareneingangBueroDto.Zeile::id).containsExactly(direkt);
        assertThat(finde(null, null, tor).getFirst().projekte())
                .containsExactly(new Projekt(halle, "Halle"), new Projekt(tor, "Tor"));
        assertThat(finde(null, null, 0L)).isEmpty();
        assertThat(finde(null, null, Long.MAX_VALUE)).isEmpty();
        assertThat(liste.liste(null, null, -1L, SeitenAnfrage.von(0, 25, 100, null)).gesamt()).isZero();
    }

    @Test
    void seitenweise() {
        for (int i = 0; i < 3; i++) {
            vor(i, lieferschein("LS-" + i, ware(ROHR, "1")));
        }
        Seite<WareneingangBueroDto.Zeile> zweite = liste.liste(null, null, null, SeitenAnfrage.von(1, 2, 100, null));

        assertThat(zweite.gesamt()).isEqualTo(3);
        assertThat(zweite.eintraege()).extracting(WareneingangBueroDto.Zeile::nummer).containsExactly("LS-2");
    }

    @Test
    @DisplayName("Mehr Zeilen, gleich viele Abfragen")
    void abfragenHaengenNichtVonDerLaengeAb() {
        baueKetten(2);
        long wenige = abfragen(() -> assertThat(alle().eintraege()).hasSize(2));
        baueKetten(10);
        long viele = abfragen(() -> assertThat(alle().eintraege()).hasSize(12));

        assertThat(viele).isEqualTo(wenige);
    }

    private void baueKetten(int anzahl) {
        for (int i = 0; i < anzahl; i++) {
            Long ls = lieferschein("LS", ware(ROHR, "1"));
            Long ab = bestellung("AB", ware(ROHR, "1"));
            Long re = rechnung("RE", ware(ROHR, "1"));
            verknuepfe(ls, ab);
            verknuepfe(re, ab);
            ordneZu(re, projekt("P" + System.nanoTime()));
            kontrolliere(ls);
        }
    }

    private Seite<WareneingangBueroDto.Zeile> alle() {
        return liste.liste(null, null, null, SeitenAnfrage.von(0, 100, 100, null));
    }

    private List<WareneingangBueroDto.Zeile> finde(LieferungStand stand, String suche, Long projekt) {
        return liste.liste(stand, suche, projekt, SeitenAnfrage.von(0, 100, 100, null)).eintraege();
    }

    private Long vor(int tagen, Long dokument) {
        hochgeladen(dokument, LocalDateTime.now().minusDays(tagen).withNano(0));
        return dokument;
    }
}
