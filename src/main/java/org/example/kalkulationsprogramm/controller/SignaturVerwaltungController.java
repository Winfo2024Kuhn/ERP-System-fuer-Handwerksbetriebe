package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.signatur.AutomatischeMailSignaturDto;
import org.example.kalkulationsprogramm.dto.signatur.FirmenstandardDto;
import org.example.kalkulationsprogramm.dto.signatur.PersonSignatur;
import org.example.kalkulationsprogramm.dto.signatur.SignaturBenutzerDto;
import org.example.kalkulationsprogramm.dto.signatur.SignaturHtmlDto;
import org.example.kalkulationsprogramm.dto.signatur.SignaturKiDto;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.service.signatur.AutomatischeMailSignaturService;
import org.example.kalkulationsprogramm.service.signatur.EigenesHtmlService;
import org.example.kalkulationsprogramm.service.signatur.FirmenstandardService;
import org.example.kalkulationsprogramm.service.signatur.PersonSignaturService;
import org.example.kalkulationsprogramm.service.signatur.SignaturKiService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Signaturen im Betrieb festlegen: Firmenstandard, Angaben einzelner Benutzer, Signatur für automatische E-Mails, eigenes
 * HTML und KI-Hilfe. Alle Pfade nur für Admins (SecurityConfig).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/email/signatures")
public class SignaturVerwaltungController {

    private final FirmenstandardService firmenstandard;
    private final PersonSignaturService personen;
    private final AutomatischeMailSignaturService automatischeMails;
    private final EigenesHtmlService eigenesHtml;
    private final SignaturKiService ki;

    @GetMapping("/firmenstandard")
    public FirmenstandardDto firmenstandard() {
        return firmenstandard.laden();
    }

    /** Speichert den Standard und erneuert sofort die Signaturen aller aktiven Benutzer. */
    @PutMapping("/firmenstandard")
    public FirmenstandardDto.Gespeichert firmenstandardSpeichern(@RequestBody FirmenstandardDto.Speichern eingabe,
            Authentication authentication) {
        return firmenstandard.speichern(eingabe, FrontendUserPrincipal.anzeigenameAus(authentication));
    }

    @GetMapping("/benutzer")
    public Seite<SignaturBenutzerDto> benutzer(@RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse) {
        return personen.benutzer(seite, groesse);
    }

    @GetMapping("/benutzer/{profilId}")
    public PersonSignatur benutzerLaden(@PathVariable Long profilId) {
        return personen.laden(profilId);
    }

    @PutMapping("/benutzer/{profilId}")
    public PersonSignatur benutzerSpeichern(@PathVariable Long profilId, @RequestBody SignaturPerson person) {
        return personen.speichern(profilId, person);
    }

    @PostMapping("/benutzer/{profilId}/vorschau")
    public SignaturHtmlDto benutzerVorschau(@PathVariable Long profilId, @RequestBody SignaturPerson person) {
        return new SignaturHtmlDto(personen.vorschau(profilId, person));
    }

    @GetMapping("/automatische-mails")
    public AutomatischeMailSignaturDto automatischeMails() {
        return automatischeMails.laden();
    }

    @PutMapping("/automatische-mails")
    public AutomatischeMailSignaturDto automatischeMailsSpeichern(@RequestBody SignaturHtmlDto.Anfrage eingabe) {
        return automatischeMails.speichern(eingabe.daten());
    }

    /** Bereinigt eigenes HTML und sagt, was entfernt wurde oder fehlt; speichert nichts. */
    @PostMapping("/eigenes-html/pruefen")
    public SignaturHtmlDto.Geprueft eigenesHtmlPruefen(@RequestBody SignaturHtmlDto eingabe) {
        return eigenesHtml.pruefen(eingabe.html());
    }

    /** Der gewählte Aufbau als HTML mit Platzhaltern, als Ausgangspunkt für eigenes HTML. */
    @PostMapping("/eigenes-html/aus-aufbau")
    public SignaturHtmlDto eigenesHtmlAusAufbau(@RequestBody SignaturHtmlDto.Anfrage eingabe) {
        return new SignaturHtmlDto(eigenesHtml.ausAufbau(eingabe.daten()));
    }

    /** Ist die KI für Signaturen an, und kann sie Musterbilder ansehen? */
    @GetMapping("/ki/stand")
    public SignaturKiDto.Stand kiStand() {
        return ki.stand();
    }

    /** Die KI ändert die Signatur nach dem Wunsch; speichert nichts. */
    @PostMapping("/ki")
    public SignaturKiDto.Antwort ki(@RequestBody SignaturKiDto.Anfrage anfrage) {
        return ki.gestalte(anfrage);
    }
}
