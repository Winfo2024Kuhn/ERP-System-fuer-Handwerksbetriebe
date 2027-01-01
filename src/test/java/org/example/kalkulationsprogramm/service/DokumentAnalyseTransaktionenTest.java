package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
        return Stream.of(
                zeile(service, "analysiereDokument", Propagation.REQUIRED, LieferantDokument.class),
                zeile(service, "analysiereDokument", Propagation.REQUIRES_NEW, LieferantDokument.class, Path.class),
                zeile(service, "reanalysiereDokumentById", Propagation.REQUIRES_NEW, Long.class),
                zeile(service, "relinkAlleDokumente", Propagation.REQUIRED),
                zeile(service, "relinkAlleDokumenteOhneTextsuche", Propagation.REQUIRED),
                zeile(service, "relinkDokumenteByLieferant", Propagation.REQUIRED, Long.class),
                zeile(service, "performRelink", null, LieferantDokument.class),
                zeile(service, "performRelink", null, LieferantDokument.class, List.class),
                zeile(service, "verknuepfeDokumenteNeu", null, List.class),
                zeile(service, "positionenNachlesen", null, Long.class),
                zeile(service, "analyzeAndReturnData", null, Path.class, String.class),
                zeile(service, "analyzeFile", null, Path.class, String.class),
                zeile(service, "analyzeFile", null, Path.class, String.class, boolean.class),
                zeile(service, "analyzeFileForMultipleInvoices", null, Path.class, String.class),
                zeile(service, "rufKiMitPrompt", null, byte[].class, String.class, String.class),
                zeile(service, "rufKiMitPrompt", null, byte[].class, String.class, String.class, boolean.class));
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
}
