package org.example.kalkulationsprogramm.dto.AusgangsDokumentStand;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsDokumentStandArt;
import org.example.kalkulationsprogramm.domain.Steuerart;

/**
 * Ein Stand im Verlauf eines Ausgangsdokuments.
 *
 * @param bearbeitetVon             Anzeigenamen derer, die seit dem vorigen Stand gespeichert haben
 * @param steuerart                 Umsatzsteuer dieses Stands (nicht die des heutigen Dokuments), nie {@code null}
 * @param aenderungen               Sätze gegenüber dem vorigen Stand („Preis Pos. 2: 120,00 € → 95,00 €“)
 * @param wiederhergestelltAusNummer gesetzt, wenn seit dem vorigen Stand dieser Stand zurückgeholt wurde
 * @param aktuell                   Inhalt gleicht dem aktuellen Dokumentinhalt
 * @param pdfVorhanden              das PDF dieses Exports liegt noch vor ({@code …/staende/{standId}/pdf})
 */
public record StandEintragDto(Long id, int nummer, AusgangsDokumentStandArt art, LocalDateTime festgehaltenAm,
        String festgehaltenVon, List<String> bearbeitetVon, BigDecimal betragNetto, Steuerart steuerart,
        List<String> aenderungen, Integer wiederhergestelltAusNummer, boolean aktuell, boolean pdfVorhanden) {
}
