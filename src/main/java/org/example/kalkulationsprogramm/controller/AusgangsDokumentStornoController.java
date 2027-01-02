package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.StornoAntwortDto;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.stornoneuauflage.StornoNeuauflageService;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Storno von Ausgangsrechnungen und „Neue Rechnung aus Storno“ (Basis-URL wie
 * {@link AusgangsGeschaeftsDokumentController}). Der Bearbeiter im GoBD-Audit kommt immer aus der
 * Anmeldung ({@link FrontendUserPrincipal#idAus}), die IP aus dem {@code ClientIpResolver}.
 */
@Slf4j
@RestController
@RequestMapping("/api/ausgangs-dokumente")
@RequiredArgsConstructor
public class AusgangsDokumentStornoController {

    private final AusgangsGeschaeftsDokumentService service;
    private final StornoNeuauflageService stornoNeuauflageService;
    private final AusgangsDokumentAnfrageHilfe hilfe;

    /**
     * Dokument stornieren: nur gebuchte Rechnungen (keine Stornorechnungen, keine Entwürfe).
     * Erstellt ein Storno-Gegendokument. Die Antwort enthält die Stornorechnung und
     * Hinweise zu betroffenen Schlussrechnungen (mitstorniert oder als Entwurf zu prüfen). Beim Storno
     * einer Gutschrift steht in {@code hinweis}, wenn die bezahlte Rechnung dadurch einen Nachlass hat.
     */
    @PostMapping("/{id}/storno")
    public ResponseEntity<?> stornieren(@PathVariable Long id,
                                        @RequestParam(required = false) String grund,
                                        Authentication authentication,
                                        HttpServletRequest request) {
        try {
            AusgangsGeschaeftsDokumentService.StornoErgebnis ergebnis = service.stornierenMitHinweisen(
                    id, FrontendUserPrincipal.idAus(authentication), hilfe.clientIp(request), grund);
            AusgangsGeschaeftsDokumentResponseDto antwort = service.findById(ergebnis.storno().getId());
            if (antwort != null) {
                antwort.setHinweis(ergebnis.hinweis());
            }
            return ResponseEntity.ok(new StornoAntwortDto(antwort, ergebnis.hinweise()));
        } catch (ObjectOptimisticLockingFailureException e) {
            // Versionskonflikt: an den RestExceptionHandler durchreichen (409 mit Handwerker-Meldung).
            throw e;
        } catch (ResponseStatusException e) {
            // Fachliche Meldung mit Status: als JSON {message} über den RestExceptionHandler.
            throw e;
        } catch (RuntimeException e) {
            log.error("Fehler beim Stornieren von Dokument {}: {}", id, e.getMessage(), e);
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Neue Rechnung aus einer stornierten Rechnung bzw. ihrer Stornorechnung ({@code id}):
     * bearbeitbarer Entwurf mit denselben Inhalten, neuer Nummer und heutigem Datum, verknüpft über
     * „Ersatz für“ / „Ersetzt durch“ (Regeln in {@link StornoNeuauflageService}). Kein Body. Der
     * Aufrufer bekommt wie beim Anlegen sofort das Bearbeiten-Lock. Fehler kommen als JSON
     * {@code {message}}: 404 unbekannt, 400 kein Rechnungstyp/nicht storniert/Regel des Anlegens,
     * 409 schon ersetzt.
     */
    @PostMapping("/{id}/neu-aus-storno")
    public ResponseEntity<AusgangsGeschaeftsDokumentResponseDto> neuAusStorno(@PathVariable Long id,
            Authentication authentication,
            HttpServletRequest request) {
        AusgangsGeschaeftsDokument neu = stornoNeuauflageService.neuAusStorno(
                id, FrontendUserPrincipal.idAus(authentication), hilfe.clientIp(request));
        hilfe.sperreFuerErsteller(neu.getId(), authentication);
        return ResponseEntity.ok(service.findById(neu.getId()));
    }
}
