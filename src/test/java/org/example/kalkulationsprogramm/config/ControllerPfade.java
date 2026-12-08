package org.example.kalkulationsprogramm.config;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Test-Helfer für die Wächter der Bereichs-Sperren (Zeiterfassung, Finanzen): liest alle
 * Endpunkt-Pfade eines Controllers aus seinen Mapping-Annotationen.
 */
final class ControllerPfade {

    private ControllerPfade() {
    }

    /** Alle Pfade (Klassen-Präfix + Methoden-Pfad) eines Controllers. */
    static List<String> von(Class<?> controller) {
        RequestMapping klasse = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
        String[] basen = klasse == null || pfadeAus(klasse).length == 0 ? new String[] { "" } : pfadeAus(klasse);
        List<String> ergebnis = new ArrayList<>();
        for (Method methode : controller.getDeclaredMethods()) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(methode, RequestMapping.class);
            if (mapping == null) {
                continue;
            }
            String[] teile = pfadeAus(mapping).length == 0 ? new String[] { "" } : pfadeAus(mapping);
            for (String basis : basen) {
                for (String teil : teile) {
                    ergebnis.add(basis + teil);
                }
            }
        }
        return ergebnis;
    }

    /** Beispielpfad zum Prüfen gegen Ant-Muster: Platzhalter {@code {id}} werden zu {@code 1}. */
    static String beispiel(String pfad) {
        return pfad.replaceAll("\\{[^}]+}", "1");
    }

    private static String[] pfadeAus(RequestMapping m) {
        return m.path().length > 0 ? m.path() : m.value();
    }
}
