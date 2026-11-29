package org.example.kalkulationsprogramm.service.verrechnungslohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.StundensatzZusatzkosten;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.ZusatzkostenRequest;
import org.example.kalkulationsprogramm.repository.StundensatzZusatzkostenRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Freie Zusatzkosten eines Jahres im Stundensatz-Rechner (z. B. eine privat bezahlte Versicherung).
 * Die Bezeichnung wird als reiner Text gespeichert; höchstens 100 Einträge je Jahr.
 */
@Service
@RequiredArgsConstructor
public class StundensatzZusatzkostenService {

    static final int MAX_JE_JAHR = 100;
    private static final int MAX_BEZEICHNUNG = 120;
    private static final BigDecimal BETRAG_MAX = new BigDecimal("10000000");

    private final StundensatzZusatzkostenRepository repository;

    @Transactional
    public void anlegen(int jahr, ZusatzkostenRequest req) {
        pruefe(req);
        if (repository.countByJahr(jahr) >= MAX_JE_JAHR) {
            throw StundensatzEinstellungenService.ungueltig("Höchstens 100 Zusatzkosten je Jahr.");
        }
        StundensatzZusatzkosten z = new StundensatzZusatzkosten();
        z.setJahr(jahr);
        uebernimm(z, req);
        repository.save(z);
    }

    @Transactional
    public void aendern(int jahr, Long id, ZusatzkostenRequest req) {
        StundensatzZusatzkosten z = repository.findByIdAndJahr(id, jahr).orElseThrow(StundensatzZusatzkostenService::fehlt);
        pruefe(req);
        uebernimm(z, req);
        repository.save(z);
    }

    @Transactional
    public void loeschen(int jahr, Long id) {
        repository.delete(repository.findByIdAndJahr(id, jahr).orElseThrow(StundensatzZusatzkostenService::fehlt));
    }

    private static void pruefe(ZusatzkostenRequest req) {
        String text = req == null || req.bezeichnung() == null ? "" : req.bezeichnung().strip();
        if (text.isEmpty()) {
            throw StundensatzEinstellungenService.ungueltig("Bitte eine Bezeichnung eintragen.");
        }
        if (text.length() > MAX_BEZEICHNUNG) {
            throw StundensatzEinstellungenService.ungueltig("Die Bezeichnung darf höchstens 120 Zeichen lang sein.");
        }
        if (req.betragJahr() == null || req.betragJahr().signum() <= 0) {
            throw StundensatzEinstellungenService.ungueltig("Der Betrag muss größer als 0 € sein.");
        }
        if (req.betragJahr().compareTo(BETRAG_MAX) > 0) {
            throw StundensatzEinstellungenService.ungueltig("Der Betrag darf höchstens 10.000.000 € sein.");
        }
    }

    private static void uebernimm(StundensatzZusatzkosten z, ZusatzkostenRequest req) {
        z.setBezeichnung(req.bezeichnung().strip());
        z.setBetragJahr(req.betragJahr().setScale(2, RoundingMode.HALF_UP));
    }

    private static ResponseStatusException fehlt() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Zusatzkosten gibt es nicht.");
    }
}
