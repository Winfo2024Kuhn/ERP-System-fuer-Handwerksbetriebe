package org.example.kalkulationsprogramm.service.anfragezugang;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.JsonNodeFactory;

/**
 * Ruft den Freigabe-Dienst des Betriebs auf (Vertrag: {@code docs/ANFRAGE_ZUGANG.md}). Jeder Fehler wird zur
 * {@link ZugangDienstException}; Schlüssel, E-Mail-Adressen, Namen und die Meldung des Dienstes stehen nie im Log. Weiterleitungen werden
 * nicht verfolgt, sonst ginge der Schlüssel an eine fremde Adresse.
 */
@Slf4j
@Component
class ZugangDienstClient {

    private static final Duration VERBINDEN = Duration.ofSeconds(5);
    /** Kurz, weil die Seite der Anfrage darauf wartet. */
    private static final Duration LIMIT_STAND = Duration.ofSeconds(5);
    private static final Duration LIMIT_AENDERN = Duration.ofSeconds(15);
    private static final int MAX_ANTWORT_BYTES = 512 * 1024;

    private final ObjectMapper objectMapper;
    private final AnfrageZugangEinstellungen einstellungen;
    private final Clock clock;
    private final Duration limitStand;
    private final Duration limitAendern;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(VERBINDEN)
            .build();

    @Autowired
    ZugangDienstClient(ObjectMapper objectMapper, AnfrageZugangEinstellungen einstellungen, Clock clock) {
        this(objectMapper, einstellungen, clock, LIMIT_STAND, LIMIT_AENDERN);
    }

    /** Für Tests mit kurzen Zeitlimits. */
    ZugangDienstClient(ObjectMapper objectMapper, AnfrageZugangEinstellungen einstellungen, Clock clock,
            Duration limitStand, Duration limitAendern) {
        this.objectMapper = objectMapper;
        this.einstellungen = einstellungen;
        this.clock = clock;
        this.limitStand = limitStand;
        this.limitAendern = limitAendern;
    }

    ZugangStand stand(List<String> emails) {
        return ZugangAntwortLeser.stand(sende("stand", Map.of("emails", emails), limitStand), LocalDate.now(clock));
    }

    /** Freigeben oder verlängern; die Dauer bestimmt der Dienst. */
    ZugangFreigabe freigeben(String email, String name) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("name", name);
        return ZugangAntwortLeser.freigabe(sende("freigeben", body, limitAendern), email, LocalDate.now(clock));
    }

    void entziehen(String email) {
        ZugangAntwortLeser.pruefeEntzogen(sende("entziehen", Map.of("email", email), limitAendern), email);
    }

    private JsonNode sende(String vorgang, Object body, Duration limit) {
        HttpResponse<byte[]> antwort = warte(vorgang, anfrage(vorgang, body), limit);
        if (antwort.statusCode() != 200) {
            log.warn("Freigabe-Dienst: {} mit HTTP {} abgelehnt", vorgang, antwort.statusCode());
            throw new ZugangDienstException("HTTP " + antwort.statusCode());
        }
        return lies(antwort.body());
    }

    private HttpRequest anfrage(String vorgang, Object body) {
        URI ziel = ziel(vorgang);
        try {
            return HttpRequest.newBuilder(ziel)
                    .header("Authorization", "Bearer " + einstellungen.schluessel())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
        } catch (IllegalArgumentException e) {
            // Fester Text ohne Ursache: Die Meldung von Java enthielte den Schlüssel.
            log.warn("Freigabe-Dienst: anfrage.zugang.api-key enthält unerlaubte Zeichen.");
            throw new ZugangDienstException("Schlüssel ungültig");
        }
    }

    private URI ziel(String vorgang) {
        String basis = einstellungen.adresse();
        try {
            URI uri = URI.create((basis.endsWith("/") ? basis : basis + "/") + "zugang/" + vorgang);
            boolean http = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            if (http && uri.getHost() != null && uri.getUserInfo() == null && uri.getQuery() == null
                    && uri.getFragment() == null) {
                return uri;
            }
        } catch (IllegalArgumentException e) {
            // gleiche Meldung wie unten, ohne die eingetragene Adresse
        }
        log.warn("Freigabe-Dienst: anfrage.zugang.base-url ist keine gültige http(s)-Adresse.");
        throw new ZugangDienstException("Adresse ungültig");
    }

    /** Das Limit gilt für den ganzen Aufruf samt Antworttext, nicht nur bis zu den Kopfzeilen. */
    private HttpResponse<byte[]> warte(String vorgang, HttpRequest anfrage, Duration limit) {
        CompletableFuture<HttpResponse<byte[]>> aufruf =
                httpClient.sendAsync(anfrage, kopf -> new BegrenzteAntwort(MAX_ANTWORT_BYTES));
        String grund;
        try {
            return aufruf.get(limit.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            grund = "keine Antwort in " + limit.toSeconds() + " s";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            grund = "unterbrochen";
        } catch (ExecutionException e) {
            grund = e.getCause().getClass().getSimpleName();
        }
        aufruf.cancel(true);
        log.warn("Freigabe-Dienst: {} fehlgeschlagen ({})", vorgang, grund);
        throw new ZugangDienstException(grund);
    }

    /** Unlesbares gilt als leere Antwort; ob das genügt, entscheidet {@link ZugangAntwortLeser}. */
    private JsonNode lies(byte[] daten) {
        try {
            JsonNode json = objectMapper.readTree(daten);
            return json == null ? JsonNodeFactory.instance.missingNode() : json;
        } catch (JacksonException e) {
            return JsonNodeFactory.instance.missingNode();
        }
    }
}
