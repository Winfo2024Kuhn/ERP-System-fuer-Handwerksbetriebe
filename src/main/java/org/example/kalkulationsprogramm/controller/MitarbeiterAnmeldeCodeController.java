package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.AnmeldeCodeDto;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeQrCode;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeZugriff;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Anmelde-Code der Handy-App im Büro: anzeigen, neu erzeugen („Handy verloren“), als QR-Code.
 * Nur Admins und der Mitarbeiter selbst ({@link AnmeldeCodeZugriff}); Antworten nie zwischenspeichern.
 */
@RestController
@RequestMapping("/api/mitarbeiter/{id}")
@RequiredArgsConstructor
public class MitarbeiterAnmeldeCodeController {

    static final String KEIN_RECHT = "Den Anmelde-Code sehen nur Admins und der Mitarbeiter selbst.";

    private final AnmeldeCodes codes;
    private final AnmeldeCodeQrCode qrCode;
    private final AnmeldeCodeZugriff zugriff;

    @GetMapping("/anmelde-code")
    public ResponseEntity<AnmeldeCodeDto> zeige(@PathVariable Long id, Authentication anmeldung) {
        pruefeRecht(anmeldung, id);
        return ohneZwischenspeicher(codes.zeige(id));
    }

    /** Neuer Code: Der alte meldet ab sofort niemanden mehr an. */
    @PostMapping("/anmelde-code")
    public ResponseEntity<AnmeldeCodeDto> erneuere(@PathVariable Long id, Authentication anmeldung) {
        pruefeRecht(anmeldung, id);
        return ohneZwischenspeicher(codes.erneuere(id, FrontendUserPrincipal.idAus(anmeldung)));
    }

    /** PNG zum Scannen; 404 ohne anzeigbaren Code. Bewusst ohne JSON-Fehlertext (Bild-Endpunkt). */
    @GetMapping(value = "/qr-code", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrCode(@PathVariable Long id,
            @RequestParam(defaultValue = "300") int width,
            @RequestParam(defaultValue = "300") int height,
            Authentication anmeldung) {
        if (!zugriff.darfSehen(anmeldung, id)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return qrCode.png(id, width, height)
                .map(png -> ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .contentType(MediaType.IMAGE_PNG)
                        .body(png))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private void pruefeRecht(Authentication anmeldung, Long id) {
        if (!zugriff.darfSehen(anmeldung, id)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_RECHT);
        }
    }

    private static ResponseEntity<AnmeldeCodeDto> ohneZwischenspeicher(AnmeldeCodeDto antwort) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(antwort);
    }
}
