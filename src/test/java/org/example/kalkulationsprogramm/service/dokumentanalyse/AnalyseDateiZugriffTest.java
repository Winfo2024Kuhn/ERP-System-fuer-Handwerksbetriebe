package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Welche Dateien das Auslesen öffnen darf: die Ablage immer, den Temp-Ordner nur auf ausdrücklichen Wunsch. */
class AnalyseDateiZugriffTest {

    private static final String LIEFERSCHEIN = "{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}";
    /** Liegt im Projekt, also weder in der Ablage noch im Temp-Ordner, und ist lesbar. */
    private static final Path AUSSERHALB = Path.of("src/test/resources/erechnung/xrechnung-ubl.xml");

    /** Beide Ordner liegen im Temp-Ordner des Rechners; nur der erste ist die Ablage. */
    @TempDir
    Path ablage;
    @TempDir
    Path temp;

    private DokumentAnalyseTestAufbau analyse;
    private Path tempDatei;

    @BeforeEach
    void setUp() throws Exception {
        analyse = new DokumentAnalyseTestAufbau(ablage);
        tempDatei = Files.write(temp.resolve("Rechnung_Max_Mustermann.jpg"), new byte[] { 1 });
    }

    @Test
    @DisplayName("Ablage: immer erlaubt, zurück kommt der bereinigte Pfad")
    void ablageErlaubt() throws Exception {
        Path datei = analyse.datei("beleg.jpg", new byte[] { 1 });
        Path umweg = ablage.resolve("unterordner").resolve("..").resolve("beleg.jpg");

        assertThat(analyse.pruefePfad(umweg, false)).isEqualTo(datei);
        assertThat(analyse.pruefePfad(umweg, true)).isEqualTo(datei);
    }

    @Test
    @DisplayName("Temp-Ordner: nur mit Erlaubnis, die Meldung nennt weder Pfad noch Dateinamen")
    void tempNurMitErlaubnis() {
        assertThat(analyse.pruefePfad(tempDatei, true)).isEqualTo(tempDatei);

        assertThatThrownBy(() -> analyse.pruefePfad(tempDatei, false)).isInstanceOf(SecurityException.class)
                .hasMessage("Dateizugriff außerhalb der erlaubten Verzeichnisse");
    }

    @Test
    @DisplayName("Aus der Ablage heraus zeigender Pfad wird abgelehnt")
    void ausbruchAusDerAblage() {
        Path ausbruch = ablage.resolve("..").resolve(temp.getFileName()).resolve(tempDatei.getFileName());

        assertThatThrownBy(() -> analyse.pruefePfad(ausbruch, false)).isInstanceOf(SecurityException.class);
    }

    @Test
    @DisplayName("Ordner statt Datei und fehlende Datei gelten als nicht lesbar")
    void keineDatei() {
        for (Path pfad : new Path[] { ablage, ablage.resolve("fehlt.pdf") }) {
            assertThatThrownBy(() -> analyse.pruefePfad(pfad, false)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Datei ist nicht lesbar oder existiert nicht");
        }
    }

    @Test
    @DisplayName("Vorschau, Lesen ohne Speichern und übergebene Datei dürfen aus dem Temp-Ordner lesen")
    void wegeMitTemp() throws Exception {
        analyse.kiAntwortet(LIEFERSCHEIN, LIEFERSCHEIN, LIEFERSCHEIN, LIEFERSCHEIN);

        assertThat(analyse.vorschau(tempDatei, "foto.jpg")).isNotNull();
        assertThat(analyse.vorschauMehrere(tempDatei, "foto.jpg")).hasSize(1);
        assertThat(analyse.liesOhneSpeichern(tempDatei, "foto.jpg").getDokumentNummer()).isEqualTo("LS-1");
        assertThat(analyse.analysiere(analyse.beleg(70L, null, "foto.jpg"), tempDatei)).isNotNull();
    }

    @Test
    @DisplayName("Außerhalb beider Ordner liest kein Weg, auch nicht über die KI")
    void ausserhalbNie() {
        assertThat(analyse.vorschau(AUSSERHALB, "rechnung.xml")).isNull();
        assertThat(analyse.vorschauMehrere(AUSSERHALB, "rechnung.xml")).isEmpty();
        assertThat(analyse.liesOhneSpeichern(AUSSERHALB, "rechnung.xml")).isNull();
        assertThat(analyse.analysiere(analyse.beleg(71L, null, "rechnung.xml"), AUSSERHALB)).isNull();

        verify(analyse.kiDienst, never()).sende(any(), any(), any());
        verify(analyse.positionen).meldeAuslesenGescheitert(71L);
    }
}
