package org.example.kalkulationsprogramm.controller;

import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektNachkalkulationDto;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektNachkalkulationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Ergebnis eines Projekts laut Nachkalkulation. Rechte wie {@code /{projektID}/eingangsrechnungen}. */
@RestController
@RequestMapping("/api/projekte")
@RequiredArgsConstructor
public class ProjektNachkalkulationController {

    private final ProjektNachkalkulationService nachkalkulation;
    private final LieferantDokumentZugriffService zugriff;

    /**
     * Wer Lieferantenrechnungen sehen darf, bekommt immer die volle Summe – auch wenn einzelne andere
     * Dokumenttypen für ihn gesperrt sind. Sonst bleiben Material und Ergebnis leer.
     */
    @GetMapping("/{projektID}/nachkalkulation")
    public ProjektNachkalkulationDto nachkalkulation(@PathVariable Long projektID,
            @RequestParam(value = "token", required = false) String token, Authentication authentication) {
        Set<LieferantDokumentTyp> sichtbar = zugriff.sichtbareTypen(token, authentication)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bitte zuerst anmelden."));
        return nachkalkulation.fuerProjekt(projektID)
                .map(ergebnis -> ProjektNachkalkulationDto.aus(ergebnis,
                        sichtbar.contains(LieferantDokumentTyp.RECHNUNG)))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Das Projekt wurde nicht gefunden."));
    }
}
