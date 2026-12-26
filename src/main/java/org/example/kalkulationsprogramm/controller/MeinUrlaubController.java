package org.example.kalkulationsprogramm.controller;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragDto;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragSpeichern;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinUrlaubskontoDto;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.meinurlaub.MeinUrlaubService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * „Meine Anträge“ im Modul Urlaubsanträge: Resturlaub und Anträge des Angemeldeten. Bewusst frei von der Zeiterfassungs-Sperre
 * ({@code ZeiterfassungZugriffInterceptor}), weil niemand hier fremde Daten sieht: Es gibt keinen Parameter für den Mitarbeiter.
 * Liste und Zurückziehen nutzt auch die Handy-App ({@code MobileApiPolicy}), dort kommt der Mitarbeiter aus dem Zugang.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mein-urlaub")
public class MeinUrlaubController {

    private final MeinUrlaubService meinUrlaub;

    @GetMapping
    public MeinUrlaubskontoDto konto(@RequestParam(required = false) Integer jahr, Authentication authentication) {
        return meinUrlaub.konto(jahr, authentication);
    }

    /** Alle eigenen Anträge, auch vergangene; {@code status} leer = jeder Stand. */
    @GetMapping("/antraege")
    public Seite<MeinAntragDto> antraege(@RequestParam(required = false) Urlaubsantrag.Status status,
            @RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse, Authentication authentication) {
        return meinUrlaub.antraege(status, seite, groesse, authentication);
    }

    /** Wie viele Urlaubstage der Zeitraum kostet und ob der Resturlaub reicht; speichert nichts. */
    @GetMapping("/vorschau")
    public UrlaubsantragService.UrlaubsVorschau vorschau(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis, Authentication authentication) {
        return meinUrlaub.vorschau(von, bis, authentication);
    }

    @PostMapping("/antraege")
    public MeinAntragDto stellen(@RequestBody MeinAntragSpeichern eingabe, Authentication authentication) {
        return meinUrlaub.stellen(eingabe, authentication);
    }

    /** Offene Anträge sind danach storniert, genehmigte warten auf einen Admin ({@code rueckzug = BEANTRAGT}). */
    @PostMapping("/antraege/{id}/zurueckziehen")
    public MeinAntragDto zurueckziehen(@PathVariable Long id, Authentication authentication) {
        return meinUrlaub.zurueckziehen(id, authentication);
    }
}
