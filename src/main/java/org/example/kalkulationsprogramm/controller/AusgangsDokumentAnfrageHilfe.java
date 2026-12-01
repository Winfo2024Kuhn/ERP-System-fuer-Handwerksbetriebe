package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.ClientIpResolver;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.dto.DatensatzLockDto;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Gemeinsame Bausteine der Ausgangsdokument-Controller ({@link AusgangsGeschaeftsDokumentController},
 * {@link AusgangsDokumentStornoController}): Absender-IP fürs GoBD-Audit und das Bearbeiten-Lock für
 * den Ersteller eines neuen Dokuments.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AusgangsDokumentAnfrageHilfe {

    private final ClientIpResolver clientIpResolver;
    private final DatensatzLockService dokumentLockService;

    /**
     * Absender-IP fürs GoBD-Audit. {@code X-Forwarded-For} zählt nur, wenn ein freigegebener Proxy
     * ihn gesetzt hat – sonst könnte der Client die IP fälschen.
     */
    public String clientIp(HttpServletRequest request) {
        return request == null ? null : clientIpResolver.resolve(request);
    }

    /**
     * Vergibt dem Ersteller eines neuen Dokuments direkt das Soft-Lock – sonst scheitert das
     * unmittelbar folgende PUT mit 409, weil der Lock-Hook der Seite die neue ID erst nach einem
     * Reload sieht. Eigenes try/catch: Geht das schief, bleibt das bereits gespeicherte Dokument
     * trotzdem als 200 sichtbar; das nächste PUT scheitert dann sauber mit 409 statt einem
     * irreführenden 400. Ohne Anmeldung passiert nichts.
     */
    public void sperreFuerErsteller(Long dokumentId, Authentication authentication) {
        FrontendUserPrincipal principal = FrontendUserPrincipal.aus(authentication);
        if (principal == null) {
            return;
        }
        try {
            var lockResult = dokumentLockService.acquire(
                    SperrbarerTyp.AUSGANG, dokumentId, principal.getId(), principal.getDisplayName());
            if (!DatensatzLockDto.ACQUIRED.equals(lockResult.status())) {
                log.warn("Lock-Vergabe nach Anlegen fuer Dokument {} unerwartet: {}", dokumentId, lockResult.status());
            }
        } catch (RuntimeException lockEx) {
            log.warn("Lock-Vergabe nach Anlegen fuer Dokument {} fehlgeschlagen: {}", dokumentId, lockEx.getMessage());
        }
    }
}
