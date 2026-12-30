package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.example.kalkulationsprogramm.service.organigramm.OrganigrammVeraltetException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Fehler bei Organigramm und Positionen, für die der allgemeine {@code RestExceptionHandler} keinen Satz hat. */
@RestControllerAdvice(assignableTypes = { OrganigrammController.class, OrganigrammStandController.class,
        PositionController.class })
@Order(Ordered.HIGHEST_PRECEDENCE)
class OrganigrammFehlerAntworten {

    @ExceptionHandler({ MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class })
    ResponseEntity<Map<String, String>> unlesbar(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("message", "Die Angaben sind ungültig. Bitte lade die Seite neu."));
    }

    @ExceptionHandler(OrganigrammVeraltetException.class)
    ResponseEntity<Map<String, String>> veraltet(OrganigrammVeraltetException e) {
        return konflikt("VERALTET", e.getReason());
    }

    /** Zeile gesperrt oder gleichzeitig geändert, ein zweiter Versuch reicht. */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<Map<String, String>> belegt(ConcurrencyFailureException e) {
        return konflikt("BELEGT", "Hier wird gerade an anderer Stelle gespeichert. Bitte versuche es gleich noch einmal.");
    }

    private static ResponseEntity<Map<String, String>> konflikt(String code, String meldung) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", meldung, "code", code));
    }
}
