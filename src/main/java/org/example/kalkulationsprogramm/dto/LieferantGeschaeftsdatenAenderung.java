package org.example.kalkulationsprogramm.dto;

/**
 * Geschäftsdaten-Teil von {@code PUT /api/lieferant-dokumente/{id}}
 * (JSON-Feld {@code geschaeftsdaten}). Datumswerte als ISO-Text (JJJJ-MM-TT).
 *
 * <p>Ohne {@code zahlungsangabenVollstaendig} gilt {@code null} = unverändert.
 * Mit {@code zahlungsangabenVollstaendig = true} schickt der Aufrufer alle
 * Zahlungsangaben (zahlungsziel, nettoTage, skontoTage, skontoProzent,
 * zahlungsart, bezahltAm, tatsaechlichGezahlt, mitSkonto, mwstSatz);
 * {@code null} bzw. leerer Text löscht sie. Übernahme und Prüfung:
 * {@code service.LieferantGeschaeftsdatenUebernahme}.
 */
public class LieferantGeschaeftsdatenAenderung {
    // Grunddaten
    public String dokumentNummer;
    public String dokumentDatum;
    public String liefertermin;

    // Beträge
    public Double betragNetto;
    public Double betragBrutto;
    public Double mwstSatz;

    // Referenzen
    public String referenzNummer;
    public String bestellnummer;
    public String zahlungsart;

    // Zahlungsziel
    public String zahlungsziel;

    // Skonto-Konditionen
    public Integer skontoTage;
    public Double skontoProzent;
    public Integer nettoTage;

    // Zahlungsstatus
    public Boolean bezahlt;
    public String bezahltAm;
    public Double tatsaechlichGezahlt;
    public Boolean mitSkonto;

    /** Siehe Klassenkommentar: {@code true} = alle Zahlungsangaben 1:1, leer = löschen. */
    public Boolean zahlungsangabenVollstaendig;
}
