package org.example.kalkulationsprogramm.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.service.skonto.SkontoAnlass;
import org.example.kalkulationsprogramm.service.skonto.SkontoTexte;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAkzeptierenRequest;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAkzeptiertResponse;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAnsichtDto;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabeCodeVersendetResponse;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.example.kalkulationsprogramm.service.FreigabeErklaerung;
import org.example.kalkulationsprogramm.service.FreigabeCodeAnforderungException;
import org.example.kalkulationsprogramm.service.FreigabeCodeException;
import org.example.kalkulationsprogramm.service.FreigabeCodeService;
import org.springframework.core.io.Resource;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Server-zu-Server-Schnittstelle, die das Astro-Frontend (auf bauschlosserei-kuhn.de)
 * über Tailscale (oder optional Cloudflare) anspricht. Liegt unter /api/internal/** und wird
 * vom {@link org.example.kalkulationsprogramm.config.WebsiteInternalApiKeyFilter} (Header
 * {@code X-ERP-Website-Key}) bzw. dem Cloudflare-Access-JWT abgesichert – Spring-Auth ist
 * hier bewusst aus.
 */
@RestController
@RequestMapping("/api/internal/freigabe")
@RequiredArgsConstructor
@Slf4j
public class FreigabeInternalController
{
    private final DokumentFreigabeService freigabeService;
    private final FreigabeCodeService freigabeCodeService;
    private final DateiSpeicherService dateiSpeicherService;

    /**
     * Wird beim Aufruf der Astro-Seite /freigabe/[uuid] aufgerufen, um die anzuzeigenden
     * Daten zu holen. Liefert immer ein DTO – der Status (PENDING / ACCEPTED / EXPIRED /
     * REVOKED) entscheidet, was Astro dem Kunden zeigt.
     */
    @GetMapping("/{uuid}")
    public ResponseEntity<FreigabeAnsichtDto> hole(@PathVariable String uuid)
    {
        Optional<DokumentFreigabe> opt = freigabeService.findByUuidUndAktualisiereStatus(uuid);
        if (opt.isEmpty())
        {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(toDto(opt.get()));
    }

    /**
     * Streamt die zur Freigabe gehörige PDF, damit Astro sie unter eigener Domain
     * an den Kunden weiterreichen kann. Funktioniert nur für noch nicht abgelaufene
     * Freigaben.
     */
    @GetMapping("/{uuid}/pdf")
    public ResponseEntity<Resource> ladeDokumentPdf(@PathVariable String uuid)
    {
        Optional<DokumentFreigabe> opt = freigabeService.findByUuidUndAktualisiereStatus(uuid);
        if (opt.isEmpty())
        {
            return ResponseEntity.notFound().build();
        }
        DokumentFreigabe freigabe = opt.get();
        if (freigabe.getStatus() == FreigabeStatus.EXPIRED || freigabe.getStatus() == FreigabeStatus.REVOKED)
        {
            return ResponseEntity.status(410).build(); // 410 Gone
        }
        if (freigabe.getDokumentDatei() == null || freigabe.getDokumentDatei().isBlank())
        {
            return ResponseEntity.notFound().build();
        }
        try
        {
            Resource resource = dateiSpeicherService.ladeDokumentAlsResource(freigabe.getDokumentDatei());
            String anzeigeName = "%s_%s.pdf".formatted(
                    freigabe.getDokumentArt() == null ? "Dokument" : freigabe.getDokumentArt().replaceAll("\\s+", ""),
                    freigabe.getDokumentNummer() == null ? freigabe.getUuid() : freigabe.getDokumentNummer());
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + anzeigeName + "\"")
                    .body(resource);
        }
        catch (Exception e)
        {
            log.warn("PDF zur Freigabe {} nicht ladbar: {}", uuid, e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * Nimmt einer abgelaufenen oder zurückgezogenen Freigabe ihre PDF weg (die Datei bleibt
     * im ERP). Wird von der Internetseite aufgerufen, wenn der Freigabe-Link abgelaufen ist.
     * Bei offenen und angenommenen Freigaben kommt 409 und nichts ändert sich.
     */
    @DeleteMapping("/{uuid}/pdf")
    public ResponseEntity<Void> loeschePdf(@PathVariable String uuid)
    {
        return switch (freigabeService.entfernePdfAusFreigabe(uuid))
        {
            case ENTFERNT -> ResponseEntity.noContent().build();
            case UNBEKANNT -> ResponseEntity.notFound().build();
            case NOCH_GUELTIG -> ResponseEntity.status(409).build();
        };
    }

    /**
     * Schickt dem Kunden einen 6-stelligen Bestätigungscode an die Adresse, an die das
     * Dokument ging. Die Website ruft das beim Klick auf "Freigeben" auf; ohne diesen
     * Code nimmt {@link #akzeptiere} nichts an.
     */
    @PostMapping("/{uuid}/code")
    public ResponseEntity<?> fordereCodeAn(@PathVariable String uuid)
    {
        try
        {
            FreigabeCodeService.CodeVersendet versendet = freigabeCodeService.fordereCodeAn(uuid);
            return ResponseEntity.ok(new FreigabeCodeVersendetResponse(
                    true, versendet.emailMaskiert(), versendet.gueltigBis(), versendet.erneutAnfordernInSekunden()));
        }
        catch (IllegalArgumentException e)
        {
            return ResponseEntity.notFound().build();
        }
        catch (PessimisticLockingFailureException e)
        {
            // Für diesen Link wird gerade ein Code verschickt (Doppelklick) – der kommt gleich an.
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", false);
            body.put("message", "Ihr Code wird gerade verschickt. Bitte sehen Sie gleich in Ihr Postfach.");
            body.put("erneutAnfordernInSekunden", FreigabeCodeService.WARTEZEIT_SEKUNDEN);
            return ResponseEntity.status(429).body(body);
        }
        catch (FreigabeCodeAnforderungException e)
        {
            int status = switch (e.getGrund())
            {
                case KEINE_EMAIL -> 409;
                case NICHT_OFFEN -> 410;
                case ONLINE_GESPERRT -> 423;
                case ZU_FRUEH -> 429;
                case VERSAND_FEHLGESCHLAGEN -> 502;
            };
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", false);
            body.put("message", e.getMessage());
            if (e.getErneutAnfordernInSekunden() != null)
            {
                body.put("erneutAnfordernInSekunden", e.getErneutAnfordernInSekunden());
            }
            return ResponseEntity.status(status).body(body);
        }
    }

    /**
     * Markiert die Freigabe als digital akzeptiert. IP und User-Agent werden vom Astro-
     * Layer aus den echten Request-Headern (cf-connecting-ip, x-forwarded-for) extrahiert
     * und mitgeschickt – wir können sie hier serverseitig nicht direkt sehen, weil der
     * Cloudflare-Tunnel davorsitzt.
     */
    @PostMapping("/{uuid}/akzeptieren")
    public ResponseEntity<?> akzeptiere(@PathVariable String uuid,
                                        @Valid @RequestBody FreigabeAkzeptierenRequest request)
    {
        // Bean-Validation (@NotBlank / @Size auf Vor-/Nachname) wird vom Spring-
        // MVC vor dem Methoden-Body geprüft und vom RestExceptionHandler in HTTP 400
        // mit Feldnamen übersetzt — hier landen wir nur, wenn die Pflichtfelder da sind.

        if (!request.isBestaetigung())
        {
            return ResponseEntity.badRequest().body(java.util.Map.of(
                    "success", false,
                    "message", "Bitte bestätigen Sie, dass Sie das Dokument geprüft haben."));
        }
        try
        {
            DokumentFreigabe freigabe = freigabeService.akzeptiereMitCode(
                    uuid,
                    request.getClientIp(),
                    truncate(request.getUserAgent(), 500),
                    request.getEmail(),
                    request.getVorname(),
                    request.getNachname(),
                    request.getUnterzeichnerName(),
                    request.getAusgewaehlteAlternativen(),
                    request.getCode(),
                    new FreigabeErklaerung(
                            request.getVorzeitigerBeginn(),
                            request.getWiderrufBelehrungStand(),
                            request.getDatenschutzStand(),
                            request.getBestaetigungText(),
                            request.getKnopfText(),
                            request.getVorzeitigerBeginnText()));
            return ResponseEntity.ok(FreigabeAkzeptiertResponse.builder()
                    .uuid(freigabe.getUuid())
                    .dokumentNummer(freigabe.getDokumentNummer())
                    .dokumentArt(freigabe.getDokumentArt())
                    .akzeptiertAm(freigabe.getAkzeptiertAm())
                    .hashAcceptance(freigabe.getHashAcceptance())
                    .unterzeichnerName(freigabe.getUnterzeichnerName())
                    .vorzeitigerBeginn(freigabe.getVorzeitigerBeginn())
                    .build());
        }
        catch (FreigabeCodeException e)
        {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", false);
            body.put("message", e.getMessage());
            body.put("codeFehler", e.getGrund().name());
            body.put("verbleibendeVersuche", e.getVerbleibendeVersuche());
            if (e.getErneutAnfordernInSekunden() != null)
            {
                body.put("erneutAnfordernInSekunden", e.getErneutAnfordernInSekunden());
            }
            if (e.getEmailMaskiert() != null)
            {
                body.put("emailMaskiert", e.getEmailMaskiert());
            }
            return ResponseEntity.unprocessableEntity().body(body);
        }
        catch (IllegalArgumentException e)
        {
            // Eindeutige Unterscheidung über die Service-Konstante – kein
            // String-Matching auf "name", das bei einer späteren Umformulierung
            // der Message stillschweigend brechen würde.
            if (DokumentFreigabeService.UNBEKANNTE_UUID_MESSAGE.equals(e.getMessage()))
            {
                return ResponseEntity.notFound().build();
            }
            // Service-Check (fehlender Name etc.) — Bean-Validation fängt das in
            // der Regel schon vorher, dieser Pfad ist Defense-in-Depth.
            return ResponseEntity.badRequest().body(java.util.Map.of(
                    "success", false,
                    "message", e.getMessage() == null ? "Ungültige Eingabe." : e.getMessage()));
        }
        catch (IllegalStateException e)
        {
            return ResponseEntity.status(410).body(java.util.Map.of(
                    "success", false,
                    "message", e.getMessage()));
        }
    }

    private FreigabeAnsichtDto toDto(DokumentFreigabe f)
    {
        FreigabeAnsichtDto.FreigabeAnsichtDtoBuilder builder = FreigabeAnsichtDto.builder()
                .uuid(f.getUuid())
                .status(f.getStatus().name())
                .dokumentNummer(f.getDokumentNummer())
                .dokumentArt(f.getDokumentArt())
                .dokumentBetrag(f.getDokumentBetrag())
                .bauvorhaben(f.getBauvorhaben())
                .kundeName(f.getKundeName())
                .kundeEmail(f.getKundeEmail())
                .erstelltAm(f.getErstelltAm())
                .ablaufDatum(f.getAblaufDatum())
                .akzeptiertAm(f.getAkzeptiertAm())
                .abgelaufen(f.istAbgelaufen())
                .skontoHinweis(f.skonto().istVorhanden() ? SkontoTexte.platzhalter(f.skonto(), SkontoAnlass.ANGEBOT,
                        null, null).get(SkontoTexte.SATZ) : null)
                .pdfPfad("/api/internal/freigabe/" + f.getUuid() + "/pdf");

        // Positionen + Basisbeträge anreichern, damit das Frontend Alternativen als
        // Checkboxen rendern und die Endsumme live berechnen kann.
        DokumentFreigabeService.FreigabePositionsAnsicht ansicht = freigabeService.ladePositionsAnsicht(f);
        if (ansicht != null)
        {
            builder.positionen(ansicht.positionen())
                    .basisNetto(ansicht.basisNetto())
                    .basisBrutto(ansicht.basisBrutto())
                    .mwstProzent(ansicht.mwstProzent())
                    .steuerHinweis(ansicht.steuerHinweis())
                    .hatAlternativen(ansicht.hatAlternativen())
                    .globalRabattProzent(ansicht.globalRabattProzent());
        }
        return builder.build();
    }

    private static String truncate(String s, int max)
    {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
