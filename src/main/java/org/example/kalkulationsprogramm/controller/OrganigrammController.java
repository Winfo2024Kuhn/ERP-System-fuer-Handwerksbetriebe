package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBausteineDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammSpeichernDto;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammService;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Organigramm des Betriebs ({@code docs/organigramm-api.md}): ansehen jeder am PC, bearbeiten nur Admins. */
@RestController
@RequestMapping("/api/organigramm")
@RequiredArgsConstructor
public class OrganigrammController {

    static final String NUR_ADMIN = "Das Organigramm bearbeiten nur Admins.";

    private final OrganigrammService organigramm;

    @GetMapping
    public OrganigrammDto lade(Authentication authentication) {
        return organigramm.lade(PostfachSichtbarkeitService.istAdmin(authentication));
    }

    @NurAdminAmPc(NUR_ADMIN)
    @PutMapping
    public OrganigrammDto speichere(@RequestBody OrganigrammSpeichernDto body, Authentication authentication) {
        return organigramm.speichere(body, FrontendUserPrincipal.anzeigenameAus(authentication));
    }

    @NurAdminAmPc(NUR_ADMIN)
    @GetMapping("/bausteine")
    public OrganigrammBausteineDto bausteine() {
        return organigramm.bausteine();
    }

    @GetMapping("/pdf")
    public ResponseEntity<Resource> pdf() {
        return PdfInlineAntwort.aus(organigramm.pdf(), "Organigramm.pdf");
    }

    /** PDF des noch nicht gespeicherten Blatts. */
    @NurAdminAmPc(NUR_ADMIN)
    @PostMapping("/pdf")
    public ResponseEntity<Resource> pdfEntwurf(@RequestBody OrganigrammInhalt inhalt) {
        return PdfInlineAntwort.aus(organigramm.pdfEntwurf(inhalt), "Organigramm.pdf");
    }
}
