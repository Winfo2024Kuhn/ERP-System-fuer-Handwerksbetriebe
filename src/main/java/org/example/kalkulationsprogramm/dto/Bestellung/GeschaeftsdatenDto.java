package org.example.kalkulationsprogramm.dto.Bestellung;

import org.example.kalkulationsprogramm.dto.BelegDto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Eckdaten eines Dokuments oder Belegs für das Zuordnungs-Fenster. */
public class GeschaeftsdatenDto {
    public Long id;
    /** Dokumentart als Enum-Name; bei {@code GUTSCHRIFT} sind die Beträge negativ. */
    public String dokumentTyp;
    public String dokumentNummer;
    public LocalDate dokumentDatum;
    public BigDecimal betragNetto;
    public BigDecimal betragBrutto;
    /** Immer als Anteil (0,19), auch bei Belegen, die Prozent speichern. */
    public BigDecimal mwstSatz;
    public LocalDate liefertermin;
    public String bestellnummer;
    public Long lieferantId;
    public String lieferantName;
    public Boolean istLagerbestellung;
    /** Vorschlag für die Kostenstelle, nur bei Belegen und Dokumenten aus einem Scan; wird nie von selbst gespeichert. */
    public BelegDto.VorschlagDto vorschlagKostenstelle;
}
