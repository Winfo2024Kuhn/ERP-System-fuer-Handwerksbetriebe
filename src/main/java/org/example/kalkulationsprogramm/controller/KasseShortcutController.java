package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.EhegattengehaltZahlweg;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KasseShortcutService;
import org.example.kalkulationsprogramm.service.KasseUnterdeckungException;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltKonfiguration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * REST-Endpoints fuer die Kassenbuch-Shortcuts.
 *
 *   POST /api/buchhaltung/kasse/bank-abhebung
 *   POST /api/buchhaltung/kasse/privateinlage
 *   POST /api/buchhaltung/kasse/privatentnahme
 *   GET  /api/buchhaltung/kasse/saldo
 *   GET  /api/buchhaltung/kasse/einstellung
 *   PUT  /api/buchhaltung/kasse/einstellung
 *
 * Auth via Session-Cookie (PC) oder ?token=... (Mobile) — delegiert an
 * BelegZugriff.aufrufer(), gleiche Strategie wie BelegController.
 */
@Slf4j
@RestController
@RequestMapping("/api/buchhaltung/kasse")
@RequiredArgsConstructor
public class KasseShortcutController {

    private final BelegZugriff belegZugriff;
    private final BelegMapper belegMapper;
    private final KasseShortcutService kasseShortcutService;
    private final KasseSaldoService kasseSaldoService;
    private final KasseEinstellungRepository kasseEinstellungRepository;
    private final SachkontoRepository sachkontoRepository;
    private final EhegattengehaltKonfiguration ehegattengehalt;

    @PostMapping("/bank-abhebung")
    public ResponseEntity<?> bankAbhebung(
            @RequestBody BankAbhebungRequest req,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = belegZugriff.aufrufer(token, auth);
        if (caller == null || !belegZugriff.darfScannen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        // Bank-Abhebung ist KASSE_EINNAHME -> erhoeht den Saldo immer.
        // Daher KEIN KasseUnterdeckung-Catch noetig (Reviewer-Hinweis).
        try {
            Beleg b = kasseShortcutService.bankAbhebung(
                    req.betrag(), req.datum(), req.belegNr(), req.beschreibung(), caller);
            return ResponseEntity.ok(belegMapper.toDto(b));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/privateinlage")
    public ResponseEntity<?> privateinlage(
            @RequestBody EinfacheKasseRequest req,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = belegZugriff.aufrufer(token, auth);
        if (caller == null || !belegZugriff.darfScannen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            Beleg b = kasseShortcutService.privatEinlage(
                    req.betrag(), req.datum(), req.beschreibung(), caller);
            return ResponseEntity.ok(belegMapper.toDto(b));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/privatentnahme")
    public ResponseEntity<?> privatentnahme(
            @RequestBody EinfacheKasseRequest req,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = belegZugriff.aufrufer(token, auth);
        if (caller == null || !belegZugriff.darfScannen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            Beleg b = kasseShortcutService.privatEntnahme(
                    req.betrag(), req.datum(), req.beschreibung(), caller);
            return ResponseEntity.ok(belegMapper.toDto(b));
        } catch (KasseUnterdeckungException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(saldoFehler(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/saldo")
    public ResponseEntity<?> getSaldo(
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = belegZugriff.aufrufer(token, auth);
        if (caller == null || !belegZugriff.darfSehen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(Map.of(
                "saldo", kasseSaldoService.berechneAktuellenSaldo(),
                "mindestbestand", kasseSaldoService.getMindestbestand()));
    }

    @GetMapping("/einstellung")
    public ResponseEntity<?> getEinstellung(
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = belegZugriff.aufrufer(token, auth);
        if (caller == null || !belegZugriff.darfSehen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(kasseEinstellungRepository.findSingleton()
                .map(this::toEinstellungDto)
                .orElseGet(() -> new EinstellungResponse(
                        null, BigDecimal.ZERO, false, null, null, null, null, null,
                        null, null, 1, "1000", "1200", EhegattengehaltZahlweg.BAR)));
    }

    @PutMapping("/einstellung")
    public ResponseEntity<?> updateEinstellung(
            @RequestBody EinstellungRequest req,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = belegZugriff.aufrufer(token, auth);
        if (caller == null || !belegZugriff.darfScannen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            // V319-Migration legt die Singleton-Zeile beim DB-Start an.
            // Fail-fast, falls sie fehlt — sonst entstehen mehrere Konfig-Rows.
            KasseEinstellung k = kasseEinstellungRepository.findSingleton()
                    .orElseThrow(() -> new IllegalStateException(
                            "Kasse-Einstellung-Singleton fehlt — Migration V319 nicht ausgefuehrt?"));
            if (req.mindestbestand() != null) k.setMindestbestand(req.mindestbestand());
            ehegattengehalt.schalte(k, Boolean.TRUE.equals(req.ehegattengehaltAktiv()));
            ehegattengehalt.waehleZahlweg(k, req.ehegattengehaltZahlweg());
            k.setEhegattengehaltTag(req.ehegattengehaltTag());
            ehegattengehalt.waehlePerson(k, req.ehegattengehaltMitarbeiterId());
            if (req.privateinlageSachkontoId() != null) {
                k.setPrivateinlageSachkonto(sachkontoRepository.findById(req.privateinlageSachkontoId()).orElse(null));
            } else {
                k.setPrivateinlageSachkonto(null);
            }
            ehegattengehalt.pruefeBeimSpeichern(k);

            // Angaben fuer den Steuerberater (DATEV-Export, Entscheidung 6 des Orchestrators).
            if (req.wirtschaftsjahrBeginnMonat() != null) {
                if (req.wirtschaftsjahrBeginnMonat() < 1 || req.wirtschaftsjahrBeginnMonat() > 12) {
                    throw new IllegalArgumentException("Der Wirtschaftsjahr-Beginn muss ein Monat zwischen 1 und 12 sein");
                }
                k.setWirtschaftsjahrBeginnMonat(req.wirtschaftsjahrBeginnMonat());
            }
            validateDatevNummer(req.datevBeraternummer(), 7, "Die Beraternummer");
            validateDatevNummer(req.datevMandantennummer(), 5, "Die Mandantennummer");
            validateKontonummer(req.kassenkontoNummer(), "Das Kassenkonto");
            validateKontonummer(req.bankkontoNummer(), "Das Bankkonto");
            // Bestehende Dialoge senden die DATEV-Felder noch nicht mit.
            // Fehlende Angaben erhalten; ein expliziter Leerstring leert das Feld.
            if (req.datevBeraternummer() != null) k.setDatevBeraternummer(req.datevBeraternummer());
            if (req.datevMandantennummer() != null) k.setDatevMandantennummer(req.datevMandantennummer());
            if (req.kassenkontoNummer() != null) k.setKassenkontoNummer(req.kassenkontoNummer());
            if (req.bankkontoNummer() != null) k.setBankkontoNummer(req.bankkontoNummer());

            KasseEinstellung gespeichert = kasseEinstellungRepository.save(k);
            return ResponseEntity.ok(toEinstellungDto(gespeichert));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    private static void validateDatevNummer(String wert, int maxLaenge, String feldname) {
        if (wert != null && !wert.isEmpty() && (!wert.matches("\\d+") || wert.length() > maxLaenge)) {
            throw new IllegalArgumentException(feldname + " darf nur Ziffern enthalten und hoechstens " + maxLaenge + " Zeichen haben");
        }
    }

    private static void validateKontonummer(String wert, String feldname) {
        if (wert != null && !wert.isEmpty() && (!wert.matches("\\d+") || wert.length() > 8)) {
            throw new IllegalArgumentException(feldname + " darf nur Ziffern enthalten und hoechstens 8 Zeichen haben");
        }
    }

    private Map<String, Object> saldoFehler(KasseUnterdeckungException e) {
        return Map.of(
                "message", e.getMessage(),
                "projizierterSaldo", e.getProjizierterSaldo(),
                "mindestbestand", e.getMindestbestand());
    }

    private EinstellungResponse toEinstellungDto(KasseEinstellung k) {
        EhegattengehaltKonfiguration.Ansicht person = ehegattengehalt.ansicht(k);
        return new EinstellungResponse(
                k.getId(),
                k.getMindestbestand(),
                k.isEhegattengehaltAktiv(),
                person.betrag(),
                k.getEhegattengehaltTag(),
                person.mitarbeiterId(),
                person.name(),
                k.getPrivateinlageSachkonto() != null ? k.getPrivateinlageSachkonto().getId() : null,
                k.getDatevBeraternummer(),
                k.getDatevMandantennummer(),
                k.getWirtschaftsjahrBeginnMonat(),
                k.getKassenkontoNummer(),
                k.getBankkontoNummer(),
                k.getEhegattengehaltZahlweg());
    }

    // ===================== Request / Response DTOs =====================

    public record BankAbhebungRequest(BigDecimal betrag, LocalDate datum, String belegNr, String beschreibung) {}

    public record EinfacheKasseRequest(BigDecimal betrag, LocalDate datum, String beschreibung) {}

    /**
     * Den Betrag gibt es hier nicht: Er steht am Mitarbeiter (Lohnart).
     *
     * @param ehegattengehaltZahlweg BAR oder UEBERWEISUNG; nicht gesendet = unverändert
     */
    public record EinstellungRequest(
            BigDecimal mindestbestand,
            Boolean ehegattengehaltAktiv,
            Integer ehegattengehaltTag,
            Long ehegattengehaltMitarbeiterId,
            Long privateinlageSachkontoId,
            String datevBeraternummer,
            String datevMandantennummer,
            Integer wirtschaftsjahrBeginnMonat,
            String kassenkontoNummer,
            String bankkontoNummer,
            String ehegattengehaltZahlweg) {}

    /**
     * @param ehegattengehaltBetrag nur lesend: Monatslohn der gewaehlten Person im laufenden Monat,
     *                              sonst null
     */
    public record EinstellungResponse(
            Long id,
            BigDecimal mindestbestand,
            boolean ehegattengehaltAktiv,
            BigDecimal ehegattengehaltBetrag,
            Integer ehegattengehaltTag,
            Long ehegattengehaltMitarbeiterId,
            String ehegattengehaltMitarbeiterName,
            Long privateinlageSachkontoId,
            String datevBeraternummer,
            String datevMandantennummer,
            Integer wirtschaftsjahrBeginnMonat,
            String kassenkontoNummer,
            String bankkontoNummer,
            EhegattengehaltZahlweg ehegattengehaltZahlweg) {}
}
