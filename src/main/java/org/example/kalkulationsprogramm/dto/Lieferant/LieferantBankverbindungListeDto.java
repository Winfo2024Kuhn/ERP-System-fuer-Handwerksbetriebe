package org.example.kalkulationsprogramm.dto.Lieferant;

import java.util.List;

/**
 * Bankverbindungen eines Lieferanten (höchstens 50, ohne Seiten) und ob der Aufrufer bestätigen darf
 * (Recht „Rechnungen genehmigen“).
 */
public record LieferantBankverbindungListeDto(List<LieferantBankverbindungDto> eintraege, boolean darfBestaetigen) {
}
