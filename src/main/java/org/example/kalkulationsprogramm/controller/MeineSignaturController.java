package org.example.kalkulationsprogramm.controller;

import java.util.List;

import org.example.kalkulationsprogramm.dto.signatur.PersonSignatur;
import org.example.kalkulationsprogramm.dto.signatur.SignaturHtmlDto;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.signatur.EigenesHtmlService;
import org.example.kalkulationsprogramm.service.signatur.PersonSignaturService;
import org.example.kalkulationsprogramm.service.signatur.SignaturBeispiel;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * „Meine Signatur“: Jeder Angemeldete ändert nur seine eigenen persönlichen Angaben. Wer gemeint ist, kommt
 * ausschließlich aus der Anmeldung. Dazu die Vorschau beliebiger Angaben und die Aufbauten zur Auswahl.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/email/signatures")
public class MeineSignaturController {

    private final PersonSignaturService personen;
    private final EmailSignatureService signaturService;
    private final EigenesHtmlService eigenesHtml;

    @GetMapping("/meine")
    public PersonSignatur meine(Authentication authentication) {
        return personen.laden(profilId(authentication));
    }

    @PutMapping("/meine")
    public PersonSignatur meineSpeichern(@RequestBody SignaturPerson person, Authentication authentication) {
        return personen.speichern(profilId(authentication), person);
    }

    @PostMapping("/meine/vorschau")
    public SignaturHtmlDto meineVorschau(@RequestBody SignaturPerson person, Authentication authentication) {
        return new SignaturHtmlDto(personen.vorschau(profilId(authentication), person));
    }

    /** Wandelt Angaben in fertiges HTML um; speichert nichts. */
    @PostMapping("/vorschau")
    public SignaturHtmlDto vorschau(@RequestBody SignaturHtmlDto.Anfrage eingabe) {
        return new SignaturHtmlDto(eigenesHtml.vorschau(eingabe.daten()));
    }

    /** Die fünf fertigen Aufbauten mit Beispieldaten; feste Menge, daher ohne Seiten. */
    @GetMapping("/layouts")
    public List<SignaturHtmlDto.Aufbau> layouts() {
        return SignaturBeispiel.aufbauten();
    }

    private Long profilId(Authentication authentication) {
        return signaturService.angemeldeteProfilId(authentication).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Zu deiner Anmeldung gibt es kein Benutzerprofil."));
    }
}
