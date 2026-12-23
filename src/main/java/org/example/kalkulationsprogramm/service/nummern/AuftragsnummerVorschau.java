package org.example.kalkulationsprogramm.service.nummern;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Voraussichtliche Auftragsnummer für den Dialog „Projekt anlegen“; verbraucht nie eine Nummer. */
@Service
@RequiredArgsConstructor
public class AuftragsnummerVorschau {

    private final AuftragsNummern auftragsNummern;
    private final KundeRepository kundeRepository;

    /** @param hinweis Klartext, warum es noch keine Nummer gibt, sonst {@code null} */
    public record Ergebnis(String auftragsnummer, String hinweis) {
    }

    @Transactional(readOnly = true)
    public boolean eigenesMuster() {
        return auftragsNummern.eigenesMuster();
    }

    /** Vorschlag nach dem mitgelieferten Schema. */
    @Transactional(readOnly = true)
    public StandardAuftragsnummer.Vorschlag standard(LocalDate anlegedatum, Long kundeId) {
        return auftragsNummern.standard(anlegedatum, kundeId);
    }

    /** Vorschau nach eigenem Muster. */
    @Transactional(readOnly = true)
    public Ergebnis zu(LocalDate anlegedatum, Long kundeId) {
        NummernKunde kunde = kundeId == null ? null : kundeRepository.findById(kundeId).map(NummernKunde::von).orElse(null);
        try {
            return new Ergebnis(auftragsNummern.voraussichtlich(anlegedatum, kunde), null);
        } catch (ResponseStatusException e) {
            return new Ergebnis("", e.getReason());
        }
    }
}
