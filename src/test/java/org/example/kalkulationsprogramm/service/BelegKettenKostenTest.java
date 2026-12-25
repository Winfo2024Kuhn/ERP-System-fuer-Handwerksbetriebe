package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.verrechnungslohn.VerrechnungslohnGemeinkostenBlock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * Kosten zählen genau einmal, egal ob sie am Beleg oder am Lieferanten-Dokument hängen. Gemessen mit der echten
 * Abfrage der Kostenstellen-Auswertung, vor und nach dem Eintragen des Lieferanten.
 */
@Import(VerrechnungslohnGemeinkostenBlock.class)
class BelegKettenKostenTest extends BelegKettenTestBasis {

    @Autowired private VerrechnungslohnGemeinkostenBlock gemeinkosten;

    /** Kostenstelle für den Rest plus Aufteilung: Der Verrechnungslohn zählt beides, vorher wie nachher. */
    @Test
    void verrechnungslohnZaehltAufteilungUndRestGenauEinmal() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long werkstatt = kostenstelle("Werkstatt");
        Long belegId = geprueft(b -> b.setKostenstelle(em.find(Kostenstelle.class, werkstatt)));
        tx.executeWithoutResult(s -> em.persist(
                anteil(belegRepository.findById(belegId).orElseThrow(), fuhrpark, 60, null, 1)));
        assertThat(gemeinkosten()).isEqualByComparingTo("100.00");

        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        assertThat(gemeinkosten()).isEqualByComparingTo("100.00");
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("40.00");
    }

    @ParameterizedTest
    @EnumSource(value = LieferantDokumentTyp.class, names = { "RECHNUNG", "LIEFERSCHEIN", "ANGEBOT", "SONSTIG" })
    void aufteilungZaehltVorherUndNachherGleich(LieferantDokumentTyp art) {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long werkstatt = kostenstelle("Werkstatt");
        Long belegId = geprueft(b -> b.setDokumentTyp(art));
        tx.executeWithoutResult(s -> {
            Beleg b = belegRepository.findById(belegId).orElseThrow();
            em.persist(anteil(b, fuhrpark, 60, null, 4));
            em.persist(anteil(b, werkstatt, null, "25.00", 1));
        });
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("15.00");
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("25.00");

        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("15.00");
        assertThat(summe(fuhrpark, 2028)).isEqualByComparingTo("15.00");
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("25.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
    }

    @Test
    void direkteKostenstelleZaehltVorherUndNachherGleich() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long belegId = geprueft(b -> b.setKostenstelle(em.find(Kostenstelle.class, fuhrpark)));
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");

        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
    }

    @Test
    void ausLieferscheinWirdRechnung_kostenZaehlenWeiterEinmal() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long belegId = geprueft(b -> b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN));
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));
        // „Belegkosten zuordnen“ erlaubt Kosten am Beleg, solange er nur ein Lieferschein ist.
        tx.executeWithoutResult(s -> em.persist(
                anteil(belegRepository.findById(belegId).orElseThrow(), fuhrpark, 100, null, 1)));
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");

        aendern(belegId, r -> r.setDokumentTyp("RECHNUNG"));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
        List<?> amBeleg = tx.execute(s -> em.createQuery("SELECT a FROM BelegKostenstellenAnteil a",
                BelegKostenstellenAnteil.class).getResultList());
        assertThat(amBeleg).isEmpty();
    }

    private Long geprueft(java.util.function.Consumer<Beleg> anpassen) {
        return rechnungsBeleg(b -> {
            b.setStatus(BelegStatus.VALIDIERT);
            anpassen.accept(b);
        });
    }

    private BigDecimal gemeinkosten() {
        return tx.execute(s -> gemeinkosten.berechne(2026).summe());
    }
}
