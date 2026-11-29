package org.example.kalkulationsprogramm.service.ki;

import java.util.List;
import java.util.Optional;

/**
 * Zustimmung zu KI-Funktionen mit besonders sensiblen Firmendaten ({@link KiFunktion#brauchtZustimmung()},
 * z. B. {@code BWA_AUSLESEN}): aus, bis ein Admin ausdrücklich zustimmt – auch mit eingerichtetem
 * Anbieter. Die Zustimmung gilt dem Anbieter, der beim Einschalten gewählt war; nach einem Wechsel ist
 * die Funktion wieder aus, bis erneut zugestimmt wird. {@link KiDienst} fragt hier nach und lässt
 * für solche Funktionen nie einen Ersatz-Anbieter einspringen.
 */
final class KiZustimmung {

    private final List<KiAnbieter> anbieterListe;
    private final KiEinstellungen einstellungen;

    KiZustimmung(List<KiAnbieter> anbieterListe, KiEinstellungen einstellungen) {
        this.anbieterListe = anbieterListe;
        this.einstellungen = einstellungen;
    }

    /**
     * @param gewaehlt    der Anbieter, der jetzt für die Funktion gilt
     * @param zugestimmt  der Anbieter, dem zugestimmt wurde; leer = keine Zustimmung
     * @return der Grund, warum die Funktion aus ist; leer, wenn dem gewählten Anbieter zugestimmt ist
     */
    Optional<String> ohneZustimmung(KiFunktion funktion, KiAnbieter gewaehlt, Optional<KiAnbieterTyp> zugestimmt) {
        if (zugestimmt.isEmpty()) {
            return Optional.of(funktion.ohneZustimmungHinweis());
        }
        if (zugestimmt.get() != gewaehlt.typ()) {
            return Optional.of("Eingeschaltet war die Funktion für " + anbieterName(zugestimmt.get())
                    + ", jetzt ist " + gewaehlt.name() + " gewählt. Bitte für " + gewaehlt.name()
                    + " neu einschalten, sonst bleibt sie aus.");
        }
        return Optional.empty();
    }

    /** Gilt die gespeicherte Zustimmung dem Anbieter, der jetzt für die Funktion gewählt ist? */
    boolean giltFuer(KiFunktion funktion, KiAnbieter gewaehlt, Optional<KiAnbieterTyp> zugestimmt) {
        return ohneZustimmung(funktion, gewaehlt, zugestimmt).isEmpty();
    }

    /**
     * Schaltet eine zustimmungspflichtige Funktion ein oder aus. Die Zustimmung gilt dem Anbieter, der
     * jetzt für die Funktion gewählt ist (eigene Wahl, sonst der Standard-Anbieter).
     *
     * @throws IllegalArgumentException wenn die Funktion keine Zustimmung braucht
     */
    void stimmeZu(KiFunktion funktion, boolean zugestimmt) {
        KiAnbieterTyp anbieter = einstellungen.funktionsWahl(funktion)
                .map(KiFunktionsWahl::anbieter)
                .orElseGet(einstellungen::gewaehlterAnbieter);
        einstellungen.speichereZustimmung(funktion, zugestimmt ? anbieter : null);
    }

    private String anbieterName(KiAnbieterTyp typ) {
        return anbieterListe.stream().filter(a -> a.typ() == typ).findFirst()
                .map(KiAnbieter::name).orElse(typ.name());
    }
}
