package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeAnmeldung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transaktionsgrenzen des Auslesens. Daran hängt, was bei einem Fehler zurückgerollt wird und ob während eines
 * minutenlangen KI-Aufrufs eine Datenbankverbindung offen bleibt. Zieht eine Methode in eine andere Klasse um,
 * ändert sich hier nur die Klasse in der Zeile, nie die Grenze.
 */
class DokumentAnalyseTransaktionenTest {

    /** {@code null} als Grenze: bewusst keine eigene Transaktion. */
    static Stream<Arguments> methoden() {
        Class<?> service = DokumentAnalyseService.class;
        Class<?> verknuepfung = BelegVerknuepfung.class;
        Class<?> vorschau = DokumentVorschau.class;
        Class<?> kiAufruf = DokumentKiAufruf.class;
        return Stream.of(
                zeile(service, "analysiereDokument", Propagation.REQUIRED, LieferantDokument.class),
                zeile(service, "analysiereDokument", Propagation.REQUIRES_NEW, LieferantDokument.class, Path.class),
                zeile(service, "reanalysiereDokumentById", Propagation.REQUIRES_NEW, Long.class),
                zeile(verknuepfung, "relinkAlleDokumente", Propagation.REQUIRED),
                zeile(verknuepfung, "relinkAlleDokumenteOhneTextsuche", Propagation.REQUIRED),
                zeile(verknuepfung, "relinkDokumenteByLieferant", Propagation.REQUIRED, Long.class),
                zeile(verknuepfung, "performRelink", null, LieferantDokument.class),
                zeile(verknuepfung, "performRelink", null, LieferantDokument.class, List.class),
                zeile(verknuepfung, "verknuepfeDokumenteNeu", null, List.class),
                zeile(PositionenNachlese.class, "positionenNachlesen", null, Long.class),
                zeile(service, "analyzeAndReturnData", null, Path.class, String.class),
                zeile(vorschau, "analyzeFile", null, Path.class, String.class),
                zeile(vorschau, "analyzeFileForMultipleInvoices", null, Path.class, String.class),
                zeile(kiAufruf, "rufKiMitPrompt", null, byte[].class, String.class, String.class),
                zeile(kiAufruf, "rufKiMitPrompt", null, byte[].class, String.class, String.class, boolean.class));
    }

    private static Arguments zeile(Class<?> klasse, String methode, Propagation grenze, Class<?>... parameter) {
        return Arguments.of(klasse, methode, List.of(parameter), grenze);
    }

    @ParameterizedTest(name = "{1}{2}: {3}")
    @MethodSource("methoden")
    @DisplayName("Transaktionsgrenze je Methode")
    void grenze(Class<?> klasse, String methode, List<Class<?>> parameter, Propagation erwartet) throws Exception {
        Transactional transaktion = klasse.getMethod(methode, parameter.toArray(Class<?>[]::new))
                .getAnnotation(Transactional.class);

        assertThat(transaktion == null ? null : transaktion.propagation()).isEqualTo(erwartet);
        assertThat(klasse.getAnnotation(Transactional.class)).as("keine Grenze an der ganzen Klasse").isNull();
    }

    /**
     * Die Einzelschritte laufen in der Transaktion des Ablaufs. Mit eigener Grenze würde eine dort geworfene
     * und im Ablauf gefangene Ausnahme die ganze Transaktion zurückrollen.
     */
    @ParameterizedTest
    @ValueSource(classes = {AnalyseDateiZugriff.class, BelegPartnerAbgleich.class, DokumentKiAufruf.class,
            DokumentVorschau.class, ERechnungDatenLeser.class, KiAntwortLeser.class, KiDokumentAnalyse.class,
            KiVorschauLeser.class, PositionenNachlese.class, PreisUebernahmeAnmeldung.class})
    @DisplayName("Einzelschritte haben keine eigene Transaktion")
    void schrittOhneEigeneTransaktion(Class<?> schritt) {
        assertThat(schritt.getAnnotation(Transactional.class)).isNull();
        assertThat(Arrays.stream(schritt.getDeclaredMethods()).filter(m -> m.isAnnotationPresent(Transactional.class)))
                .isEmpty();
    }
}
