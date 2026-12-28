package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelErgebnisDto;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelVorschauDto;
import org.example.kalkulationsprogramm.service.lieferantduplikat.NummernDoppelBereinigung;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Doppelte Lieferantenbelege (gleiche Nummer) ansehen und löschen. Nur für Admins, siehe
 * {@code SecurityConfig}; einen Knopf gibt es nicht ({@code docs/ADMIN_ENDPUNKTE.md}).
 */
@RestController
@RequestMapping("/api/lieferant-dokumente/duplicates")
@RequiredArgsConstructor
public class LieferantDoppelController {

    private final NummernDoppelBereinigung bereinigung;

    /** Zeigt, was {@link #loesche} tun würde, und ändert nichts. */
    @GetMapping
    public NummernDoppelVorschauDto zeige(Authentication authentication) {
        return bereinigung.vorschau(authentication);
    }

    /** Alles oder nichts: Lässt sich ein Beleg nicht löschen, kommt 409, und nichts ist gelöscht. */
    @DeleteMapping
    public NummernDoppelErgebnisDto loesche(Authentication authentication) {
        return bereinigung.loesche(authentication);
    }
}
