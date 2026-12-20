package org.example.kalkulationsprogramm.dto.Lieferant;

/** Anlegen/Ändern einer Bankverbindung; geprüft von {@code LieferantBankverbindungEingabe}. */
public record LieferantBankverbindungRequestDto(String iban, String bic, String kontoinhaber, String bankName,
        Boolean standard) {
}
