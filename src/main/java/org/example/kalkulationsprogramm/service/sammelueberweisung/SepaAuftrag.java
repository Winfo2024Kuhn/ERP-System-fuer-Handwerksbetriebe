package org.example.kalkulationsprogramm.service.sammelueberweisung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Inhalt einer SEPA-Sammelüberweisung (pain.001): ein Auftraggeberkonto, ein Ausführungsdatum,
 * eine Überweisung je Rechnung. Die Texte sind schon auf den SEPA-Zeichensatz gebracht ({@link SepaText}).
 *
 * @param nachrichtId eindeutige Kennung der Datei (≤ 35 Zeichen, MsgId; die PmtInfId hängt „-1“ an)
 * @param auftraggeberBic BIC des eigenen Kontos oder {@code null} (dann „NOTPROVIDED“)
 */
public record SepaAuftrag(String nachrichtId, LocalDateTime erstelltAm, LocalDate ausfuehrungsdatum,
        String auftraggeberName, String auftraggeberIban, String auftraggeberBic, List<Ueberweisung> ueberweisungen) {

    /**
     * @param endeZuEndeId Kennung je Überweisung, die der Empfänger sieht (≤ 35 Zeichen)
     * @param bic BIC des Empfängers oder {@code null}
     */
    public record Ueberweisung(String endeZuEndeId, BigDecimal betrag, String empfaengerName, String iban,
            String bic, String verwendungszweck) {
    }
}
