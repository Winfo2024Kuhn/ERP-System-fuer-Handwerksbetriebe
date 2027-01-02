package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentAnalyseTestAufbau.mitDaten;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.textbezug.LieferantNeuVerknuepft;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Nachträgliches Verknüpfen aller Belege: wer danach noch im PDF-Text suchen lässt. Welche Belege
 * zusammengehören, prüfen {@code BelegVerknuepfungRelinkTest} und {@code LieferantDokumentAbgleichTest}.
 */
class BelegVerknuepfungTest {

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;
    private LieferantDokument bestaetigung;
    private LieferantDokument rechnung;

    @BeforeEach
    void setUp() {
        analyse = new DokumentAnalyseTestAufbau(ablage);
        bestaetigung = analyse.beleg(80L, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "ab.pdf");
        mitDaten(bestaetigung, "AB-77001", null);
        rechnung = analyse.beleg(81L, LieferantDokumentTyp.RECHNUNG, "re.pdf");
        mitDaten(rechnung, "RE-88001", null).setReferenzNummer("AB-77001");
        LieferantDokument ohneLieferant = analyse.beleg(82L, LieferantDokumentTyp.RECHNUNG, "ohne.pdf");
        mitDaten(ohneLieferant, "RE-99001", null).setReferenzNummer("AB-77001");
        ohneLieferant.setLieferant(null);
        when(analyse.dokumente.findAll()).thenReturn(List.of(bestaetigung, rechnung, ohneLieferant));
        when(analyse.dokumente.findByLieferantIdOrderByUploadDatumDesc(1L))
                .thenReturn(List.of(rechnung, bestaetigung));
    }

    @Test
    @DisplayName("Alle Lieferanten: verknüpft, zählt und stößt die Textsuche je Lieferant an")
    void alleMitTextsuche() {
        assertThat(analyse.verknuepfeAlle()).isEqualTo(1);

        assertThat(rechnung.getVerknuepfteDokumente()).containsExactly(bestaetigung);
        verify(analyse.ereignisse).publishEvent(new LieferantNeuVerknuepft(1L));
        assertThat(analyse.verknuepfeAlle()).as("zweiter Lauf findet nichts Neues").isZero();
    }

    @Test
    @DisplayName("Beim Start: gleiche Verknüpfungen, aber keine Textsuche")
    void alleOhneTextsuche() {
        assertThat(analyse.verknuepfeAlleOhneTextsuche()).isEqualTo(1);

        assertThat(rechnung.getVerknuepfteDokumente()).containsExactly(bestaetigung);
        verifyNoInteractions(analyse.ereignisse);
    }

    @Test
    @DisplayName("Ein Lieferant: Textsuche auch dann, wenn nichts Neues verknüpft wurde")
    void einLieferant() {
        assertThat(analyse.verknuepfeLieferant(1L)).isEqualTo(1);
        verify(analyse.ereignisse).publishEvent(new LieferantNeuVerknuepft(1L));

        assertThat(analyse.verknuepfeLieferant(2L)).isZero();
        verify(analyse.ereignisse).publishEvent(new LieferantNeuVerknuepft(2L));
    }

    @Test
    @DisplayName("Einzelner Beleg ohne Lieferant: keine Suche, kein Ereignis")
    void belegOhneLieferant() {
        rechnung.setLieferant(null);

        analyse.verknuepfe(rechnung);

        assertThat(rechnung.getVerknuepfteDokumente()).isEmpty();
        verify(analyse.dokumente, never()).findByLieferantIdOrderByUploadDatumDesc(any());
        verifyNoInteractions(analyse.ereignisse);
    }
}
