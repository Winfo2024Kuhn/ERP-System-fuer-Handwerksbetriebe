package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.SteuerartUmstellenDto;
import org.example.kalkulationsprogramm.service.steuer.SteuerartUmstellungService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/** Umsatzsteuer eines noch änderbaren Ausgangsdokuments umstellen (Regeln im Service). */
@RestController
@RequestMapping("/api/ausgangs-dokumente")
@RequiredArgsConstructor
public class AusgangsDokumentSteuerartController {

    private final SteuerartUmstellungService umstellung;
    private final AusgangsDokumentAnfrageHilfe hilfe;

    /**
     * Stellt das Dokument auf die Steuerart der Firmeneinstellung um oder schaltet die Bauleistung nach
     * § 13b UStG ein ({@code BAULEISTUNG_13B}) und aus ({@code REGEL}), beides nicht
     * beim Kleinunternehmer. Rechte wie beim Speichern:
     * 401 ohne Anmeldung, 409 ohne Bearbeiten-Sperre. Fehler als JSON {@code {message}}.
     */
    @PutMapping("/{id}/steuerart")
    public ResponseEntity<AusgangsGeschaeftsDokumentResponseDto> umstellen(@PathVariable Long id,
            @RequestBody SteuerartUmstellenDto wunsch, Authentication authentication, HttpServletRequest request) {
        FrontendUserPrincipal principal = FrontendUserPrincipal.aus(authentication);
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(
                umstellung.stelleUm(id, wunsch.steuerart(), principal.getId(), hilfe.clientIp(request)));
    }
}
