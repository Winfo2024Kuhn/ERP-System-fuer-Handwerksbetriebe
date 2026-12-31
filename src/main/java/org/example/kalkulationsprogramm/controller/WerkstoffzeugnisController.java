package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.AufteilungEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.PositionRef;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ZeileEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeugnis;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ZuordnungEingabe;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisAnsicht;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisAufteilen;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisEntscheiden;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPdf;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisSicht;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZeilenVonHand;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZugriff;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * Ein Werkstoffzeugnis ansehen, aufteilen und seine Zeilen Positionen zuordnen. Nur am PC. Regeln und Antworten:
 * docs/WERKSTOFFZEUGNISSE.md; die Projektseite liegt in {@link ProjektWerkstoffzeugnisController}.
 */
@Validated
@RestController
@RequestMapping("/api/werkstoffzeugnisse")
@RequiredArgsConstructor
public class WerkstoffzeugnisController {

    private final ZeugnisAnsicht ansicht;
    private final ZeugnisAufteilen aufteilen;
    private final ZeugnisEntscheiden entscheiden;
    private final ZeugnisZeilenVonHand material;
    private final ZeugnisPdf pdf;
    private final ZeugnisZugriff zugriff;
    private final AngemeldeterMitarbeiterService angemeldet;

    @GetMapping("/{dokumentId}")
    public Zeugnis zeugnis(@PathVariable @Positive Long dokumentId, Authentication auth) {
        return ansicht.zeugnis(dokumentId, zugriff.sicht(auth));
    }

    /** Ersetzt die ganze Aufteilung. */
    @PutMapping("/{dokumentId}/aufteilung")
    public Zeugnis teileAuf(@PathVariable @Positive Long dokumentId, @Valid @RequestBody AufteilungEingabe eingabe,
            Authentication auth) {
        ZeugnisSicht sicht = zugriff.sicht(auth);
        aufteilen.speichere(dokumentId, eingabe, angemeldet.bearbeiter(auth));
        return ansicht.zeugnis(dokumentId, sicht);
    }

    /** @param projektId nur die Seiten dieses Projekts; ohne das ganze Dokument */
    @GetMapping("/{dokumentId}/pdf")
    public ResponseEntity<Resource> pdf(@PathVariable @Positive Long dokumentId,
            @RequestParam(value = "projektId", required = false) @Positive Long projektId, Authentication auth) {
        zugriff.sicht(auth);
        return ZeugnisDateiAntwort.aus(pdf.dokument(dokumentId, projektId));
    }

    @GetMapping("/teile/{teilId}/pdf")
    public ResponseEntity<Resource> teilPdf(@PathVariable @Positive Long teilId, Authentication auth) {
        zugriff.sicht(auth);
        return ZeugnisDateiAntwort.aus(pdf.teil(teilId));
    }

    /** Trägt Material von Hand ein, etwa wenn sich das Zeugnis nicht lesen ließ. */
    @PostMapping("/teile/{teilId}/zeilen")
    @ResponseStatus(HttpStatus.CREATED)
    public Zeile trageEin(@PathVariable @Positive Long teilId, @Valid @RequestBody ZeileEingabe eingabe,
            Authentication auth) {
        ZeugnisSicht sicht = zugriff.sicht(auth);
        return ansicht.zeile(material.trageEin(teilId, eingabe, angemeldet.bearbeiter(auth)), sicht);
    }

    /** Nur von Hand Eingetragenes, sonst 409. */
    @PutMapping("/zeilen/{zeileId}")
    public Zeile aendere(@PathVariable @Positive Long zeileId, @Valid @RequestBody ZeileEingabe eingabe,
            Authentication auth) {
        ZeugnisSicht sicht = zugriff.sicht(auth);
        material.aendere(zeileId, eingabe, angemeldet.bearbeiter(auth));
        return ansicht.zeile(zeileId, sicht);
    }

    @DeleteMapping("/zeilen/{zeileId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void loesche(@PathVariable @Positive Long zeileId, Authentication auth) {
        zugriff.sicht(auth);
        material.loesche(zeileId, angemeldet.bearbeiter(auth));
    }

    /** Positionen zur Auswahl, passende zuerst. @param groesse höchstens 100 je Seite */
    @GetMapping("/zeilen/{zeileId}/positionen")
    public Seite<PositionRef> positionen(@PathVariable @Positive Long zeileId,
            @RequestParam(value = "suche", required = false) String suche,
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "25") int groesse, Authentication auth) {
        return entscheiden.positionen(zeileId, suche, SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, null),
                zugriff.sicht(auth));
    }

    /** Ordnet von Hand zu; ohne Positionen gehört die Zeile zu keiner. */
    @PutMapping("/zeilen/{zeileId}/zuordnung")
    public Zeile ordneZu(@PathVariable @Positive Long zeileId, @Valid @RequestBody ZuordnungEingabe eingabe,
            Authentication auth) {
        ZeugnisSicht sicht = zugriff.sicht(auth);
        Mitarbeiter von = angemeldet.bearbeiter(auth);
        entscheiden.ordneZu(zeileId, eingabe.positionIds(), von, sicht);
        return ansicht.zeile(zeileId, sicht);
    }

    /** Danach gilt wieder die automatische Zuordnung. */
    @DeleteMapping("/zeilen/{zeileId}/zuordnung")
    public Zeile nimmZurueck(@PathVariable @Positive Long zeileId, Authentication auth) {
        ZeugnisSicht sicht = zugriff.sicht(auth);
        angemeldet.bearbeiter(auth);
        entscheiden.nimmZurueck(zeileId);
        return ansicht.zeile(zeileId, sicht);
    }
}
