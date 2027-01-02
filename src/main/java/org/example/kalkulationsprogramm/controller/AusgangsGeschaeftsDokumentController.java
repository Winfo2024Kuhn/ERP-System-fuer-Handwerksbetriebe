package org.example.kalkulationsprogramm.controller;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.FreigabeQuellTyp;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto;
import org.example.kalkulationsprogramm.dto.Freigabe.AbzuloesendeFreigabeDto;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAuditDto;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabeStatusKurzDto;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.example.kalkulationsprogramm.service.GebuchtesDokument;
import org.example.kalkulationsprogramm.service.FreigabeAbloesungService;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.dokumentstand.DokumentStandService;
import org.example.kalkulationsprogramm.service.dokumentstand.WiederherstellungsZaehlerPruefung;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/**
 * REST Controller für Ausgangs-Geschäftsdokumente.
 * Unterstützt: Erstellen, Aktualisieren, Buchen, Löschen, Verlauf.
 *
 * <p>Der Bearbeiter im GoBD-Audit (Erstellen, Buchen, Versand, Storno, Löschen)
 * kommt immer aus der Anmeldung ({@link FrontendUserPrincipal#idAus}), nie vom
 * Client — sonst könnte jeder einen fremden Namen ins Protokoll schreiben.
 * Die IP-Adresse liefert aus demselben Grund der {@code ClientIpResolver} (über
 * {@link AusgangsDokumentAnfrageHilfe}). Storno und „Neue Rechnung aus Storno“ liegen im
 * {@link AusgangsDokumentStornoController}, die PDF-Ablage im
 * {@link AusgangsDokumentPdfController}.</p>
 */
@RestController
@RequestMapping("/api/ausgangs-dokumente")
@RequiredArgsConstructor
public class AusgangsGeschaeftsDokumentController {

    private static final Logger log = LoggerFactory.getLogger(AusgangsGeschaeftsDokumentController.class);

    private final AusgangsGeschaeftsDokumentService service;
    private final DokumentFreigabeService dokumentFreigabeService;
    private final FreigabeAbloesungService freigabeAbloesungService;
    private final AusgangsGeschaeftsDokumentAuditService auditService;
    private final DatensatzLockService dokumentLockService;
    private final DokumentStandService standService;
    private final WiederherstellungsZaehlerPruefung zaehlerPruefung;
    private final AusgangsDokumentAnfrageHilfe hilfe;

    /**
     * Liefert pro AusgangsGeschaeftsDokument-ID die jüngste relevante digitale Freigabe.
     * Wird vom Frontend genutzt, um Status-Badges (z.B. "Angenommen") direkt an Dokument-
     * Karten zu hängen.
     */
    @GetMapping("/freigabe-status")
    public ResponseEntity<Map<Long, FreigabeStatusKurzDto>> freigabeStatus(@RequestParam("ids") List<Long> ids) {
        var byDokumentId = dokumentFreigabeService.findJuengsteProQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, ids);
        Map<Long, FreigabeStatusKurzDto> result = new HashMap<>();
        byDokumentId.forEach((dokumentId, freigabe) -> result.put(dokumentId, FreigabeStatusKurzDto.builder()
                .status(freigabe.getStatus().name())
                .dokumentArt(freigabe.getDokumentArt())
                .dokumentNummer(freigabe.getDokumentNummer())
                .akzeptiertAm(freigabe.getAkzeptiertAm())
                .ablaufDatum(freigabe.getAblaufDatum())
                .erstelltAm(freigabe.getErstelltAm())
                .build()));
        return ResponseEntity.ok(result);
    }

    /**
     * Liefert den vollständigen Audit-Trail einer akzeptierten Freigabe (E-Mail, IP,
     * Zeitstempel, Hash). Wird im Frontend on-demand beim Klick auf den
     * „Angenommen"-Badge und im Verlauf geladen — bewusst nicht in der Listen-API, damit personen-
     * bezogene Daten (IP, User-Agent) nicht ungefragt mit jeder Übersicht ausgeliefert werden.
     */
    @GetMapping("/{id}/freigabe-audit")
    public ResponseEntity<FreigabeAuditDto> freigabeAudit(@PathVariable Long id) {
        return dokumentFreigabeService
                .findAuditFuerAusgangsDokument(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Offene Online-Links, die beim Versand dieses Angebots ungültig werden: ältere Links
     * desselben Angebots und Links anderer Angebote im selben Projekt bzw. derselben Anfrage. Der Editor fragt damit vor dem Versand nach;
     * zurückgezogen werden sie erst beim tatsächlichen Senden ({@code /api/emails/send}).
     */
    @GetMapping("/{id}/abzuloesende-freigaben")
    public ResponseEntity<List<AbzuloesendeFreigabeDto>> abzuloesendeFreigaben(@PathVariable Long id) {
        return ResponseEntity.ok(freigabeAbloesungService.findeAbzuloesendeFreigaben(id));
    }

    /**
     * Einzelnes Dokument abrufen.
     */
    @GetMapping("/{id}")
    public ResponseEntity<AusgangsGeschaeftsDokumentResponseDto> getById(@PathVariable Long id) {
        AusgangsGeschaeftsDokumentResponseDto dto = service.findById(id);
        if (dto == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(dto);
    }

    /**
     * Alle Dokumente für ein Projekt abrufen.
     */
    @GetMapping("/projekt/{projektId}")
    public ResponseEntity<List<AusgangsGeschaeftsDokumentResponseDto>> getByProjekt(@PathVariable Long projektId) {
        return ResponseEntity.ok(service.findByProjekt(projektId));
    }

    /**
     * Alle Dokumente für ein Anfrage abrufen.
     */
    @GetMapping("/anfrage/{anfrageId}")
    public ResponseEntity<List<AusgangsGeschaeftsDokumentResponseDto>> getByAnfrage(@PathVariable Long anfrageId) {
        return ResponseEntity.ok(service.findByAnfrage(anfrageId));
    }

    /**
     * Zuletzt geänderte, vom User bearbeitete Rechnungsanschrift des Projekts.
     * Der Dokument-Editor zeigt sie beim Erstellen eines neuen Dokuments an,
     * damit vor dem ersten Speichern keine veraltete Kundenadresse zu sehen ist.
     * Wert ist {@code null}, wenn kein Dokument eine bearbeitete Anschrift hat.
     */
    @GetMapping("/projekt/{projektId}/geerbte-rechnungsadresse")
    public ResponseEntity<Map<String, String>> getGeerbteRechnungsadresseByProjekt(@PathVariable Long projektId) {
        String adresse = service.findGeerbteRechnungsadresse(projektId, null);
        return ResponseEntity.ok(Collections.singletonMap("rechnungsadresseOverride", adresse));
    }

    /**
     * Pendant zu {@link #getGeerbteRechnungsadresseByProjekt} für Anfragen;
     * berücksichtigt auch das ggf. mit der Anfrage verknüpfte Projekt.
     */
    @GetMapping("/anfrage/{anfrageId}/geerbte-rechnungsadresse")
    public ResponseEntity<Map<String, String>> getGeerbteRechnungsadresseByAnfrage(@PathVariable Long anfrageId) {
        String adresse = service.findGeerbteRechnungsadresseFuerAnfrage(anfrageId);
        return ResponseEntity.ok(Collections.singletonMap("rechnungsadresseOverride", adresse));
    }

    /**
     * Neues Dokument erstellen.
     *
     * Vergibt zusaetzlich direkt das Soft-Lock fuer den erstellenden User —
     * sonst scheitert das unmittelbar folgende PUT mit 409, weil der
     * Page-Level-Lock-Hook die neu generierte ID erst nach einem Reload sieht.
     */
    @PostMapping
    public ResponseEntity<?> create(
            @RequestBody AusgangsGeschaeftsDokumentErstellenDto dto,
            Authentication authentication,
            HttpServletRequest request) {
        AusgangsGeschaeftsDokument created;
        try {
            // Ersteller kommt aus der Anmeldung, nie aus dem Request (GoBD-Audit).
            created = service.erstellen(dto, FrontendUserPrincipal.idAus(authentication), hilfe.clientIp(request));
        } catch (ResponseStatusException e) {
            // Fachliche Meldung mit Status (z. B. Gutschrift-Regeln): als JSON {message} über den RestExceptionHandler.
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
        hilfe.sperreFuerErsteller(created.getId(), authentication);
        return ResponseEntity.ok(service.findById(created.getId()));
    }

    /**
     * Dokument aktualisieren (nur wenn nicht gebucht).
     * Speichern setzt voraus, dass der Caller das Soft-Lock haelt — sonst
     * 409 Conflict, damit ein zweiter offener Tab nicht ueber die Aenderungen
     * eines anderen Users drueberschreibt.
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> update(
            @PathVariable Long id,
            @RequestBody AusgangsGeschaeftsDokumentUpdateDto dto,
            Authentication authentication,
            HttpServletRequest request) {
        FrontendUserPrincipal principal = FrontendUserPrincipal.aus(authentication);
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!dokumentLockService.isHeldBy(SperrbarerTyp.AUSGANG, id, principal.getId())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body("Dokument wird gerade von einem anderen Benutzer bearbeitet.");
        }
        // Wurde das Dokument inzwischen auf einen älteren Stand zurückgesetzt, darf ein veralteter Editor
        // es nicht überschreiben (409 als JSON über den RestExceptionHandler).
        zaehlerPruefung.pruefe(id, dto.getWiederherstellungsZaehler());
        try {
            AusgangsGeschaeftsDokument updated = service.aktualisieren(id, dto, principal.getId(),
                    hilfe.clientIp(request));
            bearbeitungVormerken(id, principal.getId());
            return ResponseEntity.ok(service.findById(updated.getId()));
        } catch (ObjectOptimisticLockingFailureException e) {
            // Versionskonflikt: NICHT hier abfangen, sondern an den globalen
            // RestExceptionHandler durchreichen -- der macht daraus sauber 409
            // mit der Handwerker-Meldung statt 400 wie ein gewoehnlicher Fehler.
            throw e;
        } catch (ResponseStatusException e) {
            // Fachliche Meldung mit Status (z. B. Gutschrift-Regeln): als JSON {message} über den RestExceptionHandler.
            throw e;
        } catch (RuntimeException e) {
            log.error("Fehler beim Aktualisieren von Dokument {}: {}", id, e.getMessage(), e);
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Dokument buchen (sperrt für Bearbeitung).
     * Wird normalerweise beim PDF-Export aufgerufen.
     */
    @PostMapping("/{id}/buchen")
    public ResponseEntity<?> buchen(@PathVariable Long id,
                                    Authentication authentication,
                                    HttpServletRequest request) {
        try {
            return ResponseEntity.ok(mitHinweis(service.buchen(
                    id, FrontendUserPrincipal.idAus(authentication), hilfe.clientIp(request))));
        } catch (ObjectOptimisticLockingFailureException e) {
            // Versionskonflikt: NICHT hier abfangen, sondern an den globalen
            // RestExceptionHandler durchreichen -- der macht daraus sauber 409
            // mit der Handwerker-Meldung statt 400 wie ein gewoehnlicher Fehler.
            throw e;
        } catch (ResponseStatusException e) {
            // Fachliche Meldung mit Status (z. B. Gutschrift-Regeln): als JSON {message} über den RestExceptionHandler.
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Dokument nach E-Mail-Versand buchen (GoBD-konform).
     * Setzt Versanddatum und sperrt das Dokument.
     */
    @PostMapping("/{id}/email-versendet")
    public ResponseEntity<?> emailVersendet(@PathVariable Long id,
                                            Authentication authentication,
                                            HttpServletRequest request) {
        try {
            return ResponseEntity.ok(mitHinweis(service.buchenNachEmailVersand(
                    id, FrontendUserPrincipal.idAus(authentication), hilfe.clientIp(request))));
        } catch (ObjectOptimisticLockingFailureException e) {
            // Versionskonflikt: NICHT hier abfangen, sondern an den globalen
            // RestExceptionHandler durchreichen -- der macht daraus sauber 409
            // mit der Handwerker-Meldung statt 400 wie ein gewoehnlicher Fehler.
            throw e;
        } catch (ResponseStatusException e) {
            // Fachliche Meldung mit Status (z. B. Gutschrift-Regeln): als JSON {message} über den RestExceptionHandler.
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    private AusgangsGeschaeftsDokumentResponseDto mitHinweis(GebuchtesDokument gebucht) {
        AusgangsGeschaeftsDokumentResponseDto antwort = service.findById(gebucht.dokument().getId());
        if (antwort != null) {
            antwort.setHinweis(gebucht.hinweis());
        }
        return antwort;
    }

    /**
     * Kein Stand beim Speichern – nur vormerken, wer seit dem letzten Export bearbeitet hat. Das
     * Speichern ist hier schon erfolgreich; ein Fehler beim Vormerken (z. B. doppelte Zeile bei zwei
     * gleichzeitigen Speichervorgängen) darf es nie zu 400 machen.
     */
    private void bearbeitungVormerken(Long id, Long benutzerId) {
        try {
            standService.merkeBearbeitung(id, benutzerId);
        } catch (RuntimeException e) {
            log.warn("Bearbeiter für Dokument {} nicht vorgemerkt: {}", id, e.getClass().getSimpleName());
        }
    }

    /**
     * Dokument löschen.
     * Nur Entwürfe (nicht gebucht, versandt, digital angenommen oder storniert) dürfen mit
     * einer Begründung gelöscht werden.
     * Schreibt vor dem Hard-Delete einen GoBD-konformen Audit-Eintrag.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id,
                                    @RequestParam String begruendung,
                                    Authentication authentication,
                                    HttpServletRequest request) {
        try {
            AusgangsGeschaeftsDokumentResponseDto dto = service.findById(id);
            if (dto == null) {
                return ResponseEntity.notFound().build();
            }

            String ip = hilfe.clientIp(request);
            service.loeschen(id, begruendung, FrontendUserPrincipal.idAus(authentication), ip);
            return ResponseEntity.ok().build();
        } catch (ObjectOptimisticLockingFailureException e) {
            // Versionskonflikt: NICHT hier abfangen, sondern an den globalen
            // RestExceptionHandler durchreichen -- der macht daraus sauber 409
            // mit der Handwerker-Meldung statt 400 wie ein gewoehnlicher Fehler.
            throw e;
        } catch (ResponseStatusException e) {
            // Fachliche Meldung mit Status (z. B. Gutschrift-Regeln): als JSON {message} über den RestExceptionHandler.
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * Audit-Historie eines Dokuments für die Steuerprüfung.
     * Liefert alle Aktionen (Erstellt, Geändert, Gebucht, Versendet, Storniert, Gelöscht)
     * mit Bearbeiter, Zeitstempel und Begründung.
     */
    @GetMapping("/{id}/historie")
    public ResponseEntity<List<Map<String, Object>>> historie(@PathVariable Long id) {
        return ResponseEntity.ok(auditService.getHistorie(id));
    }

    /**
     * Audit-Historie eines Dokuments anhand der Dokumentnummer.
     * Funktioniert auch für hard-deleted Dokumente — wichtig wenn ein Prüfer
     * eine Lücke im Nummernkreis aufdeckt.
     */
    @GetMapping("/historie/nummer/{dokumentNummer}")
    public ResponseEntity<List<Map<String, Object>>> historieByNummer(
            @PathVariable String dokumentNummer) {
        return ResponseEntity.ok(auditService.getHistorieByNummer(dokumentNummer));
    }

    // --- Kunden-Gutschrift ---

    /**
     * Rahmen für „Gutschrift erstellen“: Rechnungsbetrag, schon gutgeschrieben und was
     * höchstens noch geht (Issue #223).
     */
    @GetMapping("/{id}/gutschrift-rahmen")
    public ResponseEntity<AusgangsGeschaeftsDokumentService.GutschriftRahmenDto> getGutschriftRahmen(
            @PathVariable Long id) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Die Rechnung wurde nicht gefunden.");
        }
        return ResponseEntity.ok(service.gutschriftRahmen(id));
    }

    // --- Abrechnungsverlauf ---

    /**
     * Abrechnungsverlauf für ein Basisdokument abrufen.
     * Zeigt alle bereits erstellten Rechnungen und den verbleibenden Restbetrag.
     */
    @GetMapping("/{id}/abrechnungsverlauf")
    public ResponseEntity<?> getAbrechnungsverlauf(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(service.getAbrechnungsverlauf(id));
        } catch (ResponseStatusException e) {
            // Fachliche Meldung mit Status (z. B. Gutschrift-Regeln): als JSON {message} über den RestExceptionHandler.
            throw e;
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
