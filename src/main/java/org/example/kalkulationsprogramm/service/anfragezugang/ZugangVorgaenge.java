package org.example.kalkulationsprogramm.service.anfragezugang;

import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageZugangDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Freigeben, Entziehen und der Versand wartender Mails laufen je Adresse nie gleichzeitig. Schlüssel ist
 * {@link ZugangStand#schluessel}.
 */
@Component
class ZugangVorgaenge extends LaufendeVorgaenge<AnfrageZugangDto> {

    private static final String LAEUFT_SCHON =
            "Für diese Adresse läuft gerade schon eine Änderung. Bitte gleich noch einmal versuchen.";

    ZugangVorgaenge() {
        super(() -> new ResponseStatusException(HttpStatus.CONFLICT, LAEUFT_SCHON));
    }
}
