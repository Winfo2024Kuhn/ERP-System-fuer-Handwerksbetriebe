package org.example.kalkulationsprogramm.dto;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;

/**
 * Empfängerkonto, das beim Auslesen einer Eingangsrechnung gefunden wurde. Geht mit der Vorschau an den
 * Import-Dialog und kommt beim Speichern zurück – als ungeprüfter Vorschlag: IBAN-Prüfung und Anlegen
 * (immer unbestätigt) macht erst der {@code BankverbindungAbgleich}.
 *
 * @param quelle KI, ZUGFERD oder XRECHNUNG
 */
public record BankkontoDto(String iban, String bic, String kontoinhaber, String quelle) {

    /** {@code null} bleibt {@code null}. */
    public static BankkontoDto von(GelesenesBankkonto konto) {
        return konto == null ? null
                : new BankkontoDto(konto.iban(), konto.bic(), konto.kontoinhaber(), konto.quelle().name());
    }

    /** {@code null} ohne IBAN. Wirft nie: eine unbekannte Quelle und „HAND“ zählen als KI. */
    public static GelesenesBankkonto alsGelesen(BankkontoDto dto) {
        return dto == null ? null
                : GelesenesBankkonto.vonWennIban(dto.iban(), dto.bic(), dto.kontoinhaber(), quelleVon(dto.quelle()));
    }

    private static BankverbindungQuelle quelleVon(String wert) {
        for (BankverbindungQuelle quelle : BankverbindungQuelle.values()) {
            if (quelle != BankverbindungQuelle.HAND && quelle.name().equals(wert)) {
                return quelle;
            }
        }
        return BankverbindungQuelle.KI;
    }
}
