package org.example.kalkulationsprogramm.controller;

import java.util.Arrays;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.BerichtigungEingabe;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Eintrag;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.KlaerungEingabe;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Nachweis;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zahl;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zeile;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.BestellungsKettenSuche;
import org.example.kalkulationsprogramm.service.wareneingang.KontrolleBerichtigung;
import org.example.kalkulationsprogramm.service.wareneingang.MangelKlaerung;
import org.example.kalkulationsprogramm.service.wareneingang.NachweisAbfrage;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangListe;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Reiter „Wareneingang“ der Seite „Bestellungen“: Lieferungen ansehen, Mängel klären, Kontrollen berichtigen. Nur am
 * PC; die Handy-App kontrolliert über {@code /api/wareneingang}. Regeln: docs/WARENEINGANG_BUERO.md.
 */
@RestController
@RequestMapping("/api/bestellungen-uebersicht/wareneingang")
@RequiredArgsConstructor
public class WareneingangBueroController {

    private final WareneingangListe liste;
    private final NachweisAbfrage nachweise;
    private final MangelKlaerung klaerung;
    private final KontrolleBerichtigung berichtigung;
    private final LieferantDokumentZugriffService zugriffService;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;

    /** @param groesse höchstens 100 je Seite */
    @GetMapping
    public Seite<Zeile> liste(@RequestParam(value = "stand", required = false) String stand,
            @RequestParam(value = "suche", required = false) String suche,
            @RequestParam(value = "projektId", required = false) Long projektId,
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "25") int groesse, Authentication auth) {
        pruefeSehen(auth);
        return liste.liste(stand(stand), BestellungsKettenSuche.geprueft(suche), projektId,
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, null));
    }

    /** Zahl am Reiter: Was ist zu tun? */
    @GetMapping("/zahl")
    public Zahl zahl(Authentication auth) {
        pruefeSehen(auth);
        return liste.zahl();
    }

    /** @param projektId zeigt nur die Ware dieses Projekts, soweit die Rechnung nach Positionen aufgeteilt ist */
    @GetMapping("/{id}")
    public Nachweis nachweis(@PathVariable Long id,
            @RequestParam(value = "projektId", required = false) Long projektId, Authentication auth) {
        Set<LieferantDokumentTyp> sichtbar = pruefeSehen(auth);
        return nachweise.lade(id, projektId, sichtbar, angemeldeterMitarbeiter.handelnderMitarbeiter(auth).isPresent());
    }

    /**
     * Der ganze Verlauf; im Nachweis steht nur die erste Seite.
     *
     * @param groesse höchstens 100 je Seite
     */
    @GetMapping("/{id}/verlauf")
    public Seite<Eintrag> verlauf(@PathVariable Long id, @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "100") int groesse, Authentication auth) {
        pruefeSehen(auth);
        return nachweise.verlauf(id, SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, null));
    }

    @PostMapping("/{id}/klaerung")
    public Nachweis klaere(@PathVariable Long id, @RequestBody KlaerungEingabe eingabe, Authentication auth) {
        Set<LieferantDokumentTyp> sichtbar = pruefeSehen(auth);
        klaerung.klaere(id, angemeldeterMitarbeiter.bearbeiter(auth).getId(), eingabe);
        return nachweise.lade(id, null, sichtbar, true);
    }

    @PutMapping("/{id}/kontrolle")
    public Nachweis berichtige(@PathVariable Long id, @RequestBody BerichtigungEingabe eingabe, Authentication auth) {
        Set<LieferantDokumentTyp> sichtbar = pruefeSehen(auth);
        berichtigung.berichtige(id, angemeldeterMitarbeiter.bearbeiter(auth).getId(), eingabe);
        return nachweise.lade(id, null, sichtbar, true);
    }

    /** @return alle Dokumentarten, die der Angemeldete sehen darf; Lieferscheine sind immer dabei */
    private Set<LieferantDokumentTyp> pruefeSehen(Authentication auth) {
        Set<LieferantDokumentTyp> sichtbar = zugriffService.sichtbareTypen(null, auth).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bitte melde dich an."));
        if (!sichtbar.contains(LieferantDokumentTyp.LIEFERSCHEIN)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Du darfst keine Lieferscheine sehen.");
        }
        return sichtbar;
    }

    private static LieferungStand stand(String wert) {
        if (wert == null || wert.isBlank()) {
            return null;
        }
        return Arrays.stream(LieferungStand.values()).filter(s -> s.name().equals(wert)).findFirst()
                .orElseThrow(() -> new UngueltigeEingabeException("Diesen Stand gibt es nicht."));
    }
}
