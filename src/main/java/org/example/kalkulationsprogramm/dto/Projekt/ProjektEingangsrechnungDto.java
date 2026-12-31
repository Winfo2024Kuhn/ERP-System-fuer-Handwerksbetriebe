package org.example.kalkulationsprogramm.dto.Projekt;

import org.example.kalkulationsprogramm.dto.Bestellung.Verbindung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Zeile „Eingangsrechnungen“ am Projekt: ein Lieferanten-Dokument oder ein Beleg, der Kosten auf dem Projekt hat. */
public class ProjektEingangsrechnungDto {
    public Long id;
    /** Leer, wenn die Kosten an einem Beleg ohne Lieferanten-Dokument hängen; dann steht {@link #belegId}. */
    public Long dokumentId;
    public Long belegId;
    public Long geschaeftsdokumentId; // Für Zuordnung aufheben
    public String dokumentNummer;
    public String dateiname;
    public LocalDate dokumentDatum;
    public BigDecimal gesamtbetrag;
    public Integer prozent;
    public BigDecimal berechneterBetrag;
    public String beschreibung;
    public Long lieferantId;
    public String lieferantName;
    /** Leer, wenn der Aufrufer die Datei nicht sehen darf. */
    public String pdfUrl;
    public String zugeordnetVonName;
    public LocalDateTime zugeordnetAm;
    // Alle Zuordnungen dieses Dokuments (Projektanteile + Kostenstellen)
    public List<AnteilDto> alleZuordnungen;
    // Dokumentenkette (ganze Kette, leer wenn nur die Rechnung selbst)
    public List<DokumentKetteRefDto> dokumentenKette;
    // Verknüpfungen innerhalb der Kette (von = Nachfolger, zu = Vorgänger)
    public List<Verbindung> dokumentenKetteVerbindungen = new ArrayList<>();

    public static class AnteilDto {
        public Long projektId;
        public String projektName;
        public String projektNummer;
        public Long kostenstelleId;
        public String kostenstelleName;
        public Integer prozent;
        public BigDecimal berechneterBetrag;
        public String beschreibung;
        public String zugeordnetVonName;
        public LocalDateTime zugeordnetAm;
    }

    public static class DokumentKetteRefDto {
        public Long id;
        public String typ;
        public String dokumentNummer;
        public LocalDate dokumentDatum;
        public BigDecimal betragNetto;
        public BigDecimal betragBrutto;
        public LocalDate eingangsDatum;
        public String dateiname;
        public boolean ausgeblendet;
        public String pdfUrl;
    }
}
