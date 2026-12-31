package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import jakarta.validation.ConstraintViolationException;

/**
 * Fehler unter {@code /api/werkstoffzeugnisse}, für die der allgemeine {@code RestExceptionHandler} keinen Satz für den
 * Nutzer hat. Immer mit {@code message}; 401 bis 422 aus den Diensten laufen über ihn.
 */
@RestControllerAdvice(assignableTypes = { WerkstoffzeugnisController.class, ProjektWerkstoffzeugnisController.class })
@Order(Ordered.HIGHEST_PRECEDENCE)
class ZeugnisFehlerAntworten {

    private static final String UNGUELTIG = "Die Angaben sind ungültig. Bitte lade die Seite neu.";

    @ExceptionHandler({ MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class,
            ConstraintViolationException.class, MissingServletRequestParameterException.class })
    ResponseEntity<Map<String, String>> unlesbar(Exception e) {
        return antwort(HttpStatus.BAD_REQUEST, UNGUELTIG);
    }

    /** Eigene Sätze stehen an den Größengrenzen; die übrigen Verstöße kann die Oberfläche nicht auslösen. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> ungueltig(MethodArgumentNotValidException e) {
        return antwort(HttpStatus.BAD_REQUEST, e.getBindingResult().getFieldErrors().stream()
                .filter(f -> "Size".equals(f.getCode())).map(FieldError::getDefaultMessage).findFirst()
                .orElse(UNGUELTIG));
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<Map<String, String>> belegt(PessimisticLockingFailureException e) {
        return antwort(HttpStatus.CONFLICT,
                "Das Zeugnis wird gerade bearbeitet. Bitte versuche es gleich noch einmal.");
    }

    private static ResponseEntity<Map<String, String>> antwort(HttpStatus status, String meldung) {
        return ResponseEntity.status(status).body(Map.of("message", meldung));
    }
}
