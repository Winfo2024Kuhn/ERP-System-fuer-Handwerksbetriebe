package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.util.function.Consumer;

/** Werte zwischen Geschäftsdaten übertragen, ohne Vorhandenes mit „leer“ zu überschreiben. */
final class Feldwerte {

    private Feldwerte() {
    }

    static <T> void uebernimmWennGesetzt(T wert, Consumer<T> setter) {
        if (wert != null) {
            setter.accept(wert);
        }
    }
}
