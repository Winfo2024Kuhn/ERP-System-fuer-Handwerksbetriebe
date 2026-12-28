package org.example.kalkulationsprogramm.service.anfragezugang;

/**
 * Der Freigabe-Dienst ist nicht erreichbar, lehnt ab oder antwortet unbrauchbar. Die Meldung ist nur fürs Log
 * und enthält weder Schlüssel noch E-Mail-Adressen.
 */
class ZugangDienstException extends RuntimeException {

    ZugangDienstException(String meldung) {
        super(meldung);
    }
}
