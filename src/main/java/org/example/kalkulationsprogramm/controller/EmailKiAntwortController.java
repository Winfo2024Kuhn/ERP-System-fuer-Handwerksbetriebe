package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenRequest;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenResponse;
import org.example.kalkulationsprogramm.service.emailki.EmailAntwortService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * „Antwort schreiben“ im E-Mail-Formular. Zugriff wie {@code POST /api/email/beautify}: jeder angemeldete Nutzer. Eigener
 * Controller, weil {@link EmailController} schon zu groß ist.
 */
@Slf4j
@RestController
@RequestMapping("/api/email")
@RequiredArgsConstructor
public class EmailKiAntwortController {

    private final EmailAntwortService antworten;

    /** Höchstens drei Vorschläge; 400 bei ungültiger Eingabe, 503 wenn ausgeschaltet, 502 ohne Body bei KI-Fehler. */
    @PostMapping("/ki-antworten")
    public ResponseEntity<EmailKiAntwortenResponse> schlageVor(@RequestBody EmailKiAntwortenRequest anfrage) {
        try {
            return ResponseEntity.ok(antworten.schlageVor(anfrage));
        } catch (IOException e) {
            log.warn("Antwortvorschläge fehlgeschlagen: {}", e.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        }
    }
}
