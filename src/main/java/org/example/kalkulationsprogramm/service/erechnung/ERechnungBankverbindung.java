package org.example.kalkulationsprogramm.service.erechnung;

import java.util.Optional;

import org.example.kalkulationsprogramm.util.SicheresXml;

/**
 * Das Empfängerkonto (IBAN, BIC, Kontoinhaber) einer E-Rechnungs-XML (CII und UBL) für den
 * Bankverbindungs-Abgleich beim Lieferanten (Issue #546). Liest über {@link ERechnungLeser}, damit es
 * dieselben Felder sind wie in der Lesefassung. Rein, ohne Spring; XXE-sicher über {@link SicheresXml}.
 *
 * @param iban IBAN ohne Leerzeichen (ungeprüft – die Prüfziffer prüft der Abgleich)
 * @param bic BIC oder {@code null}
 * @param kontoinhaber Kontoinhaber oder {@code null}
 */
public record ERechnungBankverbindung(String iban, String bic, String kontoinhaber) {

    /** Leer, wenn die XML nicht sicher lesbar ist, keine E-Rechnung ist oder keine IBAN nennt. */
    public static Optional<ERechnungBankverbindung> ausXml(String xmlInhalt) {
        if (xmlInhalt == null || xmlInhalt.isBlank() || xmlInhalt.length() > AnhangPaarung.MAX_XML_BYTES) {
            return Optional.empty();
        }
        try {
            ERechnungInhalt inhalt = ERechnungLeser.lies(SicheresXml.parse(xmlInhalt).getDocumentElement());
            if (inhalt == null || inhalt.zahlung() == null) {
                return Optional.empty();
            }
            ERechnungInhalt.Zahlung zahlung = inhalt.zahlung();
            String iban = zahlung.iban() == null ? null : zahlung.iban().replace(" ", "");
            return iban == null || iban.isBlank() ? Optional.empty()
                    : Optional.of(new ERechnungBankverbindung(iban, zahlung.bic(), zahlung.kontoinhaber()));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }
}
