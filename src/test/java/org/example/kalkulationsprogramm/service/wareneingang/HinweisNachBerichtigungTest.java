package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.EINHEIT_PRUEFEN;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.NOCH_OFFEN;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.UNSICHER;

import java.math.BigDecimal;
import java.util.List;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Die Hinweise nach einer Berichtigung, ohne Datenbank. */
class HinweisNachBerichtigungTest {

    private static final String ROHR = "Rundrohr 42,4x2 verzinkt";

    @Test
    @DisplayName("Früher Geliefertes zählt mit")
    void schonGeliefert() {
        WareneingangPosition p = position(ROHR, "10", "3", "7", NOCH_OFFEN);
        rechne(p);
        assertThat(p.getHinweis()).isNull();
    }

    @Test
    @DisplayName("Derselbe Artikel in zwei Zeilen: Beide zählen zusammen und bekommen denselben Hinweis")
    void zweiZeilen() {
        WareneingangPosition a = position(ROHR, "10", null, "5", NOCH_OFFEN);
        WareneingangPosition b = position(ROHR, "10", null, "5", NOCH_OFFEN);
        WareneingangPosition anderer = position("Flachstahl 50x5 S235JR", "10", null, "8", NOCH_OFFEN);
        rechne(a, b, anderer);
        assertThat(a.getHinweis()).isNull();
        assertThat(b.getHinweis()).isNull();
        assertThat(anderer.getHinweis()).as("nicht geändert").isEqualTo(NOCH_OFFEN);
    }

    @Test
    @DisplayName("Unsicher, andere Einheit, ohne Menge oder nicht bestellt: Das Programm rät nicht")
    void nichtRaten() {
        WareneingangPosition unsicher = position(ROHR, "10", null, "10", UNSICHER);
        WareneingangPosition einheit = position(ROHR, "10", null, "10", EINHEIT_PRUEFEN);
        WareneingangPosition meter = position(ROHR, "10", null, "10", NOCH_OFFEN);
        meter.setBestelltEinheit("m");
        WareneingangPosition ohneMenge = position(ROHR, "10", null, null, NOCH_OFFEN);
        WareneingangPosition ohneBestellung = position(ROHR, null, null, "10", null);
        List.of(unsicher, einheit, meter, ohneMenge, ohneBestellung).forEach(p -> {
            WareneingangHinweis vorher = p.getHinweis();
            rechne(p);
            assertThat(p.getHinweis()).isEqualTo(vorher);
        });
    }

    private static void rechne(WareneingangPosition geaendert, WareneingangPosition... weitere) {
        WareneingangKontrolle kontrolle = new WareneingangKontrolle();
        kontrolle.nimmAuf(geaendert);
        List.of(weitere).forEach(kontrolle::nimmAuf);
        HinweisNachBerichtigung.rechneNeu(kontrolle, List.of(geaendert));
    }

    private static WareneingangPosition position(String text, String bestellt, String schon, String angekommen,
                                                 WareneingangHinweis hinweis) {
        WareneingangPosition p = new WareneingangPosition();
        p.setBezeichnung(text);
        p.setEinheit("Stk");
        p.setBestelltEinheit("Stk");
        p.setBestellt(zahl(bestellt));
        p.setSchonGeliefert(zahl(schon));
        p.setLautLieferschein(zahl("5"));
        p.setAngekommen(zahl(angekommen));
        p.setHinweis(hinweis);
        return p;
    }

    private static BigDecimal zahl(String text) {
        return text == null ? null : new BigDecimal(text);
    }
}
