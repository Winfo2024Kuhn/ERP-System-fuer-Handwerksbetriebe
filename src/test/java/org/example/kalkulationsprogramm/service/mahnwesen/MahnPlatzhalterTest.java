package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.service.skonto.SkontoTexte;
import org.junit.jupiter.api.Test;

class MahnPlatzhalterTest {

    private static final LocalDate HEUTE = LocalDate.of(2027, 1, 2);

    /** Ein Textbaustein mit Skonto darf in der Mahnung weder roh stehen noch ein Skonto anbieten. */
    @Test
    void mahnungNenntKeinSkontoAuchWennDieRechnungEinesHat() {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setDokumentid("RE-2026-001");
        rechnung.setBruttoBetrag(new BigDecimal("1190.00"));
        rechnung.setRechnungsdatum(HEUTE.minusDays(20));
        rechnung.uebernimmSkonto(new Skonto(new BigDecimal("2"), 30));

        var ctx = MahnPlatzhalter.kontext(new MahnungAngaben(rechnung, Mahnstufe.ZAHLUNGSERINNERUNG, "RE-2026-001-Z",
                HEUTE, HEUTE.plusDays(7), 6, false), new AusgangsGeschaeftsDokument());

        assertThat(ctx).containsAllEntriesOf(SkontoTexte.leer());
    }
}
