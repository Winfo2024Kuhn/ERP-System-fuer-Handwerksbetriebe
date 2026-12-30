package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Anzahlung, Gutschrift, Korrekturrechnung: Dieselbe Ware steht auf zwei Rechnungen, gekommen ist sie einmal. */
class MehrfachBerechnetTest extends WareneingangBueroTestBasis {

    private Long ab;
    private Long ls;

    @BeforeEach
    void zehnBestelltUndDa() {
        ab = bestellung("AB-1", ware(ROHR, "10"));
        ls = lieferschein("LS-1", ware(ROHR, "10"));
        verknuepfe(ls, ab);
    }

    @Test
    @DisplayName("Alte Rechnung gutgeschrieben: Sie nimmt der neuen nichts weg, auch nicht ihren Lieferschein")
    void gutgeschrieben() {
        bestelltSindZwanzig();
        Long alt = rechnungAn("RE-1", "10", ls);
        Long neu = rechnungAn("RE-2", "10", ab);
        kontrolliere(ls);
        assertThat(zurueckgestellt(neu).text()).startsWith("10 Stk");

        Long papier = rechnungAn("re-1", "10", ab);
        verknuepfe(dokument(LieferantDokumentTyp.GUTSCHRIFT, "GS-1", LocalDateTime.now()), papier);

        assertThat(zurueckgestellt(neu)).as("Gutschrift am Doppel gilt für beide Exemplare").isNull();
        assertThat(zurueckgestellt(alt)).isNull();
    }

    @Test
    @DisplayName("Die Rechnung selbst hat eine Gutschrift, auch an ihrem Doppel: fehlende Ware ist unklar")
    void selbstGutgeschrieben() {
        Long re = rechnungAn("RE-1", "12", ab);
        kontrolliere(ls);
        assertThat(zurueckgestellt(re).text()).startsWith("2 Stk");

        Long papier = rechnungAn("re-1", "12", ab);
        verknuepfe(dokument(LieferantDokumentTyp.GUTSCHRIFT, "GS-1", LocalDateTime.now()), papier);

        assertThat(zurueckgestellt(re)).isNull();
        assertThat(zurueckgestellt(papier)).isNull();
    }

    @Test
    @DisplayName("Anzahlung und Schlussrechnung über dieselben 10 Rohre: unklar, also kein Hinweis")
    void anzahlung() {
        rechnungAn("RE-1", "10", ab);
        Long schluss = rechnungAn("RE-2", "10", ab);
        kontrolliere(ls);

        assertThat(zurueckgestellt(schluss)).isNull();
    }

    @Test
    @DisplayName("Zusammen genau so viel wie bestellt: Es fehlt wirklich etwas")
    void zusammenWieBestellt() {
        bestelltSindZwanzig();
        rechnungAn("RE-1", "10", ab);
        Long zweite = rechnungAn("RE-2", "10", ab);
        kontrolliere(ls);

        assertThat(zurueckgestellt(zweite).text()).startsWith("10 Stk");
    }

    @Test
    @DisplayName("Nur der doppelt berechnete Artikel ist unklar, ein anderer fehlt trotzdem")
    void jeArtikel() {
        Long auftrag = bestellung("AB-2", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        Long lieferung = lieferschein("LS-2", ware(ROHR, "10"), ware(FLACHSTAHL, "3"));
        verknuepfe(lieferung, auftrag);
        rechnungAn("RE-1", "10", auftrag);
        Long schluss = rechnung("RE-2", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        verknuepfe(schluss, auftrag);
        datum(schluss, LocalDate.of(2026, 9, 20));
        kontrolliere(lieferung);

        assertThat(zurueckgestellt(schluss).text()).startsWith("2 Stk " + FLACHSTAHL);
    }

    @Test
    @DisplayName("Eine Rechnung allein über mehr als bestellt: Die Ware fehlt")
    void alleinZuViel() {
        Long re = rechnungAn("RE-1", "12", ab);
        kontrolliere(ls);

        assertThat(zurueckgestellt(re).text()).startsWith("2 Stk");
    }

    @Test
    @DisplayName("Steht die bestellte Menge nicht in der Bestellung, ist eine zweite Rechnung darüber unklar")
    void bestellmengeUnbekannt() {
        Long leer = bestellung("AB-2");
        Long lieferung = lieferschein("LS-2", ware(ROHR, "10"));
        verknuepfe(lieferung, leer);
        rechnungAn("RE-1", "10", leer);
        Long zweite = rechnungAn("RE-2", "10", leer);
        kontrolliere(lieferung);

        assertThat(zurueckgestellt(zweite)).isNull();
    }

    private void bestelltSindZwanzig() {
        tx.executeWithoutResult(s -> em.createQuery("UPDATE LieferantDokumentPosition p SET p.menge = 20 "
                + "WHERE p.geschaeftsdokument.id = :id").setParameter("id", ab).executeUpdate());
    }

    private Long rechnungAn(String nummer, String rohre, Long beleg) {
        Long re = rechnung(nummer, ware(ROHR, rohre));
        verknuepfe(re, beleg);
        return re;
    }
}
