package org.example.kalkulationsprogramm.config;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Antwort, wenn jemand ohne Anmeldung etwas Geschütztes aufruft – gemeinsam für die
 * {@code /api/**}-Kette und den Catch-all der {@link SecurityConfig}.
 *
 * <ul>
 *   <li><b>Seitenaufruf im Browser</b> (Adresse eingetippt, Lesezeichen, Neuladen – siehe
 *       {@link #istSeitenaufruf}): {@code 302} auf {@code /login?weiter=<Pfad + Query, URL-kodiert>},
 *       {@code Cache-Control: no-store}. Das PC-Frontend springt nach dem Anmelden zurück.
 *       Das Ziel steht nur drin, wenn es sicher ist ({@link #anmeldeAdresse}), sonst nur
 *       {@code /login} – Schutz vor offener Weiterleitung.</li>
 *   <li><b>Alles andere</b> (API, {@code fetch} mit JSON, Dateien, POST …): wie bisher
 *       {@code 401} {@code {"success":false,"message":"Nicht authentifiziert."}}.</li>
 * </ul>
 * Handy-App-, Website- und IDS-Kette haben eigene Antworten und nutzen diese Klasse nicht.
 */
public class SeitenAufrufAnmeldung implements AuthenticationEntryPoint {

    /** Höchstlänge von Pfad + Query im Ziel; längere Ziele werden weggelassen. */
    static final int MAX_ZIEL_LAENGE = 2000;

    private static final String ANMELDESEITE = "/login";

    /** Bereiche, die nie eine Seite des PC-Frontends sind (API, Actuator, Handy-App, Dateien). */
    private static final List<String> KEINE_SEITEN = List.of(
            "/api/", "/actuator", "/zeiterfassung", "/assets/", "/static/");

    private final ObjectMapper objectMapper;

    public SeitenAufrufAnmeldung(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        if (istSeitenaufruf(request)) {
            response.setStatus(HttpServletResponse.SC_FOUND);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setHeader(HttpHeaders.LOCATION, anmeldeAdresse(
                    request.getContextPath(), pfadInDerAnwendung(request), request.getQueryString()));
            return;
        }
        schreibeNichtAngemeldet(response);
    }

    /**
     * Seitenaufruf im Browser: GET oder HEAD, {@code Accept} enthält {@code text/html}, der Pfad
     * (ohne Kontextpfad) liegt nicht unter {@code /api}, {@code /actuator}, {@code /zeiterfassung},
     * {@code /assets/}, {@code /static/}, und das letzte Pfadsegment hat keine Dateiendung.
     */
    static boolean istSeitenaufruf(HttpServletRequest request) {
        String methode = request.getMethod();
        if (!"GET".equals(methode) && !"HEAD".equals(methode)) {
            return false;
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        if (accept == null || !accept.toLowerCase(Locale.ROOT).contains("text/html")) {
            return false;
        }
        String pfad = pfadInDerAnwendung(request);
        if (pfad.equals("/api") || KEINE_SEITEN.stream().anyMatch(pfad::startsWith)) {
            return false;
        }
        return !pfad.substring(pfad.lastIndexOf('/') + 1).contains(".");
    }

    /**
     * Adresse der Anmeldeseite, mit {@code weiter=<Pfad + Query>} nur bei sicherem Ziel: beginnt mit
     * genau einem {@code /} (nicht {@code //}, nicht {@code /\}), keine Steuerzeichen, höchstens
     * {@link #MAX_ZIEL_LAENGE} Zeichen, nicht {@code /} und nicht die Anmeldeseite selbst
     * ({@code /login}, {@code /login/…}, {@code /login?…}, {@code /login#…}; {@code /loginprotokoll} ist erlaubt).
     */
    static String anmeldeAdresse(String kontextPfad, String pfad, String query) {
        String anmeldung = (kontextPfad == null ? "" : kontextPfad) + ANMELDESEITE;
        String ziel = query == null || query.isEmpty() ? pfad : pfad + "?" + query;
        if (!istSicheresZiel(pfad, ziel)) {
            return anmeldung;
        }
        return anmeldung + "?weiter=" + URLEncoder.encode(ziel, StandardCharsets.UTF_8);
    }

    private static boolean istSicheresZiel(String pfad, String ziel) {
        if (pfad == null || pfad.length() < 2 || pfad.charAt(0) != '/') {
            return false;
        }
        char zweites = pfad.charAt(1);
        if (zweites == '/' || zweites == '\\' || istAnmeldeseite(pfad)) {
            return false;
        }
        return ziel.length() <= MAX_ZIEL_LAENGE && ziel.chars().noneMatch(SeitenAufrufAnmeldung::istSteuerzeichen);
    }

    /** Segmentprüfung wie im Frontend: {@code /login}, {@code /login/…}, {@code /login?…}, {@code /login#…}. */
    private static boolean istAnmeldeseite(String pfad) {
        if (!pfad.startsWith(ANMELDESEITE)) {
            return false;
        }
        if (pfad.length() == ANMELDESEITE.length()) {
            return true;
        }
        char danach = pfad.charAt(ANMELDESEITE.length());
        return danach == '/' || danach == '?' || danach == '#';
    }

    private static boolean istSteuerzeichen(int zeichen) {
        return zeichen < 0x20 || zeichen == 0x7f;
    }

    /** Roher Pfad ohne Kontextpfad (so, wie ihn der Browser geschickt hat, noch kodiert). */
    private static String pfadInDerAnwendung(HttpServletRequest request) {
        String uri = request.getRequestURI() == null ? "" : request.getRequestURI();
        String kontext = request.getContextPath();
        if (kontext != null && !kontext.isEmpty() && uri.startsWith(kontext)) {
            return uri.substring(kontext.length());
        }
        return uri;
    }

    private void schreibeNichtAngemeldet(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        try {
            response.setContentType("application/json;charset=UTF-8");
            objectMapper.writeValue(response.getWriter(),
                    Map.of("success", false, "message", "Nicht authentifiziert."));
        } catch (IOException | JacksonException ignored) {
            // Status steht schon; ein abgebrochener Client braucht keinen Text mehr.
        }
    }
}
