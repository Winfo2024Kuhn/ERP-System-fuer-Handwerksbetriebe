package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.OffenerVorschlag;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.PositionOhneZeugnis;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnisse;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Suchtreffer;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.TeilHinzufuegen;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.zeugnis.LagerZeugnisse;
import org.example.kalkulationsprogramm.service.zeugnis.ProjektZeugnisOrdner;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPdf;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZugriff;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * Werkstoffzeugnisse im Projektordner „Zertifizierungsunterlagen“: ansehen, als eine PDF laden, für Lagerware suchen
 * und hinzufügen. Nur am PC. Regeln und Antworten: docs/WERKSTOFFZEUGNISSE.md.
 */
@Validated
@RestController
@RequestMapping("/api/werkstoffzeugnisse")
@RequiredArgsConstructor
public class ProjektWerkstoffzeugnisController {

    private final ProjektZeugnisOrdner ordner;
    private final LagerZeugnisse lager;
    private final ZeugnisPdf pdf;
    private final ZeugnisZugriff zugriff;
    private final AngemeldeterMitarbeiterService angemeldet;

    private static Pageable seite(int seite, int groesse) {
        return SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, null);
    }

    @GetMapping("/projekt/{projektId}")
    public ProjektZeugnisse liste(@PathVariable @Positive Long projektId,
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "50") int groesse, Authentication auth) {
        return ordner.liste(projektId, seite(seite, groesse), zugriff.sicht(auth));
    }

    @GetMapping("/projekt/{projektId}/offen")
    public Seite<OffenerVorschlag> offen(@PathVariable @Positive Long projektId,
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "25") int groesse, Authentication auth) {
        return ordner.offen(projektId, seite(seite, groesse), zugriff.sicht(auth));
    }

    @GetMapping("/projekt/{projektId}/ohne-zeugnis")
    public Seite<PositionOhneZeugnis> ohneZeugnis(@PathVariable @Positive Long projektId,
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "25") int groesse, Authentication auth) {
        return ordner.ohneZeugnis(projektId, seite(seite, groesse), zugriff.sicht(auth));
    }

    /** Alle Zeugnisse des Projekts als eine PDF. */
    @GetMapping("/projekt/{projektId}/pdf")
    public ResponseEntity<Resource> pdf(@PathVariable @Positive Long projektId, Authentication auth) {
        zugriff.sicht(auth);
        return ZeugnisDateiAntwort.aus(pdf.projekt(projektId));
    }

    @GetMapping("/suche")
    public Seite<Suchtreffer> suche(@RequestParam("q") String q,
            @RequestParam(value = "projektId", required = false) @Positive Long projektId,
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "20") int groesse, Authentication auth) {
        return lager.suche(q, projektId, seite(seite, groesse), zugriff.sicht(auth));
    }

    @PostMapping("/projekt/{projektId}/teile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void fuegeHinzu(@PathVariable @Positive Long projektId, @Valid @RequestBody TeilHinzufuegen eingabe,
            Authentication auth) {
        zugriff.sicht(auth);
        Mitarbeiter von = angemeldet.bearbeiter(auth);
        lager.fuegeHinzu(projektId, eingabe.teilId(), von);
    }

    @DeleteMapping("/projekt/{projektId}/teile/{teilId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void entferne(@PathVariable @Positive Long projektId, @PathVariable @Positive Long teilId,
            Authentication auth) {
        zugriff.sicht(auth);
        angemeldet.bearbeiter(auth);
        lager.entferne(projektId, teilId);
    }
}
