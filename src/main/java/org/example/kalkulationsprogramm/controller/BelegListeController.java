package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.service.beleg.BelegListe;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Belegliste der Seite „Belege &amp; Kasse“ (seitenweise) und Zahl am Reiter „Eingang“. Dieselbe
 * Rechteprüfung wie die übrigen Beleg-Endpunkte ({@link BelegZugriff}); ohne Recht 403, unbekannte
 * Ansicht oder zu lange Suche 400 mit {@code {message}} (über {@code RestExceptionHandler}).
 */
@RestController
@RequestMapping("/api/buchhaltung")
@RequiredArgsConstructor
public class BelegListeController {

    private final BelegZugriff belegZugriff;
    private final BelegListe belegListe;

    /**
     * {@code ansicht}: {@code eingang} (neu) oder {@code alle} (ohne verworfene); {@code suche} durchsucht
     * Belegnummer, Beschreibung, Lieferant, KI-Lieferant und Dateinamen. Filter, Suche und Seitenschnitt
     * laufen in der Datenbank ({@link BelegListe}).
     */
    @GetMapping("/belege")
    public Seite<BelegDto.Response> belege(
            @RequestParam(value = "ansicht", defaultValue = "alle") String ansicht,
            @RequestParam(value = "suche", required = false) String suche,
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "50") int groesse,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        belegZugriff.mitLeserecht(token, auth);
        return belegListe.seite(ansicht, suche, seite, groesse);
    }

    /** Zahl für den Reiter „Eingang“: Belege mit Status NEU, als Zählabfrage. */
    @GetMapping("/belege/anzahl-eingang")
    public Map<String, Long> anzahlEingang(
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        belegZugriff.mitLeserecht(token, auth);
        return Map.of("anzahl", belegListe.anzahlEingang());
    }
}
