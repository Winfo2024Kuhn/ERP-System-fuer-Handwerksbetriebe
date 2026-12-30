package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.dto.Bestellung.FassungKandidaten;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.BestellungsKettenSuche;
import org.example.kalkulationsprogramm.service.fassung.FassungKandidatenService;
import org.example.kalkulationsprogramm.service.fassung.FassungService;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/** Geänderte Auftragsbestätigungen: „Ja, neue Version“, „Nein, beide gelten“, „Rückgängig“ und die Suche von Hand. */
@Validated
@RestController
@RequestMapping("/api/bestellungen-uebersicht")
@RequiredArgsConstructor
public class FassungController {

    /** Einträge je Seite in der Suche von Hand. */
    static final int GROESSE_MAX = 50;

    private final FassungService fassungService;
    private final FassungKandidatenService kandidatenService;
    private final LieferantDokumentZugriffService zugriffService;

    /** Merkt sich die Antwort. Bei „neue Version“ gehören beide danach zur selben Bestellung, und nur die neue zählt. */
    @PostMapping("/fassung")
    public Map<String, Boolean> entscheide(@Valid @RequestBody FassungRequest request, Authentication auth) {
        BestellungsZugriff.pruefe(zugriffService, auth, request.neuDokumentId(), request.altDokumentId());
        fassungService.entscheide(request.neuDokumentId(), request.altDokumentId(), request.entscheidung(),
                BestellungsZugriff.benutzerId(auth));
        return Map.of("success", true);
    }

    @DeleteMapping("/fassung/{altDokumentId}")
    public Map<String, Boolean> rueckgaengig(@PathVariable @Positive Long altDokumentId, Authentication auth) {
        BestellungsZugriff.pruefe(zugriffService, auth, altDokumentId);
        fassungService.macheRueckgaengig(altDokumentId, BestellungsZugriff.benutzerId(auth));
        return Map.of("success", true);
    }

    @GetMapping("/fassung-kandidaten/{dokumentId}")
    public FassungKandidaten kandidaten(@PathVariable @Positive Long dokumentId,
            @RequestParam(value = "seite", defaultValue = "0") int seite,
            @RequestParam(value = "groesse", defaultValue = "20") int groesse,
            @RequestParam(value = "suche", required = false) String suche, Authentication auth) {
        String suchbegriff = BestellungsKettenSuche.geprueft(suche);
        BestellungsZugriff.pruefe(zugriffService, auth, dokumentId);
        return kandidatenService.suche(dokumentId, suchbegriff,
                SeitenAnfrage.von(seite, groesse, GROESSE_MAX, null));
    }

    public record FassungRequest(@NotNull @Positive Long neuDokumentId, @NotNull @Positive Long altDokumentId,
            @NotNull ErsetzungsEntscheidung entscheidung) {
    }
}
