package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.mahnwesen.MahnEinstellungDto;
import org.example.kalkulationsprogramm.dto.mahnwesen.MahnEinstellungEingabe;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnEinstellungService;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Einstellungen → Nummern & Belege → Mahnungen: automatisch mahnen und die Frist je Schreiben. Nur Admins. */
@NurAdminAmPc("Die Mahn-Einstellungen kann nur ein Admin öffnen und ändern.")
@RestController
@RequestMapping("/api/firma/mahnverfahren")
@RequiredArgsConstructor
public class MahnEinstellungController {

    private final MahnEinstellungService einstellungen;

    @GetMapping
    public MahnEinstellungDto einstellung() {
        return einstellungen.lese();
    }

    @PutMapping
    public MahnEinstellungDto speichere(@RequestBody MahnEinstellungEingabe eingabe) {
        return einstellungen.speichere(eingabe);
    }

    /** Der gesendete Inhalt kommt nicht zurück. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unlesbar(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("message", MahnEinstellungService.TAGE_UNGUELTIG));
    }
}
