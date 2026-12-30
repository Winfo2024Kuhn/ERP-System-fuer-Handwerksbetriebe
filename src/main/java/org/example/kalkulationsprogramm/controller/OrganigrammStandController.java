package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandFesthaltenDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandZeile;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammWiederherstellenDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammStandService;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammStandService.StandPdf;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Festgehaltene Stände des Organigramms, nur für Admins. */
@RestController
@RequestMapping("/api/organigramm/staende")
@NurAdminAmPc(OrganigrammController.NUR_ADMIN)
@RequiredArgsConstructor
public class OrganigrammStandController {

    private final OrganigrammStandService staende;

    @GetMapping
    public Seite<OrganigrammStandZeile> liste(@RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse) {
        return staende.liste(seite, groesse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrganigrammStandZeile festhalten(@RequestBody(required = false) OrganigrammStandFesthaltenDto body,
            Authentication authentication) {
        return staende.festhalten(body == null ? null : body.notiz(), FrontendUserPrincipal.anzeigenameAus(authentication));
    }

    @GetMapping("/{id}")
    public OrganigrammStandDto lade(@PathVariable Long id) {
        return staende.lade(id);
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<Resource> pdf(@PathVariable Long id) {
        StandPdf stand = staende.pdf(id);
        return PdfInlineAntwort.aus(stand.pdf(), "Organigramm-Stand-" + stand.nummer() + ".pdf");
    }

    @PostMapping("/{id}/wiederherstellen")
    public OrganigrammDto stelleWiederHer(@PathVariable Long id, @RequestBody OrganigrammWiederherstellenDto body,
            Authentication authentication) {
        return staende.stelleWiederHer(id, body, FrontendUserPrincipal.anzeigenameAus(authentication));
    }
}
