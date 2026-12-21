package org.example.kalkulationsprogramm.domain;

/**
 * Bankverbindung, wie sie auf einer eingelesenen Rechnung stand (ungeprüft). Transportiert von der
 * Analyse (ZUGFeRD, XRechnung, KI) bis zum Abgleich mit den Bankverbindungen des Lieferanten
 * ({@code service/lieferantbankverbindung/BankverbindungAbgleich}).
 */
public record GelesenesBankkonto(String iban, String bic, String kontoinhaber, BankverbindungQuelle quelle) {

    /** {@code null}, wenn keine IBAN gelesen wurde. */
    public static GelesenesBankkonto vonWennIban(String iban, String bic, String kontoinhaber,
            BankverbindungQuelle quelle) {
        return iban == null || iban.isBlank() ? null : new GelesenesBankkonto(iban, bic, kontoinhaber, quelle);
    }
}
