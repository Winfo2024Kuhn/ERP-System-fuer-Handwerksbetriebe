package org.example.kalkulationsprogramm.service.zeitbuchung;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.Zeitbuchung;

/**
 * Schließt Überlappungen unter einer Minute beim Speichern am PC. Das Handy stempelt mit Sekunden (Ende 16:43:55),
 * die Tageserfassung kennt nur HH:mm (Beginn 16:43): Ohne Anschluss läge die Buchung 55 Sekunden in ihrem Vorgänger.
 *
 * <p>Rein, ohne Spring und Datenbank. {@code nachbarn} sind andere Buchungen desselben Mitarbeiters, nie die
 * gespeicherte Buchung selbst; sie werden nicht verändert. Passt der Anschluss nicht, bleibt der eingegebene Wert.
 * Überlappungen ab einer Minute bleiben stehen, dazu fragt das Frontend nach.</p>
 */
final class ZeitenAnschluss {

    /** Ab dieser Dauer ist eine Überlappung echt und wird nicht mehr geschlossen. */
    static final Duration GRENZE = Duration.ofMinutes(1);

    private ZeitenAnschluss() {
    }

    /**
     * Beginn direkt am Ende der Buchung, die vorher angefangen hat und weniger als eine Minute hineinragt (bei
     * mehreren das späteste Ende). Unverändert, wenn das eigene Ende dann nicht mehr danach läge.
     *
     * <p>Beginnt dort schon eine andere Buchung, gilt der Anschluss trotzdem: Der Beginn ist je Mitarbeiter eindeutig,
     * die Datenbank lehnt dann ab. So wird eine zweimal gesendete Buchung nicht doppelt gespeichert.</p>
     *
     * @param ende eigenes Ende, {@code null} bei einer laufenden Buchung
     */
    static LocalDateTime beginn(LocalDateTime beginn, LocalDateTime ende, List<Zeitbuchung> nachbarn) {
        return nachbarn.stream()
                .filter(n -> n.getStartZeit().isBefore(beginn))
                .map(Zeitbuchung::getEndeZeit)
                .filter(Objects::nonNull)
                .filter(nachbarEnde -> nachbarEnde.isAfter(beginn) && nachbarEnde.isBefore(beginn.plus(GRENZE)))
                .max(Comparator.naturalOrder())
                .filter(neu -> ende == null || ende.isAfter(neu))
                .orElse(beginn);
    }

    /**
     * Ende direkt am Beginn der Buchung, die weniger als eine Minute vorher anfängt, auch wenn sie noch läuft (bei
     * mehreren der früheste Beginn). Nachbarn, die nicht nach dem eigenen Beginn anfangen, zählen nicht.
     */
    static LocalDateTime ende(LocalDateTime beginn, LocalDateTime ende, List<Zeitbuchung> nachbarn) {
        return nachbarn.stream()
                .map(Zeitbuchung::getStartZeit)
                .filter(start -> start.isAfter(beginn) && start.isBefore(ende) && start.isAfter(ende.minus(GRENZE)))
                .min(Comparator.naturalOrder())
                .orElse(ende);
    }
}
