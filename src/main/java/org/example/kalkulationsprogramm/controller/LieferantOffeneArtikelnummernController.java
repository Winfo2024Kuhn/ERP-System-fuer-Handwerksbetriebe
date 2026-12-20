package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerIgnorierenRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerZuordnenRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerZuordnungErgebnisDto;
import org.example.kalkulationsprogramm.dto.Lieferant.OffeneArtikelnummerDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.preisuebernahme.ArtikelnummerZuordnung;
import org.example.kalkulationsprogramm.service.preisuebernahme.OffeneArtikelnummern;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisQuellen;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * „Neue Artikelnummern“ eines Lieferanten: Nummern aus gespeicherten Belegen, die noch keinem Artikel
 * zugeordnet sind, zuordnen oder ausblenden. Wie alle {@code /api/lieferanten/**}-Endpunkte für angemeldete
 * Büro-Nutzer (Session + CSRF); die Handy-App darf sie nicht aufrufen (nicht in {@code MobileApiPolicy}).
 * Fachlogik in {@link OffeneArtikelnummern} und {@link ArtikelnummerZuordnung}.
 *
 * <p><b>Rechte</b> wie {@code GET /api/lieferanten/{id}/statistik}: Belegnummern und Preise stammen aus
 * Rechnungen, Angeboten und Auftragsbestätigungen; gezeigt und genutzt werden nur die Belegarten, die der
 * Aufrufer laut Abteilungsrechten sehen darf ({@link LieferantDokumentZugriffService#sichtbareTypen}).
 * Sieht er keine davon, ist die Liste leer und Zuordnen/Ausblenden antwortet 400 „Diese Artikelnummer ist
 * nicht offen.“; lassen sich seine Rechte gar nicht ermitteln, 401. Wartet Zuordnen länger als das Zeitlimit
 * auf eine gleichzeitige Zuordnung desselben Artikels, antwortet es 409.
 */
@RestController
@RequestMapping("/api/lieferanten/{lieferantId}/offene-artikelnummern")
@Validated
@RequiredArgsConstructor
public class LieferantOffeneArtikelnummernController {

    private static final String UNGUELTIGE_ID = "Ungültige ID.";
    /** Antwort 409, wenn ein gleichzeitiges Zuordnen die Preiszeilen länger als das Zeitlimit sperrt. */
    static final String GERADE_GESPERRT = "Dieser Artikel wird gerade von jemand anderem zugeordnet. "
            + "Bitte versuch es gleich noch einmal.";

    private final OffeneArtikelnummern liste;
    private final ArtikelnummerZuordnung zuordnung;
    private final LieferantDokumentZugriffService zugriff;

    /** Seite der offenen Nummern; {@code groesse} wird auf 100 begrenzt, {@code seite} unter 0 wird 0. */
    @GetMapping
    public Seite<OffeneArtikelnummerDto> seite(@PathVariable @Positive(message = UNGUELTIGE_ID) Long lieferantId,
            @RequestParam(defaultValue = "0") int seite, @RequestParam(defaultValue = "25") int groesse,
            Authentication authentication) {
        return liste.seite(lieferantId, preisTypen(authentication), seite, groesse);
    }

    @PostMapping("/zuordnen")
    public ArtikelnummerZuordnungErgebnisDto zuordnen(
            @PathVariable @Positive(message = UNGUELTIGE_ID) Long lieferantId,
            @RequestBody ArtikelnummerZuordnenRequest eingabe, Authentication authentication) {
        try {
            return zuordnung.zuordnen(lieferantId, preisTypen(authentication), eingabe);
        } catch (PessimisticLockingFailureException e) {
            // Zeilensperre auf den Preisen (LieferantenArtikelPreiseRepository#sperreAktuelle) abgelaufen.
            throw new ResponseStatusException(HttpStatus.CONFLICT, GERADE_GESPERRT, e);
        }
    }

    @PostMapping("/ignorieren")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ignorieren(@PathVariable @Positive(message = UNGUELTIGE_ID) Long lieferantId,
            @RequestBody ArtikelnummerIgnorierenRequest eingabe, Authentication authentication) {
        zuordnung.ignorieren(lieferantId, preisTypen(authentication), eingabe);
    }

    /** Preis-Belegarten, die der Aufrufer sehen darf; ohne ermittelbare Rechte 401 wie {@code /statistik}. */
    private Set<LieferantDokumentTyp> preisTypen(Authentication authentication) {
        return PreisQuellen.sichtbar(zugriff.sichtbareTypen(null, authentication)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bitte melde dich an.")));
    }
}
