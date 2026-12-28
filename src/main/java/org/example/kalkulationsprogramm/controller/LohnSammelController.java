package org.example.kalkulationsprogramm.controller;

import java.util.List;

import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.LohnSammelVorschlagDto;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.service.lohn.LohnSammelAblage;
import org.example.kalkulationsprogramm.service.lohn.LohnSammelVorschlag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;

/**
 * „Sammel-PDF zuordnen“: alle Lohnabrechnungen einer Sammel-PDF vom Steuerberater auf einmal ablegen.
 * Nur für Admins ({@link NurAdminAmPc}), auch Endpunkte, die später dazukommen.
 */
@NurAdminAmPc(LohnabrechnungController.NUR_ADMINS)
@RestController
@RequestMapping("/api/lohnabrechnungen/sammel")
@RequiredArgsConstructor
public class LohnSammelController {

    private final LohnSammelVorschlag lohnSammelVorschlag;
    private final LohnSammelAblage lohnSammelAblage;

    /**
     * KI-Vorschlag: alle Abrechnungen der PDF mit Mitarbeiter, Seiten und Bruttolohn. Speichert nichts.
     * 200 auch ohne KI oder bei KI-Fehlern (dann mit {@code hinweis}); 400 mit {@code message}.
     */
    @PostMapping(value = "/vorschlag", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LohnSammelVorschlagDto vorschlag(
            @RequestPart(name = "datei", required = false) MultipartFile datei,
            @RequestParam(required = false) Integer jahr,
            @RequestParam(required = false) Integer monat) {
        return lohnSammelVorschlag.vorschlag(datei, jahr, monat);
    }

    /**
     * Ablegen: jede Zuordnung ({@code zuordnungen} als JSON-Text) bekommt ihre eigene zugeschnittene PDF,
     * alles in einer Transaktion. 201 mit den Abrechnungen; 400/404/409 mit {@code message}.
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<LohnabrechnungDto>> ablegen(
            @RequestPart(name = "datei", required = false) MultipartFile datei,
            @RequestParam(required = false) Integer jahr,
            @RequestParam(required = false) Integer monat,
            @RequestParam(required = false) String zuordnungen) {
        List<LohnabrechnungDto> abgelegt = lohnSammelAblage.ablegen(datei, jahr, monat, zuordnungen);
        return ResponseEntity.status(HttpStatus.CREATED).body(abgelegt);
    }
}
