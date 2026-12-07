package org.example.kalkulationsprogramm.dto.bgbescheid;

import java.math.BigDecimal;

/**
 * Ein Jahr der Übersicht „Unfallversicherung“.
 *
 * @param lohnsummeErp         Summe Bruttolohn aller Lohnabrechnungen des Jahres im ERP (0 ohne Abrechnungen)
 * @param hochgerechnetProzent Satz, der ohne den Bescheid dieses Jahres gälte (nächstliegender anderer
 *                             Bescheid, sonst eigener Satz, Gewerk oder 0)
 * @param hochgerechnetBeitrag lohnsummeErp × hochgerechnetProzent ÷ 100, auf Cent
 * @param bescheid             der Bescheid des Jahres; {@code null} ohne
 */
public record BgBeitragsJahrDto(int jahr, BigDecimal lohnsummeErp, BigDecimal hochgerechnetProzent,
        BigDecimal hochgerechnetBeitrag, BgBescheidDto bescheid) {
}
