package org.example.kalkulationsprogramm.controller;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;

import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.KettenAbschluss;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.BestellungsKettenSuche;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService.Filter;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Reiter „Vergangene“ der Seite „Bestellungen“: bezahlte, zugeordnete und abgelegte Ketten seitenweise. Die offenen
 * Bestellungen liefert der {@link BestellungsUebersichtController}. Fachlogik: {@link VergangeneBestellungenService}.
 */
@RestController
@RequestMapping("/api/bestellungen-uebersicht")
@RequiredArgsConstructor
public class VergangeneBestellungenController {

    private final VergangeneBestellungenService vergangeneBestellungen;
    private final LieferantDokumentZugriffService zugriffService;

    /**
     * Eine Seite, neueste Kette zuerst. Alle Filter gelten zusammen (UND).
     *
     * @param groesse     höchstens 100 je Seite
     * @param suche       wie bei der Übersicht, sucht über alle vergangenen Ketten
     * @param von         neuestes Belegdatum der Kette ab (yyyy-MM-dd, einschließlich)
     * @param bis         neuestes Belegdatum der Kette bis (yyyy-MM-dd, einschließlich)
     * @param lieferantId Lieferant, unter dem die Kette angezeigt wird
     * @param abschluss   BEZAHLT, ZUGEORDNET oder ABGELEGT
     */
    @GetMapping("/vergangene")
    public ResponseEntity<Seite<DokumentenKette>> vergangene(
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "25") int groesse,
            @RequestParam(value = "suche", required = false) String suche,
            @RequestParam(value = "von", required = false) String von,
            @RequestParam(value = "bis", required = false) String bis,
            @RequestParam(value = "lieferantId", required = false) Long lieferantId,
            @RequestParam(value = "abschluss", required = false) String abschluss,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Filter filter = new Filter(BestellungsKettenSuche.geprueft(suche), datum(von, "Von"), datum(bis, "Bis"),
                lieferantId, abschluss(abschluss));
        if (filter.von() != null && filter.bis() != null && filter.von().isAfter(filter.bis())) {
            throw new UngueltigeEingabeException("Das Von-Datum liegt nach dem Bis-Datum.");
        }
        if (lieferantId != null && lieferantId < 1) {
            throw new UngueltigeEingabeException("Dieser Lieferant ist ungültig.");
        }
        // Nur Dokumenttypen, die der Angemeldete laut Abteilungsrechten sehen darf (Admin: alle).
        var sichtbareTypen = zugriffService.sichtbareTypen(token, auth);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(vergangeneBestellungen.lade(sichtbareTypen.get(), filter,
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, null)));
    }

    private static LocalDate datum(String wert, String feld) {
        if (wert == null || wert.isBlank()) {
            return null;
        }
        try {
            // Genau zehn Zeichen: Jahre mit mehr Stellen kennt die Datenbank nicht
            if (wert.length() == 10) {
                return LocalDate.parse(wert);
            }
        } catch (DateTimeParseException e) {
            // fällt auf die Meldung unten
        }
        throw new UngueltigeEingabeException(
                "Das " + feld + "-Datum ist ungültig. Bitte ein Datum wie 2026-12-31 angeben.");
    }

    private static KettenAbschluss abschluss(String wert) {
        if (wert == null || wert.isBlank()) {
            return null;
        }
        return Arrays.stream(KettenAbschluss.values()).filter(a -> a.name().equals(wert)).findFirst()
                .orElseThrow(() -> new UngueltigeEingabeException(
                        "Bitte nach bezahlt, zugeordnet oder abgelegt filtern."));
    }
}
