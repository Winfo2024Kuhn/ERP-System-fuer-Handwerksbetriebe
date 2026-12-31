package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto;
import org.example.kalkulationsprogramm.dto.KasseUebersichtDto;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltAuszahlung;
import org.example.kalkulationsprogramm.service.kasse.KasseUebersicht;
import org.example.kalkulationsprogramm.service.kasse.KassengeldFehltException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Kopf der Seite „Kasse“ und das Auszahlen des Ehegattengehalts. Rechte wie bei den übrigen Kassen-Endpunkten
 * ({@link BelegZugriff}): lesen mit Leserecht, auszahlen mit dem Recht zum Erfassen.
 */
@RestController
@RequestMapping("/api/buchhaltung/kasse")
@RequiredArgsConstructor
public class KasseUebersichtController {

    private final BelegZugriff belegZugriff;
    private final KasseUebersicht uebersicht;
    private final EhegattengehaltAuszahlung auszahlung;

    @GetMapping("/uebersicht")
    public KasseUebersichtDto uebersicht(@RequestParam(value = "token", required = false) String token,
                                         Authentication auth) {
        belegZugriff.mitLeserecht(token, auth);
        return uebersicht.lade();
    }

    /** Das Geld ist bar übergeben: bucht den Lohn mit Quittung und, wenn nötig, zuerst das fehlende Geld. */
    @PostMapping("/ehegattengehalt/uebergabe")
    public EhegattengehaltDto.Uebergeben uebergabe(@RequestBody EhegattengehaltDto.Uebergabe anfrage,
                                                   @RequestParam(value = "token", required = false) String token,
                                                   Authentication auth) {
        return auszahlung.uebergib(anfrage, belegZugriff.mitSchreibrecht(token, auth));
    }

    /** Das Gehalt ist überwiesen: hakt den Monat ab, ohne Buchung im Kassenbuch. */
    @PostMapping("/ehegattengehalt/ueberweisung")
    public EhegattengehaltDto.Ueberweisung ueberweisung(@RequestBody EhegattengehaltDto.Ueberweisung anfrage,
                                                        @RequestParam(value = "token", required = false) String token,
                                                        Authentication auth) {
        return auszahlung.ueberwiesen(anfrage, belegZugriff.mitSchreibrecht(token, auth));
    }

    /** Das Fenster fragt danach, woher das Geld kommt, und schickt die Übergabe noch einmal. */
    @ExceptionHandler(KassengeldFehltException.class)
    ResponseEntity<GeldFehlt> geldFehlt(KassengeldFehltException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new GeldFehlt(e.getMessage(), e.getFehlbetrag()));
    }

    @ExceptionHandler(KassenbuchGesperrtException.class)
    ResponseEntity<Map<String, String>> monatAbgeschlossen(KassenbuchGesperrtException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage(),
                "hinweis", e.getLoesungshinweis() == null ? "" : e.getLoesungshinweis()));
    }

    /** Datum oder Auswahl unlesbar; der gesendete Inhalt kommt nicht zurück. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unlesbar(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("message",
                "Monat, Datum oder Auswahl stimmen nicht. Lade die Seite neu und versuch es noch einmal."));
    }

    record GeldFehlt(String message, BigDecimal fehlbetrag) {
    }
}
