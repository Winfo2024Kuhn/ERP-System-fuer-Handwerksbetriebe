package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.dto.Projekt.KundenzahlungRequest;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektDokumentResponseDto;
import org.example.kalkulationsprogramm.service.kundenzahlung.KundenzahlungService;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * Zahlung auf eine Kundenrechnung in den offenen Posten (Issue #472). Der Pfad liegt unter {@code /api/projekte}, weil
 * der {@code FinanzenZugriffInterceptor} ihn dort mit dem Recht „Finanzen“ schützt.
 */
@RestController
@RequestMapping("/api/projekte/dokumente")
@RequiredArgsConstructor
@Validated
public class KundenzahlungController {

    private final KundenzahlungService zahlungen;
    private final AusgangsDokumentAnfrageHilfe anfrageHilfe;

    @PutMapping("/{id}/bezahlt")
    public ProjektDokumentResponseDto setze(
            @PathVariable @Positive(message = "Diese Rechnung gibt es nicht.") Long id,
            @Valid @RequestBody KundenzahlungRequest anfrage, Authentication authentication,
            HttpServletRequest request) {
        return zahlungen.setze(id, anfrage, FrontendUserPrincipal.idAus(authentication), anfrageHilfe.clientIp(request));
    }

    /** Datum oder Betrag unlesbar; der gesendete Inhalt kommt nicht zurück. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unlesbar(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("message", "Datum oder Betrag stimmen nicht. Prüf die Angaben."));
    }
}
