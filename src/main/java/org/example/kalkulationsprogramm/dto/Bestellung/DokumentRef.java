package org.example.kalkulationsprogramm.dto.Bestellung;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferungStand;

/**
 * Ein Lieferanten-Dokument in einer Kette der Bestellübersicht.
 */
public class DokumentRef {
    public Long id;
    public LieferantDokumentTyp typ;
    public String dokumentNummer;
    public LocalDate dokumentDatum;
    public Double betragBrutto;
    public Double betragNetto;
    public LocalDate liefertermin;
    /** Wann das Dokument ins System kam – Ersatz, wenn kein Belegdatum erkannt wurde. */
    public LocalDate eingangsDatum;
    /** Von Hand abgelegt („Ablegen“) – gehört trotzdem zur Kette. */
    public boolean ausgeblendet;
    /** Hat schon Projekt- oder Kostenstellen-Anteile (auch die automatische Standard-Kostenstelle). */
    public boolean zugeordnet;
    /** Als Lagerbestellung markiert – braucht keine Projekt-Zuordnung. */
    public boolean lagerbestellung;
    /** Als bezahlt markiert (Haken „Bezahlt“ in den Offenen Posten). */
    public boolean bezahlt;
    /** Anzahl ausgelesener Positionen (0 = keine erkannt); {@code null} = in dieser Antwort nicht geladen. */
    public Integer positionenAnzahl;
    /** Nur bei Lieferscheinen; {@code null}, wenn niemand kontrolliert hat und der Betrieb das auch nicht will. */
    public LieferungStand lieferungStand;
    /** Die direkt neuere Fassung in derselben Kette ({@code service/fassung/Fassungen}); {@code null} = dieser gilt. */
    public Long ersetztDurchId;
    /** Jemand hat die Ersetzung bestätigt. {@code false} bei gleicher Nummer: Da gibt es nichts rückgängig zu machen. */
    public boolean ersetzungBestaetigt;
    public String dateiname;
    public String pdfUrl;
}
