package org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument;

import lombok.Data;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Response DTO für Ausgangs-Geschäftsdokumente.
 */
@Data
public class AusgangsGeschaeftsDokumentResponseDto {
    private Long id;
    private String dokumentNummer;
    private AusgangsGeschaeftsDokumentTyp typ;
    private LocalDate datum;
    private String betreff;
    private String htmlInhalt;
    private String positionenJson;

    // Beträge
    private BigDecimal betragNetto;
    private BigDecimal betragBrutto;
    private BigDecimal mwstSatz;
    private BigDecimal mwstBetrag;
    private Integer abschlagsNummer;
    private Integer zahlungszielTage;
    private LocalDate versandDatum;

    // Status
    private boolean gebucht;
    private LocalDate gebuchtAm;
    private boolean storniert;
    private LocalDate storniertAm;
    private boolean digitalAngenommen;
    private boolean bearbeitbar;

    /** Wie oft ein älterer Stand zurückgeholt wurde; der Editor schickt ihn beim Speichern zurück. */
    private int wiederherstellungsZaehler;

    // Projekt
    private Long projektId;
    private String projektBauvorhaben;
    private String projektnummer;

    // Anfrage
    private Long anfrageId;

    // Kunde (für Rechnungsadresse)
    private Long kundeId;
    private String kundennummer;
    private String kundenName;
    private String rechnungsadresse;
    /** Nur gesetzt wenn der User die Adresse manuell überschrieben hat. */
    private String rechnungsadresseOverride;

    // Vorgänger
    private Long vorgaengerId;
    private String vorgaengerNummer;

    // Ersatz nach Storno („Neue Rechnung aus Storno“), sonst null
    /** Am neuen Entwurf: die stornierte Rechnung, die er ersetzt. */
    private Long ersatzFuerId;
    private String ersatzFuerNummer;
    /** An der stornierten Rechnung: die Rechnung, die sie ersetzt. */
    private Long ersetztDurchId;
    private String ersetztDurchNummer;

    // Ersteller
    private Long erstelltVonId;
    private String erstelltVonName;

    /**
     * Direkter PDF-URL — wird derzeit nur für virtuelle Mahn-Einträge gesetzt,
     * weil die in {@code ProjektGeschaeftsdokument} liegen und nicht über den
     * Standard-Endpoint {@code /api/ausgangs-dokumente/{id}/pdf} erreichbar
     * sind. Frontend nutzt das Feld für die PDF-Vorschau.
     */
    private String pdfUrl;
}
