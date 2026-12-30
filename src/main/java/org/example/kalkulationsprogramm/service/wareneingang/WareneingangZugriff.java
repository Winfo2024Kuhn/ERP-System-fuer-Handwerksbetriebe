package org.example.kalkulationsprogramm.service.wareneingang;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.scan.ScanZugriff;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangKonflikt.Code;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Wer darf angekommene Ware kontrollieren? Jeder, der Lieferscheine scannen darf. */
@Component
@RequiredArgsConstructor
public class WareneingangZugriff {

    static final String KEIN_RECHT = "Du darfst keine Lieferscheine scannen und deshalb auch keine Ware kontrollieren. "
            + "Wende dich an deinen Administrator.";
    static final String AUSGESCHALTET = "Die Wareneingangskontrolle ist ausgeschaltet.";

    private final ScanZugriff scanZugriff;
    private final WareneingangEinstellung einstellung;

    boolean darfKontrollieren(Long mitarbeiterId) {
        return scanZugriff.rechte(mitarbeiterId).darf(LieferantDokumentTyp.LIEFERSCHEIN);
    }

    /** @throws ResponseStatusException 403, auch wenn es die Lieferung gar nicht gibt */
    void pruefeRecht(Long mitarbeiterId) {
        if (!darfKontrollieren(mitarbeiterId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_RECHT);
        }
    }

    /** @throws ResponseStatusException 409, wenn der Betrieb die Kontrolle nicht nutzt */
    void pruefeEingeschaltet() {
        if (!einstellung.istErweitert()) {
            throw new WareneingangKonflikt(Code.AUSGESCHALTET, AUSGESCHALTET);
        }
    }

    static ResponseStatusException nichtGefunden() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Lieferung gibt es nicht mehr.");
    }

    static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
