package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ehegattengehalt auszahlen ({@code /api/buchhaltung/kasse/ehegattengehalt}). Monate immer als JJJJ-MM. */
public final class EhegattengehaltDto {

    private EhegattengehaltDto() {
    }

    /** Woher das fehlende Bargeld kommt. */
    public enum FehlbetragQuelle {
        EIGENES_GELD,
        VON_DER_BANK
    }

    /** @param fehlbetragQuelle nur nötig, wenn das Geld in der Kasse nicht reicht */
    public record Uebergabe(String monat, LocalDate datum, FehlbetragQuelle fehlbetragQuelle) {
    }

    public record Ueberweisung(String monat, LocalDate datum) {
    }

    /** @param ausgleichBeleg Buchung über das fehlende Geld oder {@code null}, wenn die Kasse gereicht hat */
    public record Uebergeben(BelegDto.Response lohnBeleg, BelegDto.Response ausgleichBeleg, BigDecimal neuerBestand) {
    }
}
