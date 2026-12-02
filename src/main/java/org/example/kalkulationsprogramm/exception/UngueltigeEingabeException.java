package org.example.kalkulationsprogramm.exception;

/**
 * Eine Eingabe aus der Oberfläche ist ungültig (z. B. kein Datum, zu langer
 * Text). Die Meldung ist ein verständlicher deutscher Satz für Anwender und
 * enthält die Eingabe selbst nicht. {@code RestExceptionHandler} macht daraus
 * HTTP 400 mit {@code {message}}.
 */
public class UngueltigeEingabeException extends RuntimeException {

    public UngueltigeEingabeException(String meldung) {
        super(meldung);
    }
}
