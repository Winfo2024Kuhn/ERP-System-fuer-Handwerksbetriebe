package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.junit.jupiter.api.Test;

/** Der Prüfwert ändert sich genau dann, wenn der Mitarbeiter etwas anderes kontrollieren würde. */
class PositionenStandTest {

    private static final Position ROHR = position("L1", "Rohr", null, "Stk", "4", "4", null);

    @Test
    void auchOhnePositionenGesetzt() {
        assertThat(PositionenStand.von(List.of())).isNotBlank().isEqualTo(PositionenStand.von(List.of()))
                .isNotEqualTo(PositionenStand.von(List.of(ROHR)));
    }

    @Test
    void jedeAngabeZurWareZaehlt() {
        assertThat(List.of(ROHR, position("L2", "Rohr", null, "Stk", "4", "4", null),
                position("L1", "Rohr2", null, "Stk", "4", "4", null), position("L1", "Rohr", "2", "Stk", "4", "4", null),
                position("L1", "Rohr", null, "m", "4", "4", null), position("L1", "Rohr", null, "Stk", "5", "4", null),
                position("L1", "Rohr", null, "Stk", "4", "5", null), position("L1", "Rohr", null, "Stk", "4", null, null),
                position("L1", "Rohr", null, "Stk", null, "4", null)))
                .extracting(p -> PositionenStand.von(List.of(p))).doesNotHaveDuplicates();
    }

    @Test
    void schreibweiseDerMengeUndReihenfolgeZaehlenNicht() {
        Position zwei = position("L2", "Blech", null, "Stk", null, "100", null);
        assertThat(PositionenStand.von(List.of(ROHR, zwei))).isEqualTo(PositionenStand.von(
                List.of(position("L2", "Blech", null, "Stk", null, "1E+2", null),
                        position("L1", "Rohr", null, "Stk", "4.000", "4.0", null))));
    }

    /** Ein anderer Lieferschein zur selben Bestellung ändert nichts an dieser Lieferung. */
    @Test
    void andereLieferungenZaehlenNicht() {
        assertThat(PositionenStand.von(List.of(position("L1", "Rohr", null, "Stk", "4", "4", "6"))))
                .isEqualTo(PositionenStand.von(List.of(ROHR)));
    }

    @Test
    void feldgrenzenVerschwimmenNicht() {
        assertThat(PositionenStand.von(List.of(position("L1", "Rohr", "12", "Stk", null, null, null))))
                .isNotEqualTo(PositionenStand.von(List.of(position("L1", "Rohr1", "2", "Stk", null, null, null))));
        assertThat(PositionenStand.von(List.of(position("L1", "Rohr", "", "Stk", null, null, null))))
                .isNotEqualTo(PositionenStand.von(List.of(position("L1", "Rohr", null, "Stk", null, null, null))));
    }

    private static Position position(String schluessel, String bezeichnung, String artikelnummer, String einheit,
            String bestellt, String laut, String schonGeliefert) {
        return new Position(schluessel, bezeichnung, artikelnummer, null, null, null, einheit, zahl(bestellt), "Stk",
                zahl(laut), zahl(schonGeliefert), schonGeliefert == null ? null : WareneingangHinweis.NOCH_OFFEN);
    }

    private static BigDecimal zahl(String wert) {
        return wert == null ? null : new BigDecimal(wert);
    }
}
