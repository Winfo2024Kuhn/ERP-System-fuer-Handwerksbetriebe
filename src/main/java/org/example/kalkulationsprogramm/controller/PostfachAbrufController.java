package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.Email.PostfachAbrufAntwort;
import org.example.kalkulationsprogramm.service.mail.PostfachAbruf;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Knopf „E-Mails abrufen“ im Posteingang, für jeden Angemeldeten am PC. Löst nur den Abruf aus, der sonst
 * jede Minute von selbst läuft; die Antwort enthält keine Mails.
 */
@RestController
@RequestMapping("/api/emails")
@RequiredArgsConstructor
public class PostfachAbrufController {

    private final PostfachAbruf postfachAbruf;

    @PostMapping("/abrufen")
    public PostfachAbrufAntwort abrufen() {
        return postfachAbruf.jetzt();
    }
}
