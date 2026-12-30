package org.example.kalkulationsprogramm.controller;

import java.util.List;

import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.Position.PositionDto;
import org.example.kalkulationsprogramm.dto.Position.PositionSpeichernDto;
import org.example.kalkulationsprogramm.service.PositionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Positionen im Betrieb: lesen jeder am PC (Mitarbeiter-Editor), ändern nur Admins. */
@RestController
@RequestMapping("/api/positionen")
@RequiredArgsConstructor
public class PositionController {

    private static final String NUR_ADMIN = "Positionen ändern nur Admins.";

    private final PositionService positionen;

    @GetMapping
    public List<PositionDto> liste() {
        return positionen.liste();
    }

    @NurAdminAmPc(NUR_ADMIN)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PositionDto erstelle(@RequestBody PositionSpeichernDto body) {
        return positionen.erstelle(body);
    }

    @NurAdminAmPc(NUR_ADMIN)
    @PutMapping("/{id}")
    public PositionDto aendere(@PathVariable Long id, @RequestBody PositionSpeichernDto body) {
        return positionen.aendere(id, body);
    }

    @NurAdminAmPc(NUR_ADMIN)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void loesche(@PathVariable Long id) {
        positionen.loesche(id);
    }
}
