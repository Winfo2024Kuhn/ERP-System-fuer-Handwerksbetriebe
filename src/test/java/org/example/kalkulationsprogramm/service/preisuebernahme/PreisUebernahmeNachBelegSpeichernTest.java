package org.example.kalkulationsprogramm.service.preisuebernahme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.service.PreisUebernahmeEvent;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Preisübernahme nach dem Speichern eines Belegs aus dem Mail-Weg: welche Positionen, welcher Typ,
 * welche Quelle. Dummy-Daten.
 */
@ExtendWith(MockitoExtension.class)
class PreisUebernahmeNachBelegSpeichernTest {

    @Mock private ApplicationEventPublisher eventPublisher;

    private PreisUebernahmeNachBelegSpeichern nachBelegSpeichern;
    private Lieferanten lieferant;
    private LieferantDokument dokument;

    @BeforeEach
    void setUp() {
        nachBelegSpeichern = new PreisUebernahmeNachBelegSpeichern(eventPublisher);
        lieferant = new Lieferanten();
        lieferant.setId(10L);
        lieferant.setLieferantenname("Muster Stahl KG");
        dokument = new LieferantDokument();
        dokument.setId(5L);
        dokument.setLieferant(lieferant);
    }

    private static AusgelesenePosition ware(String nummer, String preis) {
        return new AusgelesenePosition(PositionsArt.WARE, nummer, "Flachstahl 50x5", new BigDecimal("12"),
                "kg", preis == null ? null : new BigDecimal(preis), "1 kg", new BigDecimal("30.00"));
    }

    private LieferantGeschaeftsdokument analyse(String datenquelle, LieferantDokumentTyp erkannt,
            LieferantDokumentTyp ausgewiesen, List<AusgelesenePosition> positionen) {
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDatenquelle(datenquelle);
        gd.setDetectedTyp(erkannt);
        gd.setPreisTyp(ausgewiesen);
        gd.setDokumentNummer("RE-2026-0815");
        gd.setDokumentDatum(LocalDate.of(2026, 11, 3));
        gd.setAusgelesenePositionen(positionen);
        return gd;
    }

    private PreisUebernahmeEvent gemeldet() {
        ArgumentCaptor<PreisUebernahmeEvent> captor = ArgumentCaptor.forClass(PreisUebernahmeEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("ZUGFeRD-Rechnung mit ausgewiesenem Typ: Positionen gehen als Rechnungspreis in die Übernahme")
    void zugferdRechnungMeldetPreise() {
        nachBelegSpeichern.meldeAn(dokument, analyse("ZUGFERD", LieferantDokumentTyp.RECHNUNG,
                LieferantDokumentTyp.RECHNUNG, List.of(ware("4711", "2.50"))));

        PreisUebernahmeEvent event = gemeldet();
        assertThat(event.lieferant()).isSameAs(lieferant);
        assertThat(event.quelle()).isEqualTo(PreisQuelle.RECHNUNG);
        assertThat(event.belegnummer()).isEqualTo("RE-2026-0815");
        assertThat(event.dokumentDatum()).isEqualTo(
                Date.from(LocalDate.of(2026, 11, 3).atStartOfDay(ZoneId.systemDefault()).toInstant()));
        assertThat(event.positionen()).containsExactly(
                new PreisUebernahmeService.Position("4711", new BigDecimal("2.50"), "1 kg", "kg"));
    }

    @Test
    @DisplayName("ZUGFeRD/XML ohne ausgewiesenen Typ: kein Preis, auch wenn die Anzeige „Rechnung“ rät")
    void strukturiertOhneAusgewiesenenTypMeldetNichts() {
        nachBelegSpeichern.meldeAn(dokument, analyse("XML", LieferantDokumentTyp.RECHNUNG, null,
                List.of(ware("4711", "2.50"))));

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("KI-Analyse: der von der KI erkannte Typ zählt (Angebot → Angebotsquelle)")
    void kiAngebotMeldetAngebotspreis() {
        nachBelegSpeichern.meldeAn(dokument, analyse(null, LieferantDokumentTyp.ANGEBOT, null,
                List.of(ware("4711", "2.50"))));

        assertThat(gemeldet().quelle()).isEqualTo(PreisQuelle.ANGEBOT_EMAIL);
    }

    @Test
    @DisplayName("Lieferschein, Gutschrift und Sonstiges schreiben keine Preise")
    void andereTypenMeldenNichts() {
        nachBelegSpeichern.meldeAn(dokument, analyse(null, LieferantDokumentTyp.LIEFERSCHEIN, null,
                List.of(ware("4711", "2.50"))));
        nachBelegSpeichern.meldeAn(dokument, analyse("ZUGFERD", LieferantDokumentTyp.GUTSCHRIFT,
                LieferantDokumentTyp.GUTSCHRIFT, List.of(ware("4711", "2.50"))));

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Nur Warenpositionen; ohne Positionen, ohne Analyse oder ohne Lieferant keine Meldung")
    void nurWareUndRandfaelle() {
        AusgelesenePosition fracht = new AusgelesenePosition(PositionsArt.NEBENKOSTEN, "FR1", "Fracht",
                BigDecimal.ONE, "Stk", new BigDecimal("15.00"), null, new BigDecimal("15.00"));
        nachBelegSpeichern.meldeAn(dokument, analyse(null, LieferantDokumentTyp.RECHNUNG, null, List.of(fracht)));
        nachBelegSpeichern.meldeAn(dokument, analyse(null, LieferantDokumentTyp.RECHNUNG, null, null));
        nachBelegSpeichern.meldeAn(dokument, null);
        nachBelegSpeichern.meldeAn(null, analyse(null, LieferantDokumentTyp.RECHNUNG, null,
                List.of(ware("4711", "2.50"))));
        LieferantDokument ohneLieferant = new LieferantDokument();
        nachBelegSpeichern.meldeAn(ohneLieferant, analyse(null, LieferantDokumentTyp.RECHNUNG, null,
                List.of(ware("4711", "2.50"))));
        verify(eventPublisher, never()).publishEvent(any());

        nachBelegSpeichern.meldeAn(dokument, analyse(null, LieferantDokumentTyp.RECHNUNG, null,
                List.of(fracht, ware("4711", "2.50"))));
        assertThat(gemeldet().positionen()).extracting(PreisUebernahmeService.Position::externeArtikelnummer)
                .containsExactly("4711");
    }
}
