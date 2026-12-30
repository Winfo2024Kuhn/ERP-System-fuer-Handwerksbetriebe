package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.HandyAnmeldung;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangDto;
import org.example.kalkulationsprogramm.service.wareneingang.KontrolleErfassung;
import org.example.kalkulationsprogramm.service.wareneingang.KontrolleFotos;
import org.example.kalkulationsprogramm.service.wareneingang.LieferungAbfrage;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * „Ware angekommen“ in der Handy-App (docs/WARENEINGANG.md). Der Mitarbeiter kommt aus der geprüften Anmeldung, eine
 * Sitzung vom PC bekommt 403. Fehler: {@link WareneingangFehlerAntworten}.
 */
@RestController
@RequestMapping("/api/wareneingang")
@RequiredArgsConstructor
public class WareneingangController {

    private final LieferungAbfrage abfrage;
    private final KontrolleErfassung erfassung;
    private final KontrolleFotos fotos;

    @GetMapping("/stand")
    public WareneingangDto.Stand stand() {
        return abfrage.stand(HandyAnmeldung.mitarbeiterId());
    }

    @GetMapping("/lieferungen")
    public Seite<WareneingangDto.Lieferung> liste(@RequestParam(required = false) String suche,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return abfrage.liste(HandyAnmeldung.mitarbeiterId(), suche, page, size);
    }

    @GetMapping("/lieferungen/{id}")
    public WareneingangDto.LieferungDetail lieferung(@PathVariable Long id) {
        return abfrage.detail(HandyAnmeldung.mitarbeiterId(), id);
    }

    /** Derselbe {@code vorgangId} noch einmal liefert dieselbe Antwort und legt nichts Zweites an. */
    @PostMapping("/lieferungen/{id}/kontrolle")
    @ResponseStatus(HttpStatus.CREATED)
    public WareneingangDto.KontrolleErgebnis kontrollieren(@PathVariable Long id,
            @RequestBody WareneingangDto.Eingabe eingabe) {
        return erfassung.speichere(HandyAnmeldung.mitarbeiterId(), id, eingabe);
    }

    /** Klärt eine verlorene Antwort, ohne etwas zu speichern. Nur eigene Kontrollen, sonst 404. */
    @GetMapping("/kontrollen/vorgang/{vorgangId}")
    public WareneingangDto.KontrolleErgebnis vorgang(@PathVariable UUID vorgangId) {
        return abfrage.vorgang(HandyAnmeldung.mitarbeiterId(), vorgangId);
    }

    @PostMapping(value = "/kontrollen/{id}/fotos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public WareneingangDto.Foto foto(@PathVariable Long id, @RequestParam(required = false) MultipartFile datei,
            @RequestParam(required = false) UUID fotoId, @RequestParam(required = false) Long positionId)
            throws IOException {
        return fotos.speichere(HandyAnmeldung.mitarbeiterId(), id, fotoId, positionId, datei);
    }
}
