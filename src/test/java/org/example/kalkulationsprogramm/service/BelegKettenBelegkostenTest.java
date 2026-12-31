package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.service.beleg.BelegkostenZuordnung;
import org.example.kalkulationsprogramm.service.beleg.KostenstellenVorschlag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

/**
 * „Kosten zuordnen“ mit einem Fenster, das schon länger offen ist: Hat sich der Beleg inzwischen geändert, darf
 * die Kostenstelle nicht mehr an ihn, sonst zählten die Kosten doppelt oder gar nicht.
 */
@Import({BelegkostenZuordnung.class, org.example.kalkulationsprogramm.service.beleg.BelegAnteilWunsch.class})
class BelegKettenBelegkostenTest extends BelegKettenTestBasis {

    @Autowired private BelegkostenZuordnung belegkosten;
    @MockitoBean private KostenstellenVorschlag vorschlag;

    @Test
    void doppel_409() {
        Long lieferantId = lieferant("Muster GmbH");
        dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 6, 10), "100.00", "119.00");

        abgelehnt(b -> b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow()),
                "Diese Rechnung gibt es bei diesem Lieferanten schon. Ordne sie unter Bestellungen zu.");
    }

    @Test
    void storniert_409() {
        abgelehnt(b -> b.setStorniertDurchBelegId(99L), "Dieser Beleg wurde storniert und trägt keine Kosten mehr.");
    }

    @Test
    void gegenbuchung_409() {
        abgelehnt(b -> b.setStornoFuerBelegId(99L), "Dieser Beleg wurde storniert und trägt keine Kosten mehr.");
    }

    @Test
    void verworfen_409() {
        abgelehnt(b -> b.setStatus(BelegStatus.VERWORFEN), "Dieser Beleg wurde verworfen und trägt keine Kosten mehr.");
    }

    @Test
    void inDerKette_409() {
        Long belegId = rechnungsBeleg(b -> { });
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        abgelehnt(belegId, "Dieser Beleg steht inzwischen unter Bestellungen. Ordne ihn dort zu.");
    }

    /** Ein Lieferschein trägt selbst keine Kosten; was am Beleg steht, zählt weiter dort. */
    @Test
    void eigenerLieferschein_darfZugeordnetWerden() {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long belegId = rechnungsBeleg(b -> b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN));
        aendern(belegId, r -> r.setLieferantId(lieferant("Muster GmbH")));

        assertThat(belegkosten.ordneZu(belegId, alles(fuhrpark), null)).isEqualTo(1);

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
    }

    /** Beim Prüfen entsteht erst das Lieferanten-Dokument; Kosten davor zählten mit derselben Mail doppelt. */
    @ParameterizedTest
    @CsvSource({"RECHNUNG, BANK, Prüf die Rechnung zuerst unter Belege.",
            "GUTSCHRIFT, BANK, Prüf die Rechnung zuerst unter Belege.",
            "RECHNUNG, KASSE_AUSGABE, Prüf die Rechnung zuerst in der Kasse."})
    void ungepruefteRechnung_400(LieferantDokumentTyp art, BelegKategorie kategorie, String meldung) {
        Long fuhrpark = kostenstelle("Fuhrpark");
        Long belegId = rechnungsBeleg(b -> {
            b.setDokumentTyp(art);
            b.setBelegKategorie(kategorie);
        });

        assertThatThrownBy(() -> belegkosten.ordneZu(belegId, alles(fuhrpark), null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(meldung);

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");
    }

    private void abgelehnt(Consumer<Beleg> anpassen, String meldung) {
        abgelehnt(rechnungsBeleg(anpassen), meldung);
    }

    private void abgelehnt(Long belegId, String meldung) {
        Long fuhrpark = kostenstelle("Fuhrpark");

        assertThatThrownBy(() -> belegkosten.ordneZu(belegId, alles(fuhrpark), null))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getReason()).isEqualTo(meldung);
                });

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");
        tx.executeWithoutResult(s -> assertThat(belegRepository.findById(belegId).orElseThrow().getKostenstelle())
                .isNull());
    }

    private static List<ProjektAnteil> alles(Long kostenstelleId) {
        ProjektAnteil a = new ProjektAnteil();
        a.kostenstelleId = kostenstelleId;
        a.prozentanteil = new BigDecimal("100");
        return List.of(a);
    }
}
