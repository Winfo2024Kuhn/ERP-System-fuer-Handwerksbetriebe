package org.example.kalkulationsprogramm.controller;

import java.util.NoSuchElementException;
import java.util.function.Supplier;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.RechnungVorgabeDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.ImportRequest;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.BestellRechnungUpload;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * „Rechnung hochladen“ an einer Bestellung: Vorgaben fürs Fenster und das Speichern der geprüften Angaben
 * ({@link BestellRechnungUpload}). Nur am PC, das Handy scannt über {@link ScanController}.
 */
@RestController
@RequestMapping("/api/bestellungen-uebersicht")
@RequiredArgsConstructor
public class BestellRechnungController {

    private final BestellRechnungUpload upload;
    private final LieferantDokumentZugriffService zugriffService;

    /** Lieferant und Nummern der Bestellung, damit der Nutzer sie nicht abtippen muss. */
    @GetMapping("/rechnung-vorgabe")
    public RechnungVorgabeDto vorgabe(
            @RequestParam(value = "bestellDokumentId", required = false) Long bestellDokumentId, Authentication auth) {
        pruefeZugriff(bestellDokumentId, auth);
        return sonst404(() -> upload.vorgabe(bestellDokumentId));
    }

    /** Legt die Rechnung mit genau den geprüften Angaben an und hängt sie an die Bestellung. */
    @PostMapping(value = "/rechnung-hochladen", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DokumentRef hochladen(
            @RequestPart(value = "datei", required = false) MultipartFile datei,
            @RequestParam(value = "bestellDokumentId", required = false) Long bestellDokumentId,
            @RequestPart(value = "metadata", required = false) ImportRequest angaben,
            Authentication auth) {
        pruefeZugriff(bestellDokumentId, auth);
        if (angaben == null) {
            throw new UngueltigeEingabeException("Die Angaben zur Rechnung fehlen.");
        }
        return sonst404(() -> upload.speichere(bestellDokumentId, datei, angaben, BestellungsZugriff.benutzerId(auth)));
    }

    /** 400 ohne gültige ID, 401 ohne Anmeldung, 404 bei nicht sichtbarer Bestellung, 403 ohne Recht auf Rechnungen. */
    private void pruefeZugriff(Long bestellDokumentId, Authentication auth) {
        if (bestellDokumentId == null || bestellDokumentId <= 0) {
            throw new UngueltigeEingabeException("Die Bestellung fehlt.");
        }
        var sichtbareTypen = BestellungsZugriff.pruefe(zugriffService, auth, bestellDokumentId);
        // Angelegt wird eine Rechnung, die darf nur, wer Rechnungen auch sehen darf.
        if (!sichtbareTypen.contains(LieferantDokumentTyp.RECHNUNG)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Dir fehlt das Recht, Rechnungen zu sehen.");
        }
    }

    /** Bestelldokument zwischen Prüfung und Aufruf gelöscht. */
    private static <T> T sonst404(Supplier<T> aufruf) {
        try {
            return aufruf.get();
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Die Bestellung gibt es nicht mehr.");
        }
    }
}
