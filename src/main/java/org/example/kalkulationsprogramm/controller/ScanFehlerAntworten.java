package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.vorschau.UmrechnungAusgelastetException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Fehler von {@link ScanController}, für die der allgemeine {@code RestExceptionHandler} keinen Satz für den Nutzer hat.
 * Immer mit {@code message}; 403, 404 und 409 aus den Diensten laufen über ihn.
 */
@Slf4j
@RestControllerAdvice(assignableTypes = ScanController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class ScanFehlerAntworten {

    static final String UPLOAD_FEHLER = "Der Scan konnte nicht gespeichert werden. Bitte versuche es noch einmal.";

    /** Datei zu groß, falscher Typ, unbekannter Lieferant: Die Dienste liefern den fertigen Satz. */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> ungueltig(IllegalArgumentException e) {
        return antwort(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** „abc“ statt einer Zahl oder unlesbares JSON; die Meldung von Spring hilft niemandem. */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    ResponseEntity<Map<String, String>> unlesbar(Exception e) {
        return antwort(HttpStatus.BAD_REQUEST, "Die Angaben sind ungültig. Bitte lade die Seite neu.");
    }

    @ExceptionHandler(KassenbuchGesperrtException.class)
    ResponseEntity<Map<String, String>> gesperrt(KassenbuchGesperrtException e) {
        return antwort(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<Map<String, String>> belegt(PessimisticLockingFailureException e) {
        return antwort(HttpStatus.CONFLICT, "Der Scan wird gerade gespeichert. Bitte versuche es gleich noch einmal.");
    }

    @ExceptionHandler(IOException.class)
    ResponseEntity<Map<String, String>> speicherfehler(IOException e) {
        log.error("Scan nicht gespeichert: {}", e.getClass().getSimpleName());
        return antwort(HttpStatus.INTERNAL_SERVER_ERROR, UPLOAD_FEHLER);
    }

    @ExceptionHandler(UmrechnungAusgelastetException.class)
    ResponseEntity<Void> ausgelastet() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.RETRY_AFTER, "5").build();
    }

    private static ResponseEntity<Map<String, String>> antwort(HttpStatus status, String meldung) {
        return ResponseEntity.status(status).body(Map.of("message", String.valueOf(meldung)));
    }
}
