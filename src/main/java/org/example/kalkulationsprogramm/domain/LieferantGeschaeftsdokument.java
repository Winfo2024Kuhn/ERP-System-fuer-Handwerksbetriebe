package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;

/**
 * Geschäftsmetadaten für Lieferanten-Dokumente.
 * Erweitert LieferantDokument um strukturierte Daten wie Dokumentnummer,
 * Beträge, Liefertermin etc.
 * Diese Daten werden primär durch KI-Analyse extrahiert.
 */
@Getter
@Setter
@Entity
@Table(name = "lieferant_geschaeftsdokument")
public class LieferantGeschaeftsdokument {

    @Id
    private Long id; // = LieferantDokument.id

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "id")
    private LieferantDokument dokument;

    // Basis-Metadaten
    @Column(length = 50)
    private String dokumentNummer; // z.B. RE-2024-001

    private LocalDate dokumentDatum;

    @Column(precision = 12, scale = 2)
    private BigDecimal betragNetto;

    @Column(precision = 12, scale = 2)
    private BigDecimal betragBrutto;

    @Column(precision = 5, scale = 4)
    private BigDecimal mwstSatz; // z.B. 0.19 für 19%

    // Lieferanten-spezifische Felder
    private LocalDate liefertermin;

    @Column(length = 50)
    private String bestellnummer; // Unsere Bestellnummer beim Lieferanten

    @Column(length = 50)
    private String referenzNummer; // Für Verknüpfung (z.B. AB-Nr auf Rechnung)

    // KI-Analyse Metadaten
    @Column(columnDefinition = "TEXT")
    private String aiRawJson; // Original JSON-Response der KI

    private Double aiConfidence; // Vertrauenswert 0.0 - 1.0

    private LocalDateTime analysiertAm;

    // Zahlungsstatus für Offene Posten
    private LocalDate zahlungsziel; // Fälligkeitsdatum

    /**
     * Die einzige Wahrheit für den Zahlstatus: {@code false} = steht in den
     * Offenen Posten. Entspricht dem Haken „Bereits bezahlt“ im Metadaten-Dialog
     * und „Bezahlt“ in den Offenen Posten. Ändern über
     * {@link #markiereAutomatischBezahlt(LocalDate)} bzw.
     * {@link #setzeBezahltVonHand(boolean)}, damit beide Flags zusammenpassen.
     */
    @Column(nullable = false)
    private Boolean bezahlt = false;

    private LocalDate bezahltAm; // Wann wurde bezahlt

    /**
     * Nur ein Hinweis: Das Programm hat die Zahlung selbst erkannt (Lieferant mit
     * „Zahlung im Voraus“, KI/ZUGFeRD erkennt Lastschrift, Kreditkarte, Amazon …).
     * Entscheidet nichts allein – ist es {@code true}, ist auch {@link #bezahlt}
     * {@code true}. Nimmt jemand den Haken „bezahlt“ heraus, wird es {@code false}.
     */
    private Boolean bereitsGezahlt = false;

    @Column(length = 50)
    private String zahlungsart; // Z. B. VORAUSKASSE, SEPA_LASTSCHRIFT, KREDITKARTE

    // Skonto-Konditionen (z.B. "8 TAGE 2% 30 TAGE NETTO")
    private Integer skontoTage; // Tage ab Rechnungsdatum für Skonto

    @Column(precision = 5, scale = 2)
    private BigDecimal skontoProzent; // z.B. 2.00 für 2%

    private Integer nettoTage; // Zahlungsziel in Tagen (z.B. 30)

    // Tatsächlich gezahlter Betrag (nach Skonto-Abzug)
    @Column(precision = 12, scale = 2)
    private BigDecimal tatsaechlichGezahlt;

    private Boolean mitSkonto = false; // true wenn Skonto genutzt wurde

    // Lagerbestellung-Flag (Bestellung ohne Projekt-Zuordnung)
    @Column(nullable = false)
    private Boolean lagerbestellung = false; // true = Lagerbestellung, keine Projekt-Zuordnung nötig

    private Boolean verifiziert = false; // true wenn strukturiert aus ZUGFeRD/XML
    private String datenquelle; // ZUGFERD, XML, AI

    @Column(nullable = false)
    private Boolean genehmigt = false; // Genehmigung durch eine Abteilung mit darfRechnungenGenehmigen

    /**
     * Flag für manuelle Prüfung erforderlich.
     * Wird gesetzt wenn die KI-Extraktion unvollständig war (Pflichtfelder fehlen).
     * Der User muss das Dokument manuell nachbearbeiten.
     */
    @Column(nullable = false)
    private Boolean manuellePruefungErforderlich = false;

    // Transient field to transport detected type from AI analysis to creation
    // service
    @Transient
    private LieferantDokumentTyp detectedTyp;

    /**
     * Transportiert die ausgelesenen Positionen von der Analyse bis zum
     * Speichern. {@code null} = nicht ausgelesen (bestehende Positionen
     * bleiben), leere Liste = das Dokument hat keine Positionen.
     */
    @Transient
    private java.util.List<AusgelesenePosition> ausgelesenePositionen;

    /**
     * Transportiert bei ZUGFeRD/XML den Typ, den die Datei selbst ausweist (TypeCode), von der
     * Analyse bis zur Preisübernahme nach dem Speichern ({@code service/preisuebernahme/}).
     * {@code null} = die Datei nennt keinen; dann wird kein Preis übernommen, auch wenn die
     * Anzeige „Rechnung“ rät ({@link #detectedTyp}). Bei der KI-Analyse bleibt das Feld leer,
     * dort zählt der von der KI erkannte Typ.
     */
    @Transient
    private LieferantDokumentTyp preisTyp;

    /**
     * {@code true}, sobald JPA den Datensatz aus der Datenbank geladen hat. Neu
     * angelegte Geschäftsdaten (auch nach dem Speichern in derselben Transaktion)
     * bleiben {@code false}.
     */
    @Transient
    @Getter(lombok.AccessLevel.NONE)
    @Setter(lombok.AccessLevel.NONE)
    private boolean ausDatenbankGeladen;

    @jakarta.persistence.PostLoad
    void beimLadenMerken() {
        this.ausDatenbankGeladen = true;
    }

    /**
     * Wurden diese Geschäftsdaten in diesem Vorgang neu angelegt (nicht aus der
     * Datenbank geladen)? Nur dann darf eine Automatik den Zahlstatus setzen.
     *
     * <p><b>Achtung:</b> Nach {@code persist}/{@code saveAndFlush} bleibt das Objekt
     * im ganzen Persistenzkontext (derselben Transaktion) „neu angelegt“ – auch ein
     * {@code findById} liefert dort dasselbe Objekt. Erst nach dem Neuladen (andere
     * Transaktion, {@code clear()}) ist es {@code false}. Deshalb nie
     * {@code new LieferantGeschaeftsdokument()} für eine bestehende ID bauen und
     * per {@code merge} speichern: Dieses Objekt gälte als neu, und die Automatik
     * könnte einen von Hand entfernten Haken „bezahlt“ wieder setzen.
     */
    public boolean istNeuAngelegt() {
        return !ausDatenbankGeladen;
    }

    /**
     * Jemand hat die Geschäftsdaten von Hand gespeichert: Sie gelten als geprüft, die
     * Markierung „Automatisch gelesene Werte unsicher“ (Offene Posten) entfällt.
     */
    public void alsVonHandGeprueftMarkieren() {
        this.manuellePruefungErforderlich = false;
    }

    /**
     * Das Programm hat die Zahlung selbst erkannt: setzt {@code bereitsGezahlt}
     * und {@code bezahlt}. {@code bezahltAm} bleibt, wenn schon gesetzt; sonst
     * gilt das Rechnungsdatum (bei Vorauskasse/Lastschrift wird zum
     * Rechnungsdatum gezahlt), ohne Rechnungsdatum {@code heute}.
     * <p>Wirkt nur bei neu angelegten Geschäftsdaten ({@link #istNeuAngelegt()}):
     * Eine Neu-Analyse oder ein zweiter Vorauskasse-Lauf auf einem gespeicherten
     * Datensatz ändert den Zahlstatus nicht – sonst käme ein von Hand
     * herausgenommener Haken zurück.
     */
    public void markiereAutomatischBezahlt(LocalDate heute) {
        if (!istNeuAngelegt()) {
            return;
        }
        this.bereitsGezahlt = true;
        this.bezahlt = true;
        if (this.bezahltAm == null) {
            this.bezahltAm = this.dokumentDatum != null ? this.dokumentDatum : heute;
        }
    }

    /**
     * Übernimmt ein Analyse- oder Import-Ergebnis „bereits gezahlt“: nur
     * {@code true} wirkt, {@code false}/{@code null} lassen alles, wie es ist.
     */
    public void markiereAutomatischBezahltWenn(Boolean erkannt, LocalDate heute) {
        if (Boolean.TRUE.equals(erkannt)) {
            markiereAutomatischBezahlt(heute);
        }
    }

    /**
     * Haken „bezahlt“ von Hand. Wird er herausgenommen, gilt auch die
     * automatische Erkennung nicht mehr – sonst bliebe die Rechnung als
     * „bereits gezahlt“ markiert, obwohl sie wieder in den Offenen Posten steht.
     * Das Bezahldatum regelt der Aufrufer.
     */
    public void setzeBezahltVonHand(boolean bezahlt) {
        this.bezahlt = bezahlt;
        if (!bezahlt) {
            this.bereitsGezahlt = false;
        }
    }
}
