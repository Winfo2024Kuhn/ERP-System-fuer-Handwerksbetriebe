package org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument;

import lombok.Data;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO zum Erstellen eines neuen Ausgangs-Geschäftsdokuments.
 * Bewusst ohne Ersteller: Der kommt aus der Anmeldung (GoBD-Audit).
 */
@Data
public class AusgangsGeschaeftsDokumentErstellenDto {
    private AusgangsGeschaeftsDokumentTyp typ;
    private LocalDate datum;
    private String betreff;
    private BigDecimal betragNetto;
    private Integer zahlungszielTage;
    /** Skonto an oder aus; leer = wie im Vorgänger, sonst Vorgabe des Kunden. {@code true} verlangt Prozent und Tage. */
    private Boolean skontoAktiv;
    private BigDecimal skontoProzent;
    private Integer skontoTage;
    /** {@code true} = darf schlechter sein als dem Kunden zugesagt; sonst 409. */
    private Boolean skontoAbweichungBestaetigt;
    /** Tag oder Beginn der Arbeiten; {@code null} = nichts eingetragen. */
    private LocalDate leistungsdatum;
    /** Ende der Arbeiten; {@code null} = einzelner Tag. */
    private LocalDate leistungsdatumBis;
    private String htmlInhalt;
    private String positionenJson;

    // Verknüpfungen
    private Long projektId;
    private Long anfrageId;
    private Long kundeId;
    private Long vorgaengerId;

    // Rechnungsadresse-Override (nur für dieses Dokument, ändert nicht Kundenstamm)
    private String rechnungsadresseOverride;
}
