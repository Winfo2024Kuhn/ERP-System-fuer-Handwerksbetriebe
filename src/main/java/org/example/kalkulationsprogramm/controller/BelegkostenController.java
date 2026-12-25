package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Bestellung.BelegZuordnungDto;
import org.example.kalkulationsprogramm.dto.Bestellung.BelegZuordnungRequest;
import org.example.kalkulationsprogramm.dto.Bestellung.GeschaeftsdatenDto;
import org.example.kalkulationsprogramm.dto.Bestellung.ZuordnungDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.beleg.BelegkostenZuordnung;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * „Belegkosten zuordnen“ in Bestellungen: Belege ohne Lieferanten-Dokument bekommen hier ihre Kostenstelle. Lesen darf,
 * wer Belege sehen darf, zuordnen, wer sie erfassen darf (sonst 403). Fachlogik: {@link BelegkostenZuordnung}.
 */
@RestController
@RequestMapping("/api/bestellungen-uebersicht")
@RequiredArgsConstructor
public class BelegkostenController {

    private final BelegkostenZuordnung belegkosten;
    private final BelegZugriff belegZugriff;
    private final LieferantDokumentZuordnungService zuordnungService;

    /**
     * Offene Belege seitenweise, neueste zuerst.
     *
     * @param groesse höchstens 100 je Seite
     * @param suche   Teil von Nummer, Beschreibung oder Dateiname, höchstens 100 Zeichen (sonst 400)
     */
    @GetMapping("/belege-offen")
    public ResponseEntity<Seite<BelegZuordnungDto>> offene(
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "20") int groesse,
            @RequestParam(value = "suche", required = false) String suche,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        if (!darfSehen(token, auth)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(belegkosten.offene(seite, groesse, suche));
    }

    /** Eckdaten eines Belegs für das Zuordnungs-Fenster, mit Vorschlag für die Kostenstelle. */
    @GetMapping("/belegdaten/{belegId}")
    public ResponseEntity<GeschaeftsdatenDto> daten(@PathVariable Long belegId,
            @RequestParam(value = "token", required = false) String token, Authentication auth) {
        if (!darfSehen(token, auth)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.of(belegkosten.daten(belegId));
    }

    @GetMapping("/beleg-zuordnungen/{belegId}")
    public ResponseEntity<List<ZuordnungDto>> zuordnungen(@PathVariable Long belegId,
            @RequestParam(value = "token", required = false) String token, Authentication auth) {
        if (!darfSehen(token, auth)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(belegkosten.zuordnungen(belegId));
    }

    /** Ersetzt die Kostenstellen des Belegs. Projekte sind hier nicht erlaubt. */
    @PostMapping("/beleg-zuordnen")
    public ResponseEntity<Map<String, Object>> ordneZu(@RequestBody(required = false) BelegZuordnungRequest request,
            @RequestParam(value = "token", required = false) String token, Authentication auth) {
        Mitarbeiter aufrufer = belegZugriff.aufrufer(token, auth);
        if (aufrufer == null || !belegZugriff.darfScannen(aufrufer)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (request == null || request.belegId == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Beleg-ID fehlt"));
        }
        try {
            int anzahl = belegkosten.ordneZu(request.belegId, request.projektAnteile,
                    zuordnungService.zugeordnetVon(aufrufer, auth));
            return ResponseEntity.ok(Map.of("success", true, "zuordnungen", anzahl));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private boolean darfSehen(String token, Authentication auth) {
        Mitarbeiter aufrufer = belegZugriff.aufrufer(token, auth);
        return aufrufer != null && belegZugriff.darfSehen(aufrufer);
    }
}
