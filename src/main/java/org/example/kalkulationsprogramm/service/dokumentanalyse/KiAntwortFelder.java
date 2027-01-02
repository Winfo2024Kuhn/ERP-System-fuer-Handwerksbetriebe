package org.example.kalkulationsprogramm.service.dokumentanalyse;

import tools.jackson.databind.JsonNode;

/** Einzelne Felder einer KI-Antwort lesen, gleich für Vorschau, Speichern und Preisübernahme. */
public final class KiAntwortFelder {

    private KiAntwortFelder() {
    }

    public static String textOderNull(JsonNode pos, String feld) {
        if (pos == null || !pos.has(feld) || pos.get(feld).isNull()) {
            return null;
        }
        String wert = pos.get(feld).asString("");
        return wert == null || wert.isBlank() ? null : wert.trim();
    }

    static String normalizeZahlungsart(String zahlungsart) {
        if (zahlungsart == null || zahlungsart.isBlank()) {
            return null;
        }

        String normalized = zahlungsart.trim().toUpperCase()
                .replace('-', '_')
                .replace(' ', '_')
                .replace(".", "");

        return switch (normalized) {
            case "VORAUSKASSE", "VORKASSE", "PREPAID", "PREPAYMENT" -> "VORAUSKASSE";
            case "SEPA_LASTSCHRIFT", "LASTSCHRIFT", "SEPA", "SEPA_DIRECT_DEBIT", "DIRECT_DEBIT",
                    "BANKEINZUG", "LASTSCHRIFTEINZUG", "EINZUGSERMACHTIGUNG" -> "SEPA_LASTSCHRIFT";
            case "KREDITKARTE", "CREDIT_CARD", "MASTERCARD", "VISA",
                    "KARTENZAHLUNG", "KARTENZAHLG", "EC_KARTE", "EC", "GIROCARD",
                    "MAESTRO", "V_PAY", "DEBITKARTE", "DEBIT_CARD" -> "KREDITKARTE";
            case "PAYPAL" -> "PAYPAL";
            case "AMAZON_PAY", "AMAZONPAY" -> "AMAZON_PAY";
            case "UEBERWEISUNG", "ÜBERWEISUNG", "BANK_TRANSFER", "TRANSFER" -> "UEBERWEISUNG";
            case "BAR", "BARZAHLUNG", "CASH" -> "BAR";
            case "SONSTIGE", "SONSTIG", "OTHER" -> "SONSTIGE";
            default -> "SONSTIGE";
        };
    }
}
