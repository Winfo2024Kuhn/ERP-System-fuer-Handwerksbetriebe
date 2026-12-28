package org.example.kalkulationsprogramm.config;

import java.util.List;

import org.example.kalkulationsprogramm.service.finanzen.FinanzenSichtbarkeitService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sperrt die Daten des Reiters „Finanzen & Controlling“ für Zugänge ohne das Recht
 * „Finanzen sehen“ ({@link FinanzenSichtbarkeitService}): HTTP 403 mit {@link #MELDUNG}.
 *
 * <p><b>Gesperrt</b> sind nur Endpunkte, die ausschließlich die Finanzen-Seiten benutzen
 * (Offene Posten, Rechnungsübersicht, Belege & Kasse, Mietabrechnung, Erfolgsanalyse, Kostenstellen,
 * feste Kosten) – ermittelt über die Aufrufe im PC-Frontend. <b>Frei</b> bleiben Endpunkte, die auch
 * andere Seiten oder die Handy-App brauchen: die Belegerfassung am Handy, die Beleg-Datei (Link aus
 * der Bestellübersicht), die Kostenstellen-Auswahl ({@code /api/bestellungen-uebersicht/kostenstellen}),
 * Projekte, Dokumente, Glocke, Stundensatz-Rechner und BWA (dort ohnehin nur Admins).</p>
 *
 * <p>Geprüft wird jede angemeldete Anfrage (auch ein Handy-Token bekäme 403). Nicht angemeldete
 * Anfragen behandelt vorher Spring Security (401). {@code FinanzenSperreAbdeckungTest} wacht darüber,
 * dass neue Endpunkte der Finanzen-Controller erfasst sind.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FinanzenZugriffInterceptor implements HandlerInterceptor {

    /** Endpunkte, die nur die Finanzen-Seiten benutzen. */
    static final List<String> GESPERRTE_PFADE = List.of(
            "/api/feste-kosten/**",
            "/api/offene-posten/**",
            "/api/projekte/offene-posten/**",
            "/api/projekte/dokumente/*/bezahlt",
            "/api/mahnwesen/mahnungen/**",
            "/api/projekte/umsatz/**",
            "/api/rechnungsuebersicht/**",
            "/api/buchhaltung/**",
            "/api/miete/**",
            "/api/firma/kostenstellen/**",
            "/api/kostenstellen-auswertung/**",
            "/api/bestellungen-uebersicht/kostenstellen/auswertung");

    /**
     * Ausnahmen innerhalb der gesperrten Bereiche: Belegerfassung der Handy-App, die Beleg-Datei
     * (PDF-Link aus Bestellübersicht und Rechnungsliste), die Abfrage der eigenen Beleg-Rechte und der
     * MwSt-Rechner.
     */
    static final List<String> FREIE_PFADE = List.of(
            "/api/buchhaltung/mobile/**",
            "/api/buchhaltung/belege/*/datei",
            "/api/buchhaltung/me/permissions",
            "/api/buchhaltung/mwst-rechner");

    static final String MELDUNG = "Sie haben keinen Zugriff auf Finanzen & Controlling. Fragen Sie Ihren Administrator.";

    /**
     * Über {@link ObjectProvider}, weil {@code @WebMvcTest}-Schnitte den Interceptor (über
     * {@code WebConfig}) laden, den Service aber nicht – dort prüft er nichts. In der laufenden
     * Anwendung ist der Service immer da.
     */
    private final ObjectProvider<FinanzenSichtbarkeitService> sichtbarkeitService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            return true;
        }
        FinanzenSichtbarkeitService service = sichtbarkeitService.getIfAvailable();
        if (service != null && !service.darfFinanzenSehen(authentication)) {
            // Pfad ohne Zeilenumbrüche ins Log (keine Log-Injection), keine Namen (DSGVO).
            Object principal = authentication.getPrincipal();
            Object profil = principal instanceof FrontendUserPrincipal pc ? pc.getId() : "-";
            log.info("Finanzen gesperrt: Profil {} auf {} {}", profil, request.getMethod(),
                    request.getServletPath().replaceAll("[\\r\\n]", "_"));
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, MELDUNG);
        }
        return true;
    }
}
