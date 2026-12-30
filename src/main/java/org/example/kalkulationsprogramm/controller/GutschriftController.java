package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

/** Den Vorschlag zu einer Lieferanten-Gutschrift übernehmen oder ablehnen. */
@RestController
@RequestMapping("/api/bestellungen-uebersicht")
@RequiredArgsConstructor
public class GutschriftController {

    private final GutschriftService gutschriftService;
    private final LieferantDokumentZuordnungService zuordnungService;
    private final LieferantDokumentZugriffService zugriffService;

    /** Hängt die Gutschrift an die Rechnung und zieht ihren Betrag dort ab, wo die Rechnung zugeordnet ist. */
    @PostMapping("/gutschrift-bestaetigen")
    public Map<String, Object> bestaetige(@Valid @RequestBody BestaetigenRequest request, Authentication auth) {
        BestellungsZugriff.pruefe(zugriffService, auth, request.gutschriftId(), request.rechnungId());
        int anzahl = gutschriftService.bestaetige(request.gutschriftId(), request.rechnungId(), request.stand(),
                zuordnungService.zugeordnetVon(null, auth));
        return Map.of("success", true, "zuordnungen", anzahl);
    }

    /** „Gehört nicht zu dieser Rechnung“: löst die Verbindung und merkt sich das Nein. */
    @PostMapping("/gutschrift-ablehnen")
    public Map<String, Boolean> lehneAb(@Valid @RequestBody AblehnenRequest request, Authentication auth) {
        BestellungsZugriff.pruefe(zugriffService, auth, request.gutschriftId(), request.rechnungId());
        gutschriftService.lehneAb(request.gutschriftId(), request.rechnungId(), BestellungsZugriff.benutzerId(auth));
        return Map.of("success", true);
    }

    public record BestaetigenRequest(@NotNull @Positive Long gutschriftId, @NotNull @Positive Long rechnungId,
            @NotBlank @Size(max = 100) String stand) {
    }

    public record AblehnenRequest(@NotNull @Positive Long gutschriftId, @NotNull @Positive Long rechnungId) {
    }
}
