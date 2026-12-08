package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.KassenbuchungService;
import org.example.kalkulationsprogramm.service.KasseUnterdeckungException;
import org.example.kalkulationsprogramm.service.MwstRechnerService;
import org.example.kalkulationsprogramm.service.beleg.BelegKassenbuch;
import org.example.kalkulationsprogramm.service.beleg.BelegSteuerberaterExport;
import org.example.kalkulationsprogramm.service.beleg.BelegUmbuchung;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Buchhaltung rund um Belege: Kassenbuch, Beleg-Liste für den Steuerberater, MwSt-Rechner und belegfreie Umbuchung.
 * Gleiche Pfade unter {@code /api/buchhaltung} wie die Einzelbelege in {@link BelegController}, gleiche Rechte über
 * {@link BelegZugriff} (403 mit Meldung) und dieselben Fehlerbodys ({@link BelegFehlerAntworten}).
 */
@Slf4j
@RestController
@RequestMapping("/api/buchhaltung")
@RequiredArgsConstructor
public class BelegBuchhaltungController {

    /** Kassenbewegungen nehmen bei der Umbuchung denselben Weg wie die Kassen-Kacheln. */
    private static final Set<String> KASSEN_KATEGORIEN =
            Set.of("KASSE_EINNAHME", "KASSE_AUSGABE", "PRIVATEINLAGE", "PRIVATENTNAHME");

    private final BelegZugriff zugriff;
    private final BelegMapper mapper;
    private final BelegKassenbuch kassenbuch;
    private final BelegSteuerberaterExport steuerberaterExport;
    private final BelegUmbuchung umbuchung;
    private final KassenbuchungService kassenbuchungService;
    private final MwstRechnerService mwstRechnerService;

    // ===================== MwSt-Rechner =====================

    /**
     * Aus zwei von Netto, Brutto und Satz rechnet der Server den dritten Wert und die Steuer. Ändert nichts in der
     * Datenbank; Anmeldung trotzdem Pflicht, damit der Endpunkt kein offener Rechenknecht ist.
     */
    @PostMapping("/mwst-rechner")
    public ResponseEntity<BelegDto.MwstRechnerResponse> mwstRechner(
            @RequestBody(required = false) BelegDto.MwstRechnerRequest req,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        zugriff.mitLeserecht(token, auth);
        if (req == null) {
            throw BelegFehlerAntworten.ungueltig("Request-Body fehlt");
        }
        MwstRechnerService.MwstErgebnis e = BelegFehlerAntworten.alsEingabefehler(() -> mwstRechnerService.berechne(
                req.getNetto(), req.getBrutto(), req.getSatzProzent()));
        return ResponseEntity.ok(BelegDto.MwstRechnerResponse.builder()
                .netto(e.getNetto())
                .brutto(e.getBrutto())
                .satzProzent(e.getSatzProzent())
                .mwstBetrag(e.getMwstBetrag())
                .build());
    }

    @PostMapping("/mobile/mwst-rechner")
    public ResponseEntity<BelegDto.MwstRechnerResponse> mwstRechnerMobile(
            @RequestBody(required = false) BelegDto.MwstRechnerRequest req,
            @RequestParam(value = "token", required = false) String token) {
        return mwstRechner(req, token, null);
    }

    // ===================== Umbuchung (nur PC) =====================

    /**
     * Belegfreie Buchung (Privatentnahme, Privateinlage, Kasse → Bank). Kassenbewegungen laufen über
     * {@link KassenbuchungService}, Bank und Kreditkarte über {@link BelegUmbuchung}. Kein Handy-Spiegel: Umbuchungen
     * erfasst der Buchhalter am PC. Unerwartete Fehler → 500 „Anlegen fehlgeschlagen“.
     */
    @PostMapping("/umbuchungen")
    public ResponseEntity<BelegDto.Response> createUmbuchung(
            @RequestBody BelegDto.UmbuchungCreateRequest req,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = zugriff.mitSchreibrecht(token, auth);
        try {
            boolean kassenbewegung = req != null && req.getBelegKategorie() != null
                    && KASSEN_KATEGORIEN.contains(req.getBelegKategorie());
            Beleg b = kassenbewegung
                    ? kassenbuchungService.bucheUmbuchung(req, caller)
                    : umbuchung.anlegen(req, caller);
            return ResponseEntity.ok(mapper.toDto(b));
        } catch (IllegalArgumentException e) {
            throw BelegFehlerAntworten.ungueltig(e.getMessage());
        } catch (KassenbuchGesperrtException | KasseUnterdeckungException e) {
            throw e; // 409 mit Meldung
        } catch (RuntimeException e) {
            log.error("Umbuchung anlegen fehlgeschlagen", e);
            throw new BelegFehlerAntworten.Fehler(HttpStatus.INTERNAL_SERVER_ERROR, "Anlegen fehlgeschlagen");
        }
    }

    // ===================== Steuerberater-Beleg-Export (#58) =====================

    /**
     * Geprüfte Bar-Belege im Zeitraum, eine Zeile pro Beleg (bei TEILWEISE nur der Firmen-Anteil). Das Frontend baut
     * daraus die Tabelle im Steuerberater-Dialog. Ein Tippfehler im Datum gibt 400 statt still den ganzen Bestand.
     */
    @GetMapping("/steuerberater-export")
    public ResponseEntity<List<BelegDto.SteuerberaterExportEntry>> steuerberaterExport(
            @RequestParam(value = "von", required = false) String von,
            @RequestParam(value = "bis", required = false) String bis,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        zugriff.mitLeserecht(token, auth);
        if (von != null && !von.isBlank() && parseDate(von) == null) {
            throw BelegFehlerAntworten.ungueltig("'von' ist kein gueltiges Datum (YYYY-MM-DD)");
        }
        if (bis != null && !bis.isBlank() && parseDate(bis) == null) {
            throw BelegFehlerAntworten.ungueltig("'bis' ist kein gueltiges Datum (YYYY-MM-DD)");
        }
        LocalDate vonDate = parseDate(von);
        LocalDate bisDate = parseDate(bis);
        if (vonDate != null && bisDate != null && bisDate.isBefore(vonDate)) {
            throw BelegFehlerAntworten.ungueltig("'bis' liegt vor 'von'");
        }
        return ResponseEntity.ok(steuerberaterExport.eintraege(vonDate, bisDate));
    }

    // ===================== Kassenbuch =====================

    /** Ungültige Datumsangaben zählen als „ohne Grenze“. */
    @GetMapping("/kassenbuch")
    public ResponseEntity<BelegDto.KassenbuchResponse> kassenbuch(
            @RequestParam(value = "von", required = false) String von,
            @RequestParam(value = "bis", required = false) String bis,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        zugriff.mitLeserecht(token, auth);
        return ResponseEntity.ok(kassenbuch.kassenbuch(parseDate(von), parseDate(bis)));
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (Exception e) {
            return null;
        }
    }
}
