package org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO zum Aktualisieren eines bestehenden Dokuments.
 */
@Data
public class AusgangsGeschaeftsDokumentUpdateDto {
    private LocalDate datum;
    private String betreff;
    private BigDecimal betragNetto;
    private Integer zahlungszielTage;
    /** Skonto an oder aus; leer = Stand bleibt. {@code true} verlangt Prozent und Tage. */
    private Boolean skontoAktiv;
    private BigDecimal skontoProzent;
    private Integer skontoTage;
    /** {@code true} = darf schlechter sein als dem Kunden zugesagt; sonst 409. */
    private Boolean skontoAbweichungBestaetigt;
    /** Tag oder Beginn der Arbeiten. Der gesendete Wert gilt immer: {@code null} löscht den Eintrag. */
    private LocalDate leistungsdatum;
    /** Ende der Arbeiten; {@code null} = einzelner Tag. Der gesendete Wert gilt immer. */
    private LocalDate leistungsdatumBis;
    private String htmlInhalt;
    private String positionenJson;

    // Rechnungsadresse-Override (nur für dieses Dokument, ändert nicht Kundenstamm)
    private String rechnungsadresseOverride;

    /**
     * Optional: der Wiederherstellungs-Zähler, den der Editor beim Laden bekam. Weicht er vom
     * gespeicherten ab, wurde das Dokument inzwischen zurückgesetzt → 409. Ohne Wert keine Prüfung.
     */
    private Integer wiederherstellungsZaehler;
}
