package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.time.LocalDate;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Prüfen, wenn der Monat des Belegs schon abgeschlossen ist: Bargeld darf seinen festen Bestand nicht mehr ändern,
 * eine nachgereichte Rechnung dagegen ist Alltag und wird mit dem nächsten Abschluss fest gebucht.
 */
class BelegMonatAbgeschlossenTest extends BelegKettenTestBasis {

    private static final LocalDate IM_JUNI = LocalDate.of(2026, 6, 10);
    private static final LocalDate IM_JULI = LocalDate.of(2026, 7, 2);

    @BeforeEach
    void juniIstAbgeschlossen() {
        doAnswer(aufruf -> {
            LocalDate datum = aufruf.getArgument(0);
            if (datum != null && datum.isBefore(LocalDate.of(2026, 7, 1))) {
                throw new KassenbuchGesperrtException("Der Monat dieses Datums ist bereits abgeschlossen.");
            }
            return null;
        }).when(schreibschutz).assertMonatOffen(any());
    }

    @Test
    void barerBeleg_pruefenGesperrt_mitNeuemDatumOderVerworfenGehtEsWeiter() {
        Long id = bon(b -> b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE));

        gesperrt(() -> aendern(id, r -> { }));
        assertThat(gespeichert(id).getStatus()).isEqualTo(BelegStatus.NEU);

        speichern(id, r -> r.setNotiz("Zwischenspeichern geht"));
        aendern(id, r -> r.setBelegDatum(IM_JULI));
        assertThat(gespeichert(id).getStatus()).isEqualTo(BelegStatus.VALIDIERT);

        Long zweiter = bon(b -> b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE));
        assertThat(bearbeitung.verwerfen(zweiter, "Zu spät", null)).isTrue();
    }

    @Test
    void wechselAufBar_gesperrt_geprueftUndUngeprueft() {
        Long geprueft = bon(b -> b.setStatus(BelegStatus.VALIDIERT));
        Long neu = bon(b -> { });
        Long konto = tx.execute(s -> konto().getId());
        Consumer<BelegDto.UpdateRequest> bar = r -> {
            r.setZahlungsart("Bar");
            r.setSachkontoId(konto);
        };

        gesperrt(() -> speichern(geprueft, bar));
        gesperrt(() -> speichern(neu, bar));
        assertThat(gespeichert(geprueft).getBelegKategorie()).isEqualTo(BelegKategorie.UNZUGEORDNET);
    }

    @Test
    void bargeldInDenMonatVerschieben_gesperrt_auchOhnePruefen() {
        Long id = bon(b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setBelegDatum(IM_JULI);
        });

        gesperrt(() -> speichern(id, r -> r.setBelegDatum(IM_JUNI)));
    }

    /** Was schon vorher im Kassenbuch stand, bleibt änderbar: Sonst ließe sich ein alter Fall nie klären. */
    @Test
    void schonGepruefterBarbeleg_bleibtAenderbar() {
        Long id = bon(b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setStatus(BelegStatus.VALIDIERT);
        });

        speichern(id, r -> r.setNotiz("ok"));
        speichern(id, r -> r.setBelegDatum(IM_JULI));

        assertThat(gespeichert(id).getBelegDatum()).isEqualTo(IM_JULI);
    }

    @Test
    void nachgereichteRechnung_pruefenUndDatumBerichtigenErlaubt() {
        Long lieferantId = lieferant("Muster GmbH");
        Long id = rechnungsBeleg(b -> b.setBelegDatum(IM_JULI));

        BelegDto.Response antwort = aendern(id, r -> {
            r.setLieferantId(lieferantId);
            r.setBelegDatum(IM_JUNI);
        });

        assertThat(antwort.getUebernahme()).isEqualTo("OFFENE_POSTEN");
        assertThat(gespeichert(id)).returns(IM_JUNI, Beleg::getBelegDatum)
                .returns(BelegStatus.VALIDIERT, Beleg::getStatus);
    }

    private static void gesperrt(org.assertj.core.api.ThrowableAssert.ThrowingCallable speichern) {
        assertThatThrownBy(speichern).isInstanceOf(KassenbuchGesperrtException.class)
                .hasMessage("Der Monat dieses Datums ist bereits abgeschlossen.");
    }

    private Long bon(Consumer<Beleg> anpassen) {
        return rechnungsBeleg(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.BELEG);
            b.setBelegDatum(IM_JUNI);
            anpassen.accept(b);
        });
    }

    private Beleg gespeichert(Long id) {
        return tx.execute(s -> belegRepository.findById(id).orElseThrow());
    }
}
