package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.HandyAnmeldung;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.service.MitarbeiterService;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterLohnfelder;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Eigenes Profil für die Handy-App: der Mitarbeiter aus der geprüften Anmeldung ({@link HandyAnmeldung}),
 * ohne Lohnbeträge (die zeigt die Handy-App nie) und ohne Anmelde-Code.
 */
@RestController
@RequiredArgsConstructor
public class HandyProfilController {

    private final MitarbeiterService service;

    @GetMapping("/api/zeiterfassung/mein/profil")
    public ResponseEntity<MitarbeiterDto> profil() {
        return service.findById(HandyAnmeldung.mitarbeiterId())
                .map(MitarbeiterLohnfelder::verberge)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * <b>Übergang, entfällt später:</b> alte Adresse mit dem Code im Pfad (alte App-Fassung im Cache, alte
     * QR-Codes). Der Filter hat den Code aus dem Pfad schon geprüft; die Antwort ist dieselbe wie
     * {@link #profil()}.
     */
    @GetMapping("/api/mitarbeiter/by-token/{token}")
    public ResponseEntity<MitarbeiterDto> profilUeberAlteAdresse(@PathVariable("token") String token) {
        return profil();
    }
}
