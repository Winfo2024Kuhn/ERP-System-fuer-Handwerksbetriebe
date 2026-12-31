package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.KasseUnterdeckungException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Fehlerantworten der Beleg-Endpunkte ({@link BelegController}, {@link BelegBuchhaltungController},
 * {@link BelegAnhangController}) – dieselben Bodys wie früher die try/catch-Blöcke in den Endpunkten:
 * <ul>
 * <li>ungültige Eingabe → 400 {@code {message}}: nur über {@link #ungueltig} bzw. {@link #alsEingabefehler}, also
 * nur an den Endpunkten, die das schon vor #483 so beantwortet haben (Hochladen, Positionsauswahl, MwSt-Rechner,
 * Umbuchung, Ändern, Verwerfen, Datumsprüfung im Steuerberater-Export). Bewusst kein Handler für
 * {@code IllegalArgumentException}: Der würde auch Spring-Fehler (z. B. „abc“ als ID) und lesende Endpunkte
 * erfassen, die vorher anders geantwortet haben.</li>
 * <li>Kassenbuch gesperrt → 409 {@code {message, hinweis}} (Hinweis nur, wenn vorhanden)</li>
 * <li>Kasse unter Mindestbestand → 409 {@code {message, projizierterSaldo, mindestbestand}}</li>
 * <li>{@link Fehler} (nicht angemeldet, unerwarteter Fehler beim Hochladen/Anlegen) → Status mit {@code {message}}</li>
 * </ul>
 * 403 und 404 laufen als {@code ResponseStatusException} über den allgemeinen {@code RestExceptionHandler}.
 * Läuft vor ihm, damit diese Bodys gelten.
 */
@RestControllerAdvice(assignableTypes = {BelegController.class, BelegBuchhaltungController.class,
        BelegAnhangController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
class BelegFehlerAntworten {

    /** Fehler mit festem Status und einer Meldung für den Nutzer (Body {@code {message}}). */
    static final class Fehler extends RuntimeException {
        private final HttpStatus status;

        Fehler(HttpStatus status, String meldung) {
            super(meldung);
            this.status = status;
        }
    }

    /** Ungültige Eingabe mit Meldung für den Nutzer → 400 {@code {message}}. */
    static Fehler ungueltig(String meldung) {
        return new Fehler(HttpStatus.BAD_REQUEST, meldung);
    }

    /**
     * Führt den Aufruf aus und macht aus einer {@code IllegalArgumentException} des Dienstes (fachlich ungültige
     * Eingabe) 400 {@code {message}} – wie früher der Catch im Endpunkt. Andere Ausnahmen laufen unverändert weiter.
     */
    static <T> T alsEingabefehler(Supplier<T> aufruf) {
        try {
            return aufruf.get();
        } catch (IllegalArgumentException e) {
            throw ungueltig(e.getMessage());
        }
    }

    @ExceptionHandler(Fehler.class)
    ResponseEntity<Map<String, String>> fehler(Fehler e) {
        return ResponseEntity.status(e.status).body(Map.of("message", e.getMessage()));
    }

    /** Was nicht geht und was der Nutzer stattdessen tun kann; der Hinweis steht im Frontend unter der Meldung. */
    @ExceptionHandler(KassenbuchGesperrtException.class)
    ResponseEntity<Map<String, String>> gesperrt(KassenbuchGesperrtException e) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("message", e.getMessage() != null ? e.getMessage() : "Vorgang gesperrt");
        if (e.getLoesungshinweis() != null) {
            body.put("hinweis", e.getLoesungshinweis());
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(KasseUnterdeckungException.class)
    ResponseEntity<Map<String, Object>> unterdeckung(KasseUnterdeckungException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "message", e.getMessage(),
                "projizierterSaldo", e.getProjizierterSaldo(),
                "mindestbestand", e.getMindestbestand()));
    }
}
