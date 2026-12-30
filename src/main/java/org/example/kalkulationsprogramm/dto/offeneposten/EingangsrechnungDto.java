package org.example.kalkulationsprogramm.dto.offeneposten;

import java.time.LocalDate;
import java.util.List;

/**
 * Eine Eingangsrechnung in den Offenen Posten ({@code GET /api/offene-posten/eingang}, Antworten von
 * Bezahlt/Genehmigen). Gebaut nur von {@code service/offeneposten/EingangsrechnungAnzeige}.
 */
public class EingangsrechnungDto {
    public Long id;
    public Long dokumentId;
    public Long lieferantId;
    public String lieferantName;
    public String dokumentNummer;
    public LocalDate dokumentDatum;
    public LocalDate zahlungsziel;
    public Double betragNetto;
    public Double betragBrutto;
    public boolean bezahlt;
    public LocalDate bezahltAm;
    public boolean bereitsGezahlt;
    public String zahlungsart;
    public String dateiname;
    public String pdfUrl;
    /**
     * Download der Original-XML einer E-Rechnung (wie {@code LieferantDokumentDto.Response}) –
     * {@code null}, wenn zum Beleg keine XML gespeichert ist.
     */
    public String originalXmlUrl;
    /** {@code true}: Das angezeigte PDF hat das Programm aus der XML erzeugt (Lesefassung). */
    public boolean lesefassung;
    public boolean ueberfaellig;
    public boolean genehmigt;
    /** Recht „Rechnungen genehmigen“ (gilt auch für Bankverbindung bestätigen). */
    public boolean darfGenehmigen;

    // Gutschriften-Hierarchie
    public String referenzNummer;
    public String typ; // RECHNUNG oder GUTSCHRIFT

    // Skonto-Felder
    public Integer skontoTage;
    public Double skontoProzent;
    public Integer nettoTage;
    public LocalDate skontoFrist;
    public Integer skontoVerbleibendeTage; // Positive = noch Zeit, Negative = abgelaufen
    public boolean skontoAbgelaufen;
    /** Tatsächlich gezahlter Bruttobetrag (Issue #545); {@code null} = nicht bezahlt. */
    public Double tatsaechlichGezahlt;
    /** Weniger als der Bruttobetrag gezahlt (Skonto oder Kürzung). */
    public boolean mitSkonto;
    /** Das Programm hat einen Betrag mit Skonto nur vorgeschlagen: „Betrag bestätigen“ zeigen. */
    public boolean gezahltBestaetigen;
    /**
     * Vorbelegung für „Wie viel hast du bezahlt?“: Skonto-Betrag, wenn die Frist heute noch läuft, sonst
     * brutto; bei Gutschriften {@code null}.
     */
    public Double vorschlagGezahltBrutto;
    /** Bruttobetrag minus Skonto, unabhängig von der Frist; ohne Skonto und bei Gutschriften {@code null}. */
    public Double betragMitSkonto;
    /** {@code null} = kann in die Sammelüberweisung, sonst ein fester Satz aus {@code UeberweisungsPruefung}. */
    public String ueberweisungSperrgrund;
    /**
     * Ware fehlt oder ist reklamiert; {@code null} = nichts bekannt. Steht hier auch, wenn {@code ueberweisungSperrgrund}
     * einen anderen Grund nennt, z. B. „Noch nicht genehmigt“.
     */
    public ZurueckgestelltDto zurueckgestellt;

    /**
     * „Bitte prüfen“: fehlende oder unstimmige Angaben, nie {@code null}, leer = alles da
     * (feste Texte aus {@code EingangsrechnungPruefhinweise}).
     */
    public List<String> fehlendeAngaben = List.of();
}
