package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.dto.WareneingangDto.LieferungDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Wurde die Auftragsbestätigung geändert, erwartet der Wareneingang die Artikel der geltenden. Nur Dummy-Daten. */
class GeltendeBestellungTest extends WareneingangTestBasis {

    @AfterEach
    void loescheErsetzungen() {
        tx.executeWithoutResult(s -> em.createQuery("DELETE FROM LieferantDokumentErsetzung").executeUpdate());
    }

    /** Der Lieferschein hängt noch an der alten Fassung, die gleiche Nummer genügt. */
    @Test
    void gleicheNummerDieNeuesteFassungGilt() {
        Long alt = bestellung("1184", ware(FLACHSTAHL, "10"));
        Long neu = bestellung("1184", ware(FLACHSTAHL, "6"));
        verknuepfe(neu, alt);
        Long lieferung = lieferschein("LS-1", ware(FLACHSTAHL, "6"));
        verknuepfe(lieferung, alt);

        assertThat(position(lieferung, FLACHSTAHL).bestellt()).isEqualByComparingTo("6");
    }

    /** Hängt der Lieferschein an beiden Fassungen, ist das trotzdem eine Bestellung. */
    @Test
    void anBeidenFassungenIstEineBestellung() {
        Long alt = bestellung("1184", ware(FLACHSTAHL, "10"));
        Long neu = bestellung("1184", ware(FLACHSTAHL, "6"));
        verknuepfe(neu, alt);
        Long lieferung = lieferschein("LS-1", ware(FLACHSTAHL, "6"));
        verknuepfe(lieferung, alt);
        verknuepfe(lieferung, neu);

        LieferungDetail detail = abfrage.detail(max, lieferung);

        assertThat(detail.bestellung()).isNotNull();
        assertThat(position(lieferung, FLACHSTAHL).bestellt()).isEqualByComparingTo("6");
    }

    /** 1184 → 1201 → 1215 bestätigt, und die Teillieferung an der ersten AB zählt weiter. */
    @Test
    void bestaetigteErsetzungUeberZweiStufen() {
        Long erste = bestellung("1184", ware(FLACHSTAHL, "10"));
        Long zweite = bestellung("1201", ware(FLACHSTAHL, "8"));
        Long dritte = bestellung("1215", ware(FLACHSTAHL, "7"));
        aendere(dritte, d -> d.getGeschaeftsdaten().setDokumentDatum(LocalDate.of(2026, 9, 3)));
        ersetze(zweite, erste);
        ersetze(dritte, zweite);
        Long frueher = lieferschein("LS-1", ware(FLACHSTAHL, "3"));
        verknuepfe(frueher, erste);
        Long lieferung = lieferschein("LS-2", ware(FLACHSTAHL, "4"));
        verknuepfe(lieferung, dritte);

        LieferungDetail detail = abfrage.detail(max, lieferung);

        assertThat(detail.bestellung().nummer()).isEqualTo("1215");
        assertThat(position(lieferung, FLACHSTAHL).bestellt()).isEqualByComparingTo("7");
        assertThat(position(lieferung, FLACHSTAHL).schonGeliefert()).isEqualByComparingTo("3");
    }

    /** Zwei echte Bestellungen in einer Lieferung: Wie bisher wird nicht geraten. */
    @Test
    void zweiVerschiedeneBestellungenBleibenUnklar() {
        Long eine = bestellung("1184", ware(FLACHSTAHL, "10"));
        Long andere = bestellung("1201", ware(FLACHSTAHL, "10"));
        verknuepfe(andere, eine);
        Long lieferung = lieferschein("LS-1", ware(FLACHSTAHL, "4"));
        verknuepfe(lieferung, eine);
        verknuepfe(lieferung, andere);

        assertThat(abfrage.detail(max, lieferung).bestellung()).isNull();
    }

    private void ersetze(Long neu, Long alt) {
        verknuepfe(neu, alt);
        speichere(new LieferantDokumentErsetzung(neu, alt, ErsetzungsEntscheidung.NEUE_VERSION, null, true));
    }
}
