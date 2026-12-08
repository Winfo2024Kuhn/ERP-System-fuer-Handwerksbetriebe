package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.domain.ZeitbuchungUeberschneidung;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.ZeitbuchungUeberschneidungService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Schafft Platz für eine neue Handy-Buchung (Anstechen, Pause) – „Handy gewinnt“: Was noch läuft, endet jetzt,
 * statt den Start abzulehnen. Sonst kämen ohne Netz gestempelte Wechsel nie an. Läuft in der Transaktion von
 * {@link StempelService} unter der Sperre des Mitarbeiters, also atomar zum Speichern der neuen Buchung.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class PlatzFuerHandyBuchung {

    /** Datum in Meldungen an den Mitarbeiter: "18.11.2026". */
    private static final DateTimeFormatter TAG_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final HandyBuchungBeenden beenden;
    private final ZeitbuchungUeberschneidungService ueberschneidungService;

    /**
     * <ol>
     * <li>Eigene noch laufende Handy-Buchungen enden zu dieser Zeit – wie ein Feierabend, inklusive
     * Überschneidungs-Prüfung ihres Zeitraums. Chronologisch, damit das Protokoll die Reihenfolge zeigt (mehrere
     * offene gibt es nur bei Altdaten).</li>
     * <li>Büro-Einträge, die jetzt laufen oder genau jetzt beginnen, weichen
     * ({@link ZeitbuchungUeberschneidungService#vorNeuerHandyBuchung}).</li>
     * </ol>
     * Die Reihenfolge zählt: Ein in Schritt 1 abgeteilter Büro-Rest beginnt genau bei {@code zeit} und muss in
     * Schritt 2 weichen, bevor die neue Buchung (gleiche Startzeit, eine offene Buchung je Mitarbeiter) gespeichert
     * wird.
     *
     * @return die Meldungen aus Schritt 2 – die neue Buchung wird danach dort eingetragen
     * @throws ResponseStatusException 409, wenn die neue Buchung vor der laufenden liegt oder ein Büro-Eintrag nicht
     *                                 weichen kann
     */
    List<ZeitbuchungUeberschneidung> machePlatz(Mitarbeiter mitarbeiter, LocalDateTime zeit, String grund) {
        List<Zeitbuchung> eigeneLaufende = zeitbuchungRepository
                .findByMitarbeiterIdAndEndeZeitIsNull(mitarbeiter.getId())
                .stream()
                .filter(z -> !ZeitbuchungUeberschneidungService.istBueroEintrag(z))
                .sorted(Comparator.comparing(Zeitbuchung::getStartZeit))
                .collect(Collectors.toList());

        for (Zeitbuchung buchung : eigeneLaufende) {
            // Liegt die neue Buchung deutlich VOR dem Start der laufenden, kam sie in falscher Reihenfolge an
            // (z. B. zweites Gerät). Kürzen würde beide Zeiten still verfälschen – wie beim verspäteten Feierabend
            // ablehnen; das Handy legt sie in die Reparatur-Liste.
            if (zeit.isBefore(buchung.getStartZeit().minus(HandyFeierabend.UHR_ABWEICHUNG_TOLERANZ))) {
                log.warn("Neue Buchung ({}) liegt {} Min. vor Start der laufenden Buchung {} - abgelehnt",
                        zeit, Duration.between(zeit, buchung.getStartZeit()).toMinutes(), buchung.getId());
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Diese Buchung liegt vor der laufenden "
                        + "Buchung und wurde nicht übernommen. Die laufende Buchung bleibt bestehen. "
                        + "Bitte im Büro nachtragen lassen.");
            }
            // saveAndFlush: Das Ende muss die Datenbank erreichen, BEVOR die neue Buchung eingefügt wird – sonst
            // sähe sie kurz zwei offene Buchungen (Index uk_zeitbuchung_aktiv_pro_mitarbeiter).
            beenden.beende(buchung, zeit, mitarbeiter, null, grund, true);
        }

        List<ZeitbuchungUeberschneidung> meldungen = ueberschneidungService.vorNeuerHandyBuchung(mitarbeiter, zeit);

        // Konnte ein Büro-Eintrag nicht weichen (Monat abgeschlossen, Zeit belegt), scheiterte das Speichern gleich
        // an den eindeutigen Indizes. Lieber eine klare Meldung als ein Datenbankfehler.
        List<Zeitbuchung> nochOffen = zeitbuchungRepository.findByMitarbeiterIdAndEndeZeitIsNull(mitarbeiter.getId());
        // Tageswechsel: Die Buchung vom Vortag kam erst heute an, im Büro läuft schon ein heute gestarteter Eintrag.
        // Der bleibt stehen (siehe vorNeuerHandyBuchung); das Handy legt die abgelehnte Buchung in seine Reparatur-Liste.
        if (nochOffen.stream().anyMatch(z -> ZeitbuchungUeberschneidungService.laeuftSeitSpaeteremTag(z, zeit))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Diese Buchung vom "
                    + zeit.format(TAG_FORMAT) + " kam verspätet an. Im Büro läuft "
                    + "gerade schon ein Eintrag. Bitte im Büro nachtragen lassen.");
        }
        if (zeitbuchungRepository.existsByMitarbeiterIdAndStartZeit(mitarbeiter.getId(), zeit)
                || nochOffen.stream().anyMatch(z -> z.getEndeZeit() == null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Zu dieser Zeit steht im Büro schon ein "
                    + "Eintrag, der nicht automatisch angepasst werden kann. Bitte im Büro klären.");
        }
        return meldungen;
    }
}
