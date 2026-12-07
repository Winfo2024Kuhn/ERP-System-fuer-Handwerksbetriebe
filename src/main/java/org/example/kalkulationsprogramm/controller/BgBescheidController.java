package org.example.kalkulationsprogramm.controller;

import java.util.Optional;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBeitragsJahrDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidFassungDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidVorschlagDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBeitraegeUebersicht;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBescheidAnzeige;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBescheidFassungen;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBescheidSpeichern;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBescheidVorschlag;
import org.example.kalkulationsprogramm.service.pdf.AbgelegtePdf;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;

/**
 * BG-Beitrag laut Bescheid je Jahr (Firma → Firmeninformationen → Unfallversicherung). Nur für Admins:
 * Die Pfade liegen unter {@code /api/firma/**} (Admin-Zeile in der SecurityConfig). Jahr, Beitrag und
 * Lohnsumme kommen als Text und werden im Dienst geprüft, damit jede Fehleingabe eine verständliche
 * Meldung bekommt.
 */
@RestController
@RequestMapping("/api/firma")
@RequiredArgsConstructor
public class BgBescheidController {

    private final BgBeitraegeUebersicht uebersicht;
    private final BgBescheidSpeichern speichern;
    private final BgBescheidFassungen fassungen;
    private final BgBescheidAnzeige anzeige;
    private final BgBescheidVorschlag vorschlag;

    /** Jahre seitenweise, neueste zuerst; {@code groesse} 1 … 30, Standard 10. */
    @GetMapping("/bg-beitraege")
    public Seite<BgBeitragsJahrDto> uebersicht(@RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "10") int groesse) {
        return uebersicht.seite(seite, groesse);
    }

    /** BG-Satz, mit dem im laufenden Jahr gerechnet wird, samt Herkunft. */
    @GetMapping("/bg-satz")
    public BgSatzHerkunft kalkulationssatz() {
        return uebersicht.kalkulationssatz();
    }

    /** Dieselbe Zeile wie in {@code eintraege} von {@code GET /bg-beitraege}, für genau ein Jahr (2000 … laufendes Jahr + 1, sonst 400). */
    @GetMapping("/bg-beitraege/{jahr}")
    public BgBeitragsJahrDto jahr(@PathVariable String jahr) {
        return uebersicht.jahr(jahr);
    }

    /** Neuer Bescheid bzw. Korrekturbescheid für ein Jahr, das schon einen hat (alter Stand wird Fassung). */
    @PostMapping(value = "/bg-bescheide", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public BgBescheidDto eintragen(@RequestParam(required = false) String jahr,
            @RequestParam(required = false) String beitrag, @RequestParam(required = false) String lohnsumme,
            @RequestParam(required = false) MultipartFile datei, Authentication authentication) {
        return speichern.eintragen(jahr, beitrag, lohnsumme, datei,
                FrontendUserPrincipal.anzeigenameAus(authentication));
    }

    /** Korrigiert einen Bescheid; ohne {@code datei} bleibt die PDF. */
    @PutMapping(value = "/bg-bescheide/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BgBescheidDto aendern(@PathVariable Long id, @RequestParam(required = false) String jahr,
            @RequestParam(required = false) String beitrag, @RequestParam(required = false) String lohnsumme,
            @RequestParam(required = false) MultipartFile datei, Authentication authentication) {
        return speichern.aendern(id, jahr, beitrag, lohnsumme, datei,
                FrontendUserPrincipal.anzeigenameAus(authentication));
    }

    @GetMapping("/bg-bescheide/{id}/pdf")
    public ResponseEntity<Resource> pdf(@PathVariable Long id) {
        return pdfAntwort(anzeige.pdf(id));
    }

    /** Frühere Stände, neueste zuerst; {@code groesse} 1 … 50, Standard 10. */
    @GetMapping("/bg-bescheide/{id}/fassungen")
    public Seite<BgBescheidFassungDto> fassungen(@PathVariable Long id,
            @RequestParam(defaultValue = "0") int seite, @RequestParam(defaultValue = "10") int groesse) {
        return fassungen.seite(id, seite, groesse);
    }

    @GetMapping("/bg-bescheide/fassungen/{fassungId}/pdf")
    public ResponseEntity<Resource> fassungPdf(@PathVariable Long fassungId) {
        return pdfAntwort(fassungen.pdf(fassungId));
    }

    /** KI liest Jahr, Beitrag und Lohnsumme; speichert nichts. Immer 200, außer die PDF ist kaputt (400). */
    @PostMapping(value = "/bg-bescheide/vorschlag", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BgBescheidVorschlagDto vorschlag(@RequestParam(required = false) MultipartFile datei) {
        return vorschlag.vorschlag(datei);
    }

    private static ResponseEntity<Resource> pdfAntwort(Optional<AbgelegtePdf> pdf) {
        return pdf.map(p -> PdfInlineAntwort.aus(p.pfad(), p.anzeigeName()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
