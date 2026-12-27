package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.dto.Email.EmailBeautifyRequest;
import org.example.kalkulationsprogramm.dto.Email.EmailBeautifyResponse;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenRequest;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenResponse;
import org.example.kalkulationsprogramm.dto.Email.EmailKiBezug;
import org.example.kalkulationsprogramm.dto.Email.EmailSchreibstil;
import org.example.kalkulationsprogramm.service.EmailAiService;
import org.example.kalkulationsprogramm.service.emailki.EmailAntwortService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;

/**
 * KI-Hilfen im E-Mail-Formular: „Text verbessern“ und „Antwort schreiben“. Zugriff: jeder angemeldete Nutzer.
 * Gespeichert und verschickt wird hier nichts.
 */
@Slf4j
@RestController
@RequestMapping("/api/email")
@RequiredArgsConstructor
public class EmailKiController {

    private final EmailAiService emailAiService;
    private final EmailAntwortService antworten;

    /**
     * Formuliert den eigenen Text einer Mail per KI neu (HTML rein, bereinigtes HTML raus;
     * Tabellen, Bilder und gesperrte Blöcke bleiben unverändert). Hat die KI etwas weggelassen, ist der Text leer und
     * {@code fehlendePunkte} nennt es. Leerer Text ergibt leer, 400 bei unbekanntem Stil, fehlendem Verlauf, zu langem
     * Text oder ungültigem Bezug, 503 solange „E-Mail-Texte verbessern“ in den KI-Funktionen nicht eingeschaltet ist, 502 bei KI-Fehler. Ablauf: {@link EmailAiService}.
     */
    @PostMapping("/beautify")
    public ResponseEntity<EmailBeautifyResponse> beautifyEmail(@RequestBody EmailBeautifyRequest request) {
        if (request == null || request.getBody() == null || request.getBody().trim().isEmpty()) {
            EmailKiBezug.geprueft(request == null ? null : request.getBezug());
            return ResponseEntity.ok(EmailBeautifyResponse.fertig(""));
        }
        EmailSchreibstil stil = EmailSchreibstil.ausAnfrage(request.getStil())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unbekannter Schreibstil."));
        try {
            return ResponseEntity.ok(emailAiService.beautify(request.getBody(), request.getContext(), stil, request.getBezug()));
        } catch (ResponseStatusException ex) {
            // Verständliche Meldung (z. B. „Kein Mail-Verlauf vorhanden“) an den Nutzer durchreichen
            throw ex;
        } catch (Exception ex) {
            // Nur die Fehlerart: die Ursachen zitieren Teile des E-Mail-Entwurfs.
            log.warn("KI-Formulierung fehlgeschlagen: {}", ex.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        }
    }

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
