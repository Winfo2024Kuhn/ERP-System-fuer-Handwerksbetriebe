package org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument;

import lombok.Data;
import org.example.kalkulationsprogramm.dto.Skonto.SkontoZusageDto;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.domain.SteuerartVorschlagGrund;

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
    /** Gespeicherter Steuersatz als Anteil, z. B. 0.19; nie {@code null} (Rückfall: Satz der Steuerart). */
    private BigDecimal mwstSatz;
    private Steuerart steuerart;
    /** Pflichthinweis unter der Summe; {@code null} bei Regelbesteuerung. */
    private String steuerHinweis;
    /** Nur im Einzelabruf: Steuerart, auf die sich das Dokument umstellen lässt; sonst {@code null}. */
    private Steuerart steuerartVorschlag;
    /** Woher der Vorschlag kommt; {@code null} ohne Vorschlag. */
    private SteuerartVorschlagGrund steuerartVorschlagGrund;
    /** Nur im Einzelabruf: warum das Umstellen trotz Vorschlag nicht geht; sonst {@code null}. */
    private String steuerartSperrgrund;
    /** Nur im Einzelabruf: Schalter „Bauleistung an Baubetrieb (§ 13b)“; {@code null} = kein Schalter. */
    private BauleistungDto bauleistung;
    private BigDecimal mwstBetrag;
    private Integer abschlagsNummer;
    private Integer zahlungszielTage;
    /** Skonto; beide {@code null} = keines. */
    private BigDecimal skontoProzent;
    private Integer skontoTage;
    /** Was dem Kunden im Vorgang zugesagt ist; nur beim Abruf eines einzelnen Dokuments, sonst {@code null}. */
    private SkontoZusageDto skontoZusage;
    /** Tag oder Beginn der Arbeiten; {@code null} = nichts eingetragen. */
    private LocalDate leistungsdatum;
    /** Ende der Arbeiten; {@code null} = einzelner Tag. */
    private LocalDate leistungsdatumBis;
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

    /**
     * Was der Nutzer nach dem Buchen oder Stornieren einer Gutschrift wissen muss, z. B. dass die Rechnung jetzt mit
     * Nachlass bezahlt ist; sonst {@code null}.
     */
    private String hinweis;
}
