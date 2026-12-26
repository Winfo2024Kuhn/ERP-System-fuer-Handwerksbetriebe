package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.RueckzugsanfrageDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.service.UrlaubsrueckzugService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Genehmigte Anträge, die Mitarbeiter zurückziehen möchten: ansehen und entscheiden, nur für Admins am PC. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/urlaub/antraege")
public class UrlaubsrueckzugController {

    private final UrlaubsrueckzugService rueckzuege;

    @GetMapping("/rueckzuege")
    @NurAdminAmPc(UrlaubsantragController.NUR_ADMIN)
    public Seite<RueckzugsanfrageDto> liste(@RequestParam(defaultValue = "0") int seite, @RequestParam(defaultValue = "25") int groesse) {
        return rueckzuege.liste(seite, groesse);
    }

    @PutMapping("/{id}/rueckzug/genehmigen")
    @NurAdminAmPc(UrlaubsantragController.NUR_ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void genehmigen(@PathVariable Long id) {
        rueckzuege.genehmigen(id);
    }

    @PutMapping("/{id}/rueckzug/ablehnen")
    @NurAdminAmPc(UrlaubsantragController.NUR_ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ablehnen(@PathVariable Long id) {
        rueckzuege.ablehnen(id);
    }
}
