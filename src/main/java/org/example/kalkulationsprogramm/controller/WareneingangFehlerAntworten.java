package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangKonflikt;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangKonflikt.Code;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Fehler des Wareneingangs, für die der allgemeine {@code RestExceptionHandler} keinen Satz für den Nutzer hat, und
 * jede 409 mit {@code code} (docs/WARENEINGANG.md). 400, 403 und 404 aus den Diensten laufen über ihn.
 */
@Slf4j
@RestControllerAdvice(assignableTypes = {WareneingangController.class, WareneingangEinstellungController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
class WareneingangFehlerAntworten {

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    ResponseEntity<Map<String, String>> unlesbar(Exception e) {
        return antwort(HttpStatus.BAD_REQUEST, "Die Angaben sind ungültig. Bitte lade die Seite neu.");
    }

    @ExceptionHandler(WareneingangKonflikt.class)
    ResponseEntity<Map<String, String>> konflikt(WareneingangKonflikt e) {
        return konflikt(e.code(), e.getReason());
    }

    /** Gesperrt oder gleichzeitig geändert. */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<Map<String, String>> belegt(ConcurrencyFailureException e) {
        return konflikt(Code.WIRD_GESPEICHERT,
                "Die Lieferung wird gerade gespeichert. Bitte versuche es gleich noch einmal.");
    }

    /** Kein 409: Für das Handy hieße das „jemand war schneller“, hier stimmt aber etwas mit den Daten nicht. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, String>> abgelehnt(DataIntegrityViolationException e) {
        log.error("Wareneingang von der Datenbank abgelehnt: {}", e.getMostSpecificCause().getClass().getSimpleName());
        return antwort(HttpStatus.INTERNAL_SERVER_ERROR,
                "Das konnte nicht gespeichert werden. Bitte versuche es noch einmal.");
    }

    @ExceptionHandler(IOException.class)
    ResponseEntity<Map<String, String>> speicherfehler(IOException e) {
        log.error("Foto zum Wareneingang nicht gespeichert: {}", e.getClass().getSimpleName());
        return antwort(HttpStatus.INTERNAL_SERVER_ERROR,
                "Das Foto konnte nicht gespeichert werden. Bitte versuche es noch einmal.");
    }

    private static ResponseEntity<Map<String, String>> konflikt(Code code, String meldung) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", meldung, "code", code.name()));
    }

    private static ResponseEntity<Map<String, String>> antwort(HttpStatus status, String meldung) {
        return ResponseEntity.status(status).body(Map.of("message", meldung));
    }
}
