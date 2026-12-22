package org.example.kalkulationsprogramm.controller;


import org.example.kalkulationsprogramm.dto.offeneposten.SammelBezahltAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelBezahltErgebnis;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungVorschauAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungVorschauDto;
import org.example.kalkulationsprogramm.service.offeneposten.EingangsrechnungBezahlung;
import org.example.kalkulationsprogramm.service.sammelueberweisung.SammelueberweisungService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Sammelüberweisung der Offenen Posten (Issue #546): Vorschau, SEPA-Datei für das Online-Banking und
 * danach „alle als bezahlt markieren“. Mit dem Recht „Genehmigte Rechnungen sehen“ oder
 * „Rechnungen genehmigen“ (403 sonst); mit nur „sehen“ zählen allein genehmigte Rechnungen.
 * Regeln in {@link SammelueberweisungService} und {@link EingangsrechnungBezahlung}.
 */
@RestController
@RequestMapping("/api/offene-posten/eingang")
@RequiredArgsConstructor
public class SammelueberweisungController {

    private final SammelueberweisungService sammelueberweisung;
    private final EingangsrechnungBezahlung bezahlung;

    @PostMapping("/sammelueberweisung/vorschau")
    public SammelueberweisungVorschauDto vorschau(@RequestBody(required = false) SammelueberweisungVorschauAnfrage body,
            @RequestHeader(value = "X-Auth-Token", required = false) String token, Authentication authentication) {
        return sammelueberweisung.vorschau(body, token, authentication);
    }

    /** Die SEPA-Datei (pain.001.001.09) – es wird nichts gespeichert und nichts an eine Bank gesendet. */
    @PostMapping("/sammelueberweisung")
    public ResponseEntity<byte[]> datei(@RequestBody(required = false) SammelueberweisungAnfrage body,
            @RequestHeader(value = "X-Auth-Token", required = false) String token, Authentication authentication) {
        SammelueberweisungService.Datei datei = sammelueberweisung.datei(body, token, authentication);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(datei.dateiname()).build().toString())
                .body(datei.inhalt());
    }

    @PostMapping("/bezahlt-sammel")
    public SammelBezahltErgebnis bezahltSammel(@RequestBody(required = false) SammelBezahltAnfrage body,
            @RequestHeader(value = "X-Auth-Token", required = false) String token, Authentication authentication) {
        return bezahlung.bezahltSammel(body, token, authentication);
    }
}
