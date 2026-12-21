package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Glocken-Quelle „Neue Bankverbindung“ (Issue #546): aktive, noch nicht bestätigte Bankverbindungen,
 * meist beim Einlesen einer Rechnung mit unbekannter IBAN angelegt. Nur für Mitarbeiter mit dem Recht
 * „Rechnungen genehmigen“ (nur sie dürfen bestätigen). Der Eintrag führt zum Lieferanten, Reiter
 * Bankverbindungen; die IBAN erscheint nur mit den letzten vier Stellen.
 */
@Component
@RequiredArgsConstructor
public class BankverbindungBenachrichtigungen {

    static final String TYP = "BANKVERBINDUNG_NEU";
    private static final int ANZEIGE_LIMIT = 3;
    /** Obergrenze der geladenen Einträge – unbestätigte Verbindungen sind wenige. */
    private static final int HOECHSTENS = 100;

    private final LieferantBankverbindungRepository repository;
    private final RechnungsGenehmigungRecht recht;

    boolean darfSehen(Authentication authentication) {
        return recht.darfGenehmigen(null, authentication);
    }

    BenachrichtigungService.Quelle<LieferantBankverbindung> neueBankverbindungen() {
        List<LieferantBankverbindung> offen = repository.findeUnbestaetigteMitLieferant(PageRequest.of(0, HOECHSTENS));
        return BenachrichtigungService.Quelle.von(TYP, "Neue Bankverbindungen prüfen", "Landmark", "/lieferanten",
                offen, b -> TYP + ":" + b.getId(), BankverbindungBenachrichtigungen::eintrag, ANZEIGE_LIMIT);
    }

    private static BenachrichtigungEintragDto eintrag(LieferantBankverbindung b) {
        Long lieferantId = b.getLieferant() == null ? null : b.getLieferant().getId();
        String name = b.getLieferant() == null ? "" : b.getLieferant().getLieferantenname();
        String iban = b.getIban() == null ? "" : b.getIban();
        String ende = iban.length() > 4 ? iban.substring(iban.length() - 4) : iban;
        return new BenachrichtigungEintragDto(TYP + ":" + b.getId(), TYP, "Neue Bankverbindung bei " + name,
                "IBAN endet auf " + ende + " – bitte beim Lieferanten telefonisch prüfen",
                b.getErstelltAm() == null ? "" : b.getErstelltAm().toString(),
                lieferantId == null ? "/lieferanten" : "/lieferanten?lieferantId=" + lieferantId + "&tab=bankverbindungen");
    }
}
