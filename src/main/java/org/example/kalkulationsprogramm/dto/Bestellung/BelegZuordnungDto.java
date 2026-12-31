package org.example.kalkulationsprogramm.dto.Bestellung;

import org.example.kalkulationsprogramm.dto.BelegDto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Zeile in „Kosten zuordnen“ unter Bestellungen für einen Beleg ohne Lieferanten-Dokument. */
public class BelegZuordnungDto {
    public Long id;
    public String belegNummer;
    public LocalDate belegDatum;
    public String beschreibung;
    public BigDecimal betragNetto;
    public BigDecimal betragBrutto;
    public String lieferantName;
    public String originalDateiname;
    public String mimeType;
    public String pdfUrl;
    /** Vorschlag für die Kostenstelle oder {@code null}; wird nie von selbst gespeichert. */
    public BelegDto.VorschlagDto vorschlagKostenstelle;
    /** Bar bezahlt: Der Beleg gehört in die Kasse, sonst unter „Belege“. */
    public boolean bar;
    /** Kassenbon statt Rechnung: wird nie zum Lieferanten-Dokument. */
    public boolean kassenbon;
}
