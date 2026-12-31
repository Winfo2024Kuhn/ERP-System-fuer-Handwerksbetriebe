package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.service.beleg.BelegAnhaenge;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Dateien, die später zu einem Beleg dazukommen (unterschriebene Quittung). Anhängen darf, wer Belege erfassen darf,
 * ansehen, wer sie sehen darf ({@link BelegZugriff}, sonst 403). Fehler wie bei den Belegen
 * ({@link BelegFehlerAntworten}).
 */
@Slf4j
@RestController
@RequestMapping("/api/buchhaltung/belege/{id}/anhaenge")
@RequiredArgsConstructor
public class BelegAnhangController {

    private final BelegZugriff zugriff;
    private final BelegAnhaenge anhaenge;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BelegDto.Anhang> haengeAn(
            @PathVariable Long id,
            @RequestPart("datei") MultipartFile datei,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter wer = zugriff.mitSchreibrecht(token, auth);
        try {
            return ResponseEntity.of(anhaenge.haengeAn(id, datei, wer));
        } catch (IllegalArgumentException e) {
            throw BelegFehlerAntworten.ungueltig(e.getMessage()); // 400 mit der Meldung zur Datei
        } catch (IOException e) {
            log.error("Anhang konnte nicht gespeichert werden", e);
            throw new BelegFehlerAntworten.Fehler(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Die Datei konnte nicht gespeichert werden. Versuch es noch einmal.");
        }
    }

    @GetMapping("/{anhangId}")
    public ResponseEntity<Resource> datei(
            @PathVariable Long id,
            @PathVariable Long anhangId,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        zugriff.mitLeserecht(token, auth);
        return anhaenge.datei(id, anhangId)
                .map(d -> BelegDateiAntwort.von(d.pfad(), d.mimeType(), d.name()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
