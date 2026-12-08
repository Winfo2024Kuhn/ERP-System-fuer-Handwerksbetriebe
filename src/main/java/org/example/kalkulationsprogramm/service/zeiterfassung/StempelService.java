package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Stempeln am Handy: Anstechen ({@code /start}), Feierabend ({@code /stop}) und Pause ({@code /pause}).
 *
 * <p>Jede Aktion läuft in einer Transaktion und hat dieselbe Reihenfolge:
 * <ol>
 * <li>Idempotenz-Schlüssel ohne Sperre prüfen – schickt die App eine Aktion erneut (Antwort verpasst, Offline-
 * Warteschlange), kommt die bestehende Buchung zurück.</li>
 * <li>Den Mitarbeiter sperren ({@link AnmeldeCodes#findeAktivenZumSperren}, {@code SELECT … FOR UPDATE}). Das
 * serialisiert alle Stempel-Aktionen eines Mitarbeiters; zwei gleichzeitige Starts sehen nie beide „keine
 * laufende Buchung“.</li>
 * <li>Den Schlüssel unter der Sperre erneut prüfen – ein anderer Aufruf mit demselben Schlüssel kann inzwischen
 * gespeichert haben.</li>
 * <li>Die eigentliche Arbeit: {@link HandyAnstechen} bzw. {@link HandyFeierabend}.</li>
 * </ol>
 * Eine fremde Buchung mit demselben Schlüssel ergibt 409, ein unbekannter Code 401.
 */
@Service
@RequiredArgsConstructor
public class StempelService {

    private final AnmeldeCodes anmeldeCodes;
    private final ZeitbuchungRepository zeitbuchungRepository;
    private final ZeitkontoService zeitkontoService;
    private final HandyAnstechen anstechen;
    private final HandyFeierabend feierabend;

    /**
     * Startet eine Arbeitsbuchung.
     *
     * @param originalStartZeit gestempelte Zeit vom Handy (ohne Netz gepuffert) oder {@code null} = jetzt
     * @param idempotencyKey    optionaler Schlüssel (UUID der App) gegen doppelte Buchungen
     */
    @Transactional
    public Map<String, Object> startZeiterfassung(String token, Long projektId, Long arbeitsgangId,
            Long produktkategorieId, LocalDateTime originalStartZeit, String idempotencyKey) {
        Function<Zeitbuchung, Map<String, Object>> wiederholt = b -> StempelAntworten.startWiederholt(b, produktkategorieId);
        Optional<Map<String, Object>> schonDa = schonGebucht(token, idempotencyKey,
                zeitbuchungRepository::findByIdempotencyKey, wiederholt);
        if (schonDa.isPresent()) {
            return schonDa.get();
        }
        Mitarbeiter mitarbeiter = sperre(token);
        schonDa = schonGebucht(token, idempotencyKey, zeitbuchungRepository::findByIdempotencyKey, wiederholt);
        if (schonDa.isPresent()) {
            return schonDa.get();
        }

        LocalDateTime startZeit = originalStartZeit != null ? originalStartZeit : LocalDateTime.now();
        pruefeNeuenStart(mitarbeiter, startZeit.toLocalDate());
        return anstechen.arbeit(mitarbeiter, projektId, arbeitsgangId, produktkategorieId, startZeit, idempotencyKey);
    }

    /**
     * Beendet die laufende Buchung oder trägt einen verspäteten Feierabend nach ({@link HandyFeierabend}).
     *
     * @param originalEndeZeit gestempelte Zeit vom Handy oder {@code null} = jetzt
     */
    @Transactional
    public Map<String, Object> stopZeiterfassung(String token, LocalDateTime originalEndeZeit, String idempotencyKey) {
        Optional<Map<String, Object>> schonDa = schonGebucht(token, idempotencyKey,
                zeitbuchungRepository::findByStopIdempotencyKey, StempelAntworten::stopWiederholt);
        if (schonDa.isPresent()) {
            return schonDa.get();
        }
        // Sperre: Zwischen Lesen der laufenden Buchung und Beenden darf kein anderer Aufruf eine neue Buchung
        // anlegen oder dieselbe beenden.
        Mitarbeiter mitarbeiter = sperre(token);
        schonDa = schonGebucht(token, idempotencyKey,
                zeitbuchungRepository::findByStopIdempotencyKey, StempelAntworten::stopWiederholt);
        if (schonDa.isPresent()) {
            return schonDa.get();
        }
        return feierabend.stempeln(mitarbeiter, originalEndeZeit, idempotencyKey);
    }

    /**
     * Beendet die laufende Buchung und legt eine Pausenbuchung ohne Projekt an.
     *
     * @param originalZeit gestempelte Zeit vom Handy oder {@code null} = jetzt
     */
    @Transactional
    public Map<String, Object> startPause(String token, LocalDateTime originalZeit, String idempotencyKey) {
        Optional<Map<String, Object>> schonDa = schonGebucht(token, idempotencyKey,
                zeitbuchungRepository::findByIdempotencyKey, StempelAntworten::pauseWiederholt);
        if (schonDa.isPresent()) {
            return schonDa.get();
        }
        Mitarbeiter mitarbeiter = sperre(token);
        schonDa = schonGebucht(token, idempotencyKey,
                zeitbuchungRepository::findByIdempotencyKey, StempelAntworten::pauseWiederholt);
        if (schonDa.isPresent()) {
            return schonDa.get();
        }

        LocalDateTime pauseStartZeit = originalZeit != null ? originalZeit : LocalDateTime.now();
        pruefeNeuenStart(mitarbeiter, pauseStartZeit.toLocalDate());
        return anstechen.pause(mitarbeiter, pauseStartZeit, idempotencyKey);
    }

    /** Antwort für einen schon verarbeiteten Schlüssel, nachdem geprüft ist, dass die Buchung dem Aufrufer gehört. */
    private Optional<Map<String, Object>> schonGebucht(String token, String idempotencyKey,
            Function<String, Optional<Zeitbuchung>> suche, Function<Zeitbuchung, Map<String, Object>> antwort) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }
        Optional<Zeitbuchung> existing = suche.apply(idempotencyKey);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        pruefeBuchungsEigentuemer(token, existing.get());
        return Optional.of(antwort.apply(existing.get()));
    }

    /** Sperrt die Zeile des Mitarbeiters bis zum Ende der Transaktion. */
    private Mitarbeiter sperre(String token) {
        return anmeldeCodes.findeAktivenZumSperren(token)
                .orElseThrow(() -> new RuntimeException("Mitarbeiter nicht gefunden"));
    }

    private void pruefeBuchungsEigentuemer(String token, Zeitbuchung buchung) {
        Mitarbeiter mitarbeiter = anmeldeCodes.findeAktiven(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Mitarbeiter nicht gefunden"));
        if (buchung.getMitarbeiter() == null || !Objects.equals(mitarbeiter.getId(), buchung.getMitarbeiter().getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Diese Buchung gehört nicht zu Ihrem Zugang.");
        }
    }

    /**
     * Neue Buchungen nur mit eingeschalteter Zeiterfassung und hinterlegter Arbeitszeit für heute und den
     * Buchungstag (409). Die Geschäftsführung bucht ohne Arbeitszeitkonto.
     */
    private void pruefeNeuenStart(Mitarbeiter mitarbeiter, LocalDate buchungstag) {
        if (!Boolean.TRUE.equals(mitarbeiter.getFuehrtZeitkonto())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Die Zeiterfassung ist für Sie ausgeschaltet.");
        }
        if (Boolean.TRUE.equals(mitarbeiter.getIstGeschaeftsfuehrer())) {
            return;
        }
        LocalDate heute = LocalDate.now();
        if (zeitkontoService.versionAm(mitarbeiter.getId(), heute).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Für heute ist noch keine Arbeitszeit hinterlegt.");
        }
        if (!buchungstag.equals(heute) && zeitkontoService.versionAm(mitarbeiter.getId(), buchungstag).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Für den Buchungstag ist keine Arbeitszeit hinterlegt.");
        }
    }
}
