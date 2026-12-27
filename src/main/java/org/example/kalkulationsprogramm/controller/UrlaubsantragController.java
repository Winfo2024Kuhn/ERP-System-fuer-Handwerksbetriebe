package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.dto.AntragDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.UrlaubsentscheidungDto;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@RestController
@RequiredArgsConstructor
public class UrlaubsantragController {

    /** Am PC stellt jeder seine eigenen Anträge über {@code /api/mein-urlaub}; alles für andere ist Sache der Admins. */
    static final String NUR_ADMIN = "Anträge genehmigen darf nur ein Admin.";

    private final UrlaubsantragService service;

    @PostMapping("/api/urlaub/antraege")
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<?> createAntrag(@RequestBody Map<String, Object> body) {
        try {
            Number requestedMitarbeiterId = (Number) body.get("mitarbeiterId");
            Long mitarbeiterId = MobilePrincipal.ownMitarbeiterId(
                    requestedMitarbeiterId == null ? null : requestedMitarbeiterId.longValue());
            if (mitarbeiterId == null) {
                return ResponseEntity.badRequest().body(Map.of("error", "Mitarbeiter fehlt."));
            }
            LocalDate von = LocalDate.parse((String) body.get("von"));
            LocalDate bis = LocalDate.parse((String) body.get("bis"));
            String bemerkung = (String) body.get("bemerkung");
            String typStr = (String) body.get("typ");
            Urlaubsantrag.Typ typ = typStr != null ? Urlaubsantrag.Typ.valueOf(typStr) : Urlaubsantrag.Typ.URLAUB;

            return ResponseEntity.ok(service.createAntrag(mitarbeiterId, von, bis, bemerkung, typ));
        } catch (IllegalStateException | UngueltigeEingabeException e) {
            // Überschneidung, zu wenig Resturlaub oder unmöglicher Zeitraum; die Handy-App liest „error“
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Anträge aller Mitarbeiter, seitenweise je Stand. */
    @GetMapping("/api/urlaub/antraege/seite")
    @NurAdminAmPc(NUR_ADMIN)
    public Seite<AntragDto> antraege(@RequestParam Urlaubsantrag.Status status, @RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse) {
        return service.antraege(status, seite, groesse);
    }

    /** Nur noch für ältere Stände der Handy-App: die eigenen Anträge. Am PC gibt es {@link #antraege}. */
    @GetMapping("/api/urlaub/antraege")
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<List<Urlaubsantrag>> getAntraege(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long mitarbeiterId,
            @RequestParam(required = false) Integer jahr) {
        if (MobilePrincipal.current() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Diese Liste gibt es nur in der Handy-App.");
        }
        Long eigeneId = MobilePrincipal.ownMitarbeiterId(mitarbeiterId);
        if (jahr != null) {
            return ResponseEntity.ok(service.getAntraegeByMitarbeiterAndYear(eigeneId, jahr));
        }
        if (status != null) {
            try {
                return ResponseEntity.ok(service.getAntraegeByMitarbeiterAndStatus(eigeneId, Urlaubsantrag.Status.valueOf(status)));
            } catch (IllegalArgumentException e) {
                // Ungültiger Status, alle zurückgeben
            }
        }
        return ResponseEntity.ok(service.getAntraegeByMitarbeiter(eigeneId));
    }

    /**
     * @param urlaubZurueck nur nötig, wenn bei einer Krankheit Urlaubstage im Zeitraum liegen (sonst 400): {@code true} =
     *                      Attest liegt vor, sie werden Krankheitstage; {@code false} = der Urlaub bleibt
     */
    @PutMapping("/api/urlaub/antraege/{id}/approve")
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<Urlaubsantrag> approveAntrag(@PathVariable Long id, @RequestParam(required = false) Boolean urlaubZurueck) {
        return ResponseEntity.ok(mitKlartextFehlern(() -> service.approveAntrag(id, urlaubZurueck)));
    }

    @PutMapping("/api/urlaub/antraege/{id}/reject")
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<Urlaubsantrag> rejectAntrag(@PathVariable Long id) {
        return ResponseEntity.ok(mitKlartextFehlern(() -> service.rejectAntrag(id)));
    }

    /**
     * Storno: Am PC nimmt ein Admin offene und genehmigte Anträge zurück. Mit
     * Handy-Token darf ein Mitarbeiter nur seinen eigenen, noch offenen Antrag
     * zurückziehen – das nutzen nur noch ältere Stände der App, die neue geht über
     * {@code POST /api/mein-urlaub/antraege/{id}/zurueckziehen}.
     */
    @PutMapping("/api/urlaub/antraege/{id}/storno")
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<Urlaubsantrag> stornoAntrag(@PathVariable Long id) {
        MobilePrincipal mobile = MobilePrincipal.current();
        return ResponseEntity.ok(mitKlartextFehlern(() -> mobile != null
                ? service.ziehEigenenAntragZurueck(id, mobile.mitarbeiterId())
                : service.stornoAntrag(id)));
    }

    /** Entscheidungen (genehmigt, abgelehnt, vom Büro storniert, über das Zurückziehen), die der Mitarbeiter noch nicht als gelesen markiert hat – für die Glocke der Handy-App. */
    @GetMapping("/api/urlaub/antraege/neue-entscheidungen")
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<List<UrlaubsentscheidungDto>> neueEntscheidungen(@RequestParam Long mitarbeiterId) {
        return ResponseEntity.ok(service.neueEntscheidungen(MobilePrincipal.ownMitarbeiterId(mitarbeiterId)));
    }

    /** „Gelesen" an einer einzelnen Nachricht in der Glocke der Handy-App. */
    @PutMapping("/api/urlaub/antraege/{id}/entscheidung-gesehen")
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<Void> entscheidungGesehen(@PathVariable Long id) {
        MobilePrincipal mobile = MobilePrincipal.current();
        mitKlartextFehlern(() -> {
            if (mobile != null) {
                service.eigeneEntscheidungGesehen(id, mobile.mitarbeiterId());
            } else {
                service.entscheidungGesehenImBuero(id);
            }
            return null;
        });
        return ResponseEntity.noContent().build();
    }

    /**
     * Übersetzt die Fachfehler des Services in Antworten mit Klartext
     * ({@code ApiError.message} über den RestExceptionHandler): nicht gefunden → 404,
     * Regelverstoß → 400. 403/409 wirft der Service bereits selbst.
     */
    private static <T> T mitKlartextFehlern(Supplier<T> aktion) {
        try {
            return aktion.get();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Antrag nicht gefunden.");
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    /**
     * Gibt die verbleibenden Urlaubstage eines Mitarbeiters für ein Jahr zurück –
     * dazu, wie viel davon aus dem Vorjahr stammt und wann das verfällt.
     * Optional {@code stichtag} (ISO-Datum, z. B. erster Tag eines Antrags): Stand
     * an diesem Tag – nach dem Verfallstag ohne den Vorjahresrest.
     */
    @GetMapping("/api/urlaub/resturlaub")
    public ResponseEntity<?> getResturlaub(
            @RequestParam Long mitarbeiterId,
            @RequestParam(required = false) Integer jahr,
            @RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            LocalDate stichtag) {
        mitarbeiterId = MobilePrincipal.ownMitarbeiterId(mitarbeiterId);
        int targetJahr = (jahr != null) ? jahr : java.time.LocalDate.now().getYear();
        if (targetJahr < 2000 || targetJahr > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte ein gültiges Jahr angeben.");
        }
        try {
            Urlaubskonto konto = service.getUrlaubskonto(mitarbeiterId, targetJahr, stichtag);
            // verfallsdatum fehlt bei „Resturlaub verfällt nicht“ – Map.of verträgt kein null.
            Map<String, Object> antwort = new LinkedHashMap<>();
            antwort.put("verbleibend", konto.verbleibend());
            antwort.put("jahr", targetJahr);
            antwort.put("uebertragVorjahr", konto.uebertrag());
            antwort.put("ausVorjahrOffen", konto.ausVorjahrOffen());
            antwort.put("verfallen", konto.verfallen());
            antwort.put("verfallsdatum", konto.verfallsdatum() != null ? konto.verfallsdatum().toString() : null);
            return ResponseEntity.ok(antwort);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Schätzung für den Urlaubsantrag (Handy-App): wie viele Urlaubstage der Zeitraum
     * wirklich kostet (ohne Feiertage und Tage ohne Soll) und ob der Resturlaub reicht.
     * Am Handy gilt immer der eigene Mitarbeiter.
     */
    @GetMapping("/api/urlaub/vorschau")
    public ResponseEntity<?> getVorschau(
            @RequestParam Long mitarbeiterId,
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate bis) {
        Long eigeneId = MobilePrincipal.ownMitarbeiterId(mitarbeiterId);
        try {
            UrlaubsantragService.UrlaubsVorschau vorschau = service.vorschau(eigeneId, von, bis);
            Map<String, Object> antwort = new LinkedHashMap<>();
            antwort.put("arbeitstage", vorschau.arbeitstage());
            antwort.put("verbleibend", vorschau.verbleibend());
            antwort.put("reicht", vorschau.reicht());
            return ResponseEntity.ok(antwort);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    /**
     * Liefert einen Hinweis, wenn der angefragte Urlaubszeitraum in eine
     * laufende Krankmeldung fällt. Reine Warnung fürs Büro, keine Sperre —
     * der Antrag selbst (POST /api/urlaub/antraege, auch von der Handy-App
     * genutzt) bleibt davon unberührt.
     *
     * <p>Die Antwort verrät Existenz und Beginndatum einer Langzeitkrankmeldung
     * und ist deshalb wie die Meldungen selbst nur für Admins. MobileApiPolicy gibt
     * diesen Büro-Endpunkt auch mit gültigem Mitarbeiter-Token nicht frei.
     */
    @GetMapping("/api/langzeitkrankmeldungen/urlaubs-hinweise")
    @NurAdminAmPc(LangzeitkrankmeldungController.NUR_ADMIN)
    public ResponseEntity<Map<String, List<String>>> getHinweise(
            @RequestParam Long mitarbeiterId,
            @RequestParam LocalDate von,
            @RequestParam LocalDate bis) {
        return ResponseEntity.ok(Map.of("warnungen", service.pruefeHinweise(mitarbeiterId, von, bis)));
    }

    /**
     * Gibt alle verfügbaren Abwesenheitstypen zurück.
     */
    @GetMapping("/api/urlaub/typen")
    public ResponseEntity<List<Map<String, String>>> getAbwesenheitsTypen() {
        List<Map<String, String>> typen = List.of(
                Map.of("value", "URLAUB", "label", "Urlaub"),
                Map.of("value", "KRANKHEIT", "label", "Krankheit"),
                Map.of("value", "FORTBILDUNG", "label", "Fortbildung"),
                Map.of("value", "ZEITAUSGLEICH", "label", "Zeitausgleich"));
        return ResponseEntity.ok(typen);
    }
}
