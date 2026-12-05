package org.example.kalkulationsprogramm.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstelleAuswertungDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstelleKennzahlenDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungenSeiteDto;
import org.example.kalkulationsprogramm.service.kostenstellen.KostenstellenAuswertungService;
import org.example.kalkulationsprogramm.service.kostenstellen.KostenstellenBuchungsAnfrage;
import org.example.kalkulationsprogramm.service.kostenstellen.KostenstellenBuchungsAnfrage.Eingabe;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Kosten je Kostenstelle für die Seiten „Kostenstellen“ und „Kostenstelle“ (Detail) am PC: Übersicht
 * aller Kostenstellen, Kennzahlen, Buchungsliste und Export. Nur lesend; gerechnet wird im
 * {@link KostenstellenAuswertungService}. Wer nicht angemeldet ist, bekommt 401; jeder sieht nur die
 * Lieferanten-Dokumente und Belege, die er auch sonst sehen darf.
 */
@RestController
@RequiredArgsConstructor
public class KostenstellenAuswertungController {

    private static final String DETAIL = "/api/kostenstellen-auswertung/{kostenstelleId}";
    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final KostenstellenAuswertungService service;

    /**
     * Alle aktiven Kostenstellen eines Jahres (optional eines Monats) mit Vorjahr. Der Pfad stammt
     * aus der Bestellübersicht und bleibt, weil ihn auch die Erfolgsanalyse nutzt.
     */
    @GetMapping("/api/bestellungen-uebersicht/kostenstellen/auswertung")
    public ResponseEntity<List<KostenstelleAuswertungDto>> auswertung(
            @RequestParam int jahr,
            @RequestParam(value = "monat", required = false) Integer monat,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        var sicht = service.sicht(token, auth);
        if (sicht.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        KostenstellenBuchungsAnfrage.pruefeMonat(monat);
        return ResponseEntity.ok(service.auswertung(jahr, monat, sicht.get()));
    }

    /** Kennzahlen einer Kostenstelle; ohne {@code jahr} nur Kostenstelle und Buchungen ohne Datum. */
    @GetMapping(DETAIL + "/kennzahlen")
    public ResponseEntity<KostenstelleKennzahlenDto> kennzahlen(
            @PathVariable long kostenstelleId,
            @RequestParam(value = "jahr", required = false) String jahr,
            @RequestParam(value = "monat", required = false) String monat,
            Authentication auth) {
        var sicht = service.sicht(null, auth);
        if (sicht.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(service.kennzahlen(kostenstelleId,
                KostenstellenBuchungsAnfrage.zeitraum(jahr, monat), sicht.get()));
    }

    /** Eine Seite der Buchungen; ohne {@code jahr} alle Jahre samt Buchungen ohne Datum. */
    @GetMapping(DETAIL + "/buchungen")
    public ResponseEntity<KostenstellenBuchungenSeiteDto> buchungen(
            @PathVariable long kostenstelleId,
            @RequestParam(value = "jahr", required = false) String jahr,
            @RequestParam(value = "monat", required = false) String monat,
            @RequestParam(value = "suche", required = false) String suche,
            @RequestParam(value = "lieferantId", required = false) String lieferantId,
            @RequestParam(value = "quelle", required = false) String quelle,
            @RequestParam(value = "sortierung", required = false) String sortierung,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "" + KostenstellenBuchungsAnfrage.GROESSE_STANDARD) int size,
            Authentication auth) {
        var sicht = service.sicht(null, auth);
        if (sicht.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        KostenstellenBuchungsAnfrage anfrage = KostenstellenBuchungsAnfrage
                .von(new Eingabe(jahr, monat, suche, lieferantId, quelle, sortierung), page, size);
        return ResponseEntity.ok(service.buchungen(kostenstelleId, anfrage, sicht.get()));
    }

    /** Alle Treffer derselben Filter als CSV für Excel. */
    @GetMapping(DETAIL + "/buchungen/export")
    public ResponseEntity<byte[]> export(
            @PathVariable long kostenstelleId,
            @RequestParam(value = "jahr", required = false) String jahr,
            @RequestParam(value = "monat", required = false) String monat,
            @RequestParam(value = "suche", required = false) String suche,
            @RequestParam(value = "lieferantId", required = false) String lieferantId,
            @RequestParam(value = "quelle", required = false) String quelle,
            @RequestParam(value = "sortierung", required = false) String sortierung,
            Authentication auth) {
        var sicht = service.sicht(null, auth);
        if (sicht.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        KostenstellenBuchungsAnfrage anfrage = KostenstellenBuchungsAnfrage
                .von(new Eingabe(jahr, monat, suche, lieferantId, quelle, sortierung), 0, 1);
        var datei = service.export(kostenstelleId, anfrage, sicht.get());
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(datei.dateiname()).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(datei.inhalt());
    }
}
