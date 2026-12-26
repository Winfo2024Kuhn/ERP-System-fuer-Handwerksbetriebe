package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitBenutzerDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebVorgabenDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebsAbwesenheitDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.PersonAbwesenheitDto;
import org.example.kalkulationsprogramm.service.AngemeldetesProfil;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitBenutzerListe;
import org.example.kalkulationsprogramm.service.abwesenheit.BetriebsAbwesenheitService;
import org.example.kalkulationsprogramm.service.abwesenheit.PersoenlicheAbwesenheitService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Automatische Antworten auf E-Mails bei Abwesenheit. {@code /meine}: jeder für sich, wer das ist, sagt nur die Anmeldung.
 * {@code /benutzer}: der Admin für andere (Recht in {@code SecurityConfig}). {@code /betrieb}: Firmenurlaub und allgemeine
 * Postfächer; das Recht hängt an den Postfächern und wird im {@link BetriebsAbwesenheitService} geprüft.
 *
 * <p>Nicht zu verwechseln mit {@link AbwesenheitController}: Der liefert Urlaub und Krankheit aus der Zeiterfassung.</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/email/abwesenheit")
public class EmailAbwesenheitController {

    private final AngemeldetesProfil angemeldet;
    private final PersoenlicheAbwesenheitService persoenlich;
    private final AbwesenheitBenutzerListe benutzerListe;
    private final BetriebsAbwesenheitService betrieb;

    @GetMapping("/meine")
    public PersonAbwesenheitDto meine(Authentication authentication) {
        return persoenlich.laden(angemeldet.id(authentication));
    }

    @PostMapping("/meine")
    public AbwesenheitDto meineSpeichern(@RequestBody AbwesenheitSpeichern eingabe, Authentication authentication) {
        return persoenlich.speichern(angemeldet.id(authentication), eingabe, true);
    }

    @DeleteMapping("/meine/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void meineLoeschen(@PathVariable Long id, Authentication authentication) {
        persoenlich.loeschen(angemeldet.id(authentication), id);
    }

    @GetMapping("/meine/vergangene")
    public Seite<AbwesenheitDto> meineVergangenen(@RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse, Authentication authentication) {
        return persoenlich.vergangene(angemeldet.id(authentication), seite, groesse);
    }

    @GetMapping("/benutzer")
    public Seite<AbwesenheitBenutzerDto> benutzer(@RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse, @RequestParam(required = false) String suche) {
        return benutzerListe.seite(seite, groesse, suche);
    }

    @GetMapping("/benutzer/{profilId}")
    public PersonAbwesenheitDto benutzerLaden(@PathVariable Long profilId) {
        return persoenlich.laden(profilId);
    }

    @PostMapping("/benutzer/{profilId}")
    public AbwesenheitDto benutzerSpeichern(@PathVariable Long profilId, @RequestBody AbwesenheitSpeichern eingabe) {
        return persoenlich.speichern(profilId, eingabe, false);
    }

    @DeleteMapping("/benutzer/{profilId}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void benutzerLoeschen(@PathVariable Long profilId, @PathVariable Long id) {
        persoenlich.loeschen(profilId, id);
    }

    @GetMapping("/benutzer/{profilId}/vergangene")
    public Seite<AbwesenheitDto> benutzerVergangene(@PathVariable Long profilId, @RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse) {
        return persoenlich.vergangene(profilId, seite, groesse);
    }

    @GetMapping("/betrieb")
    public Seite<BetriebsAbwesenheitDto> betrieb(@RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse, Authentication authentication) {
        return betrieb.liste(seite, groesse, authentication);
    }

    @GetMapping("/betrieb/vorgaben")
    public BetriebVorgabenDto betriebVorgaben(Authentication authentication) {
        return betrieb.vorgaben(authentication);
    }

    @PostMapping("/betrieb")
    public BetriebsAbwesenheitDto betriebSpeichern(@RequestBody BetriebSpeichern eingabe, Authentication authentication) {
        return betrieb.speichern(eingabe, authentication);
    }

    @DeleteMapping("/betrieb/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void betriebLoeschen(@PathVariable Long id, Authentication authentication) {
        betrieb.loeschen(id, authentication);
    }
}
