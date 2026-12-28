package org.example.kalkulationsprogramm.dto.Projekt;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class ProjektDokumentResponseDto {
    private Long id;
    private String originalDateiname;
    private String dateityp;
    private String url;
    /** Verkleinertes Vorschaubild (max. 300 px) für die Kachelansicht. */
    private String thumbnailUrl;
    private String netzwerkPfad;
    private String dokumentGruppe;
    private LocalDate uploadDatum;
    private LocalDate emailVersandDatum;

    private String anrede;
    private String rechnungsnummer;
    private LocalDate rechnungsdatum;
    private LocalDate faelligkeitsdatum;
    private String geschaeftsdokumentart; // Rechnung, Anfrage, Auftragsbestätigung, Mahnung
    private String mahnstufe;
    private Long referenzDokumentId;
    private String referenzDokumentNummer;
    private boolean mahnung;
    private BigDecimal rechnungsbetrag;
    /** Brutto der gebuchten Kunden-Gutschriften zu dieser Rechnung (Issue #223), 0 = keine. */
    private BigDecimal gutgeschrieben;
    /** Rechnungsbetrag minus Gutschriften; null ohne Rechnungsbetrag. */
    private BigDecimal offenerBetrag;
    private boolean bezahlt;
    /** Mahnung ohne E-Mail-Adresse: wird gedruckt und per Post verschickt. */
    private boolean perPost;
    /** Tag des ersten Drucks einer Mahnung per Post; null = noch nicht gedruckt. */
    private LocalDate gedrucktAm;
    private Long projektId;
    private String projektAuftragsnummer;
    private String projektKunde;
    private String projektKategorie;
    
    // Lieferant Zuordnung
    private Long lieferantId;
    private String lieferantenname;
    
    // Upload-Tracking: Wer hat das Dokument hochgeladen?
    private String uploadedByVorname;
    private String uploadedByNachname;
}

