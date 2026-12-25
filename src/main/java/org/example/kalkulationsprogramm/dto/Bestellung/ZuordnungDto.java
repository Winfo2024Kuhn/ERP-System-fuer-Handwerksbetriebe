package org.example.kalkulationsprogramm.dto.Bestellung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Eine gespeicherte Zuordnung zu Projekt oder Kostenstelle. */
public class ZuordnungDto {
    public Long id;
    public String quelle;
    public Long projektId;
    public String projektName;
    /** Auftragsnummer des Projekts, sonst {@code null} (auch bei Kostenstellen). */
    public String projektAuftragsnummer;
    /** Kundenname des Projekts, sonst {@code null} (auch bei Kostenstellen). */
    public String projektKunde;
    public Long kostenstelleId;
    public String kostenstelleName;
    public BigDecimal betrag;
    public BigDecimal prozentanteil;
    public String beschreibung;
    public LocalDateTime zugeordnetAm;
    public String zugeordnetVonName;

    // Kostenstreckung (periodische Gemeinkosten über mehrere Jahre)
    public Integer streckungJahre;
    public Integer streckungStartJahr;
    public BigDecimal jahresanteil;

    // Extra Info
    public String lieferantName;
    public String bestellnummer;
    public LocalDate dokumentDatum;
    public Long geschaeftsdokumentId;
    public Long dokumentId;
    public Long belegId;
}
