package org.example.kalkulationsprogramm.dto.Projekt;

import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.dto.dateistaende.DokumentMitStaenden;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class ProjektDokumentResponseDto implements DokumentMitStaenden {
    private Long id;
    private String originalDateiname;
    /** Name auf dem Server (UUID + Endung), Schlüssel für die früheren Stände. */
    private String gespeicherterDateiname;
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
    /** Skonto der Rechnung; ohne Skonto sind die Felder leer und {@link #skontoAbgelaufen} false. */
    private BigDecimal skontoProzent;
    private Integer skontoTage;
    /** Letzter Tag mit Skonto. */
    private LocalDate skontoFrist;
    private boolean skontoAbgelaufen;
    /** Offener Betrag minus Skonto, auch nach der Frist. */
    private BigDecimal betragMitSkonto;
    /** Tag des Geldeingangs; null bei bezahlt = „Datum unbekannt“ oder erledigt ohne Zahlung. */
    private LocalDate bezahltAm;
    private BigDecimal gezahltBrutto;
    /** Was der Kunde weniger gezahlt hat als offen war; null = nichts. */
    private BigDecimal abzugBrutto;
    private BigDecimal abzugNetto;
    private BigDecimal abzugSteuer;
    private KundenabzugArt abzugArt;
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

    /** Frühere Stände: passende Dateiart bzw. eingeschaltet. Nur in Dokumentliste und Antwort beim Hochladen. */
    private boolean staendeMoeglich;
    private boolean staendeAktiv;
}

