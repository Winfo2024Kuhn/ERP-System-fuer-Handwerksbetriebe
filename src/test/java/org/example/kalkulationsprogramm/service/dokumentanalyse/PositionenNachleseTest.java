package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentAnalyseTestAufbau.mitDaten;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.example.kalkulationsprogramm.service.PositionenNichtLesbarException;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.example.kalkulationsprogramm.service.ki.KiModellStufe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Positionen eines schon gespeicherten Belegs nachträglich per KI lesen. */
class PositionenNachleseTest {

    private static final String POSITIONEN = "{\"artikelPositionen\":[{\"bezeichnung\":\"Flachstahl\"}]}";

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;
    private LieferantDokument beleg;
    private LieferantGeschaeftsdokument daten;

    @BeforeEach
    void setUp() throws Exception {
        analyse = new DokumentAnalyseTestAufbau(ablage);
        beleg = analyse.belegMitPdf(60L, LieferantDokumentTyp.LIEFERSCHEIN);
        daten = mitDaten(beleg, "LS-1", null);
        daten.setAiRawJson("{\"dokumentNummer\":\"LS-1\",\"artikelPositionen\":[]}");
        when(analyse.positionen.ersetzePositionen(any(), any(), any())).thenReturn(1);
    }

    @Test
    @DisplayName("Laden und Speichern in kurzen Transaktionen, der KI-Aufruf außerhalb")
    void kiAusserhalbDerTransaktion() {
        List<String> ablauf = new ArrayList<>();
        when(analyse.dokumente.findById(60L)).thenAnswer(a -> {
            ablauf.add("laden, Transaktion: " + analyse.transaktionLaeuft());
            return Optional.of(beleg);
        });
        when(analyse.positionen.ersetzePositionen(any(), any(), any())).thenAnswer(a -> {
            ablauf.add("speichern, Transaktion: " + analyse.transaktionLaeuft());
            return 1;
        });
        analyse.kiAntwortet(POSITIONEN);

        assertThat(analyse.liesPositionenNach(60L)).isEqualTo(1);

        assertThat(ablauf).containsExactly("laden, Transaktion: true", "laden, Transaktion: true",
                "speichern, Transaktion: true");
        assertThat(analyse.kiAufrufe).singleElement().satisfies(aufruf -> {
            assertThat(aufruf.inTransaktion()).isFalse();
            assertThat(aufruf.stufe()).isEqualTo(KiModellStufe.STANDARD);
            assertThat(aufruf.text()).isEqualTo("Lies alle Positionen dieses Dokuments aus.");
            assertThat(aufruf.mimeType()).isEqualTo("application/pdf");
        });
    }

    @Test
    @DisplayName("Zweiter Lauf für denselben Beleg wird abgelehnt, danach geht es wieder")
    void zweiterLauf() {
        AtomicReference<Throwable> zweiter = new AtomicReference<>();
        Runnable zweiterLauf = () -> zweiter.set(catchThrowable(() -> analyse.liesPositionenNach(60L)));
        analyse.kiAntwortet(zweiterLauf, POSITIONEN, POSITIONEN);

        assertThat(analyse.liesPositionenNach(60L)).isEqualTo(1);

        assertThat(zweiter.get()).isInstanceOf(PositionenNichtLesbarException.class)
                .hasMessage("Die Positionen werden gerade schon ausgelesen");
        assertThat(analyse.liesPositionenNach(60L)).isEqualTo(1);
    }

    @Test
    @DisplayName("Jemand speichert den Beleg gerade: klare Meldung, nichts gespeichert")
    void belegGeradeGesperrt() {
        analyse.kiAntwortet(POSITIONEN);
        analyse.belegBleibtGesperrt();

        assertThatThrownBy(() -> analyse.liesPositionenNach(60L))
                .isInstanceOf(PositionenNichtLesbarException.class)
                .hasMessage("Das Dokument wird gerade gespeichert. Bitte versuch es gleich noch einmal.");
        verify(analyse.positionen, never()).ersetzePositionen(any(), any(), any());
    }

    @Test
    @DisplayName("KI liefert nichts: Meldung, nichts gespeichert, ein neuer Versuch bleibt möglich")
    void kiLiefertNichts() {
        analyse.kiAntwortet(new KiAnbieterFehler("Anfrage abgelehnt.", 400, false), POSITIONEN);

        assertThatThrownBy(() -> analyse.liesPositionenNach(60L))
                .isInstanceOf(PositionenNichtLesbarException.class)
                .hasMessage("Die KI konnte die Positionen nicht vollständig lesen");
        verifyNoInteractions(analyse.positionen, analyse.geschaeftsdaten);

        assertThat(analyse.liesPositionenNach(60L)).isEqualTo(1);
    }

    @Test
    @DisplayName("Beleg fehlt, hat noch keine Geschäftsdaten oder die falsche Art: kein KI-Aufruf")
    void nichtNachlesbar() throws Exception {
        LieferantDokument ohneDaten = analyse.belegMitPdf(61L, LieferantDokumentTyp.RECHNUNG);
        mitDaten(analyse.belegMitPdf(62L, LieferantDokumentTyp.SONSTIG), "K-1", null);
        mitDaten(analyse.belegMitPdf(63L, null), "K-2", null);

        assertThatThrownBy(() -> analyse.liesPositionenNach(999L))
                .isInstanceOf(NoSuchElementException.class).hasMessage("Dokument nicht gefunden");
        assertThatThrownBy(() -> analyse.liesPositionenNach(ohneDaten.getId()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Dokument ist noch nicht analysiert");
        for (long id : new long[] { 62L, 63L }) {
            assertThatThrownBy(() -> analyse.liesPositionenNach(id)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Für diesen Dokumenttyp werden keine Positionen ausgelesen");
        }
        assertThat(analyse.kiAufrufe).isEmpty();
    }

    @Test
    @DisplayName("Datei fehlt: Meldung ohne Pfad, kein KI-Aufruf")
    void dateiFehlt() {
        mitDaten(analyse.beleg(64L, LieferantDokumentTyp.RECHNUNG, "fehlt.pdf"), "RE-1", null);

        assertThatThrownBy(() -> analyse.liesPositionenNach(64L))
                .isInstanceOf(PositionenNichtLesbarException.class).hasMessage("Datei zum Dokument nicht gefunden");
        assertThat(analyse.kiAufrufe).isEmpty();
    }

    @Test
    @DisplayName("Belegart während des KI-Laufs geändert: nichts wird gespeichert")
    void belegartInzwischenGeaendert() {
        Runnable aendern = () -> beleg.setTyp(LieferantDokumentTyp.SONSTIG);
        analyse.kiAntwortet(aendern, POSITIONEN);

        assertThatThrownBy(() -> analyse.liesPositionenNach(60L)).isInstanceOf(IllegalArgumentException.class);

        verify(analyse.positionen, never()).ersetzePositionen(any(), any(), any());
        assertThat(daten.getAiRawJson()).doesNotContain("Flachstahl");
    }

    @Test
    @DisplayName("Ohne gespeicherte KI-Antwort (E-Rechnung): Positionen ja, Geschäftsdaten bleiben unberührt")
    void ohneKiAntwort() {
        daten.setAiRawJson(null);
        analyse.kiAntwortet(POSITIONEN);

        assertThat(analyse.liesPositionenNach(60L)).isEqualTo(1);

        assertThat(daten.getAiRawJson()).isNull();
        verify(analyse.geschaeftsdaten, never()).save(any());
        verify(analyse.positionen).ersetzePositionen(same(daten), eq(LieferantDokumentTyp.LIEFERSCHEIN), any());
    }
}
