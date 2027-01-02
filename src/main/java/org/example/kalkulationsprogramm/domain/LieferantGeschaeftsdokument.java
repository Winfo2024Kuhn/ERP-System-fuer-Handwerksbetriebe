package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.AccessLevel;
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

    /** Als Anteil (0,19 für 19 %), anders als am {@code Beleg} – umrechnen nur über {@code util/MwstSatz}. */
    @Column(precision = 5, scale = 4)
    private BigDecimal mwstSatz;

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

    private Boolean mitSkonto = false; // true wenn weniger als brutto gezahlt wurde (Skonto, Kürzung)

    /**
     * Das Programm hat die Rechnung selbst als bezahlt gesetzt und dabei einen Betrag mit Skonto
     * nur vorgeschlagen (V472): Die Offenen Posten zeigen „Betrag bestätigen“. Jedes Speichern des
     * Betrags von Hand und das Herausnehmen des Hakens setzen es zurück.
     */
    @Column(nullable = false)
    private Boolean gezahltBestaetigen = false;

    /**
     * Bankverbindung, die auf der Rechnung stand (Abgleich beim Einlesen, V472). {@code null} = die
     * Rechnung nannte keine (gültige) IBAN; überwiesen wird dann auf die bestätigte Standard-Verbindung.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bankverbindung_id")
    private LieferantBankverbindung bankverbindung;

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

    /**
     * Seit wann jemand die Aufteilung nach Positionen nachsehen muss, weil beim erneuten Auslesen etwas davon verloren
     * ging (V494); {@code null} = nichts zu tun. Gesetzt von {@code AufteilungsUebernahme}, geleert nur beim Speichern
     * oder Aufheben der Aufteilung von Hand ({@code LieferantDokumentZuordnungService}).
     */
    private LocalDateTime aufteilungPruefenSeit;

    /**
     * Wann ein Mensch diese Angaben zuletzt geprüft und gespeichert hat (V496); {@code null} = nur automatisch gelesen.
     * Solange gesetzt, ändert kein Auslesen (KI, ZUGFeRD, XML) die Kopfdaten, auch leer gelassene nicht. Gesetzt nur
     * über {@link #alsVonHandGeprueftMarkieren()}.
     */
    @Setter(AccessLevel.NONE)
    private LocalDateTime vonHandGeprueftAm;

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
     * Beim Einlesen erkanntes Empfängerkonto (ZUGFeRD, XRechnung, KI) – nur für den
     * Bankverbindungs-Abgleich in derselben Analyse, nicht gespeichert.
     */
    @Transient
    private GelesenesBankkonto gelesenesBankkonto;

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
     * Markierung „Automatisch gelesene Werte unsicher“ (Offene Posten) entfällt, und kein
     * späteres Auslesen ändert sie mehr ({@link #istVonHandGeprueft()}).
     */
    public void alsVonHandGeprueftMarkieren() {
        this.manuellePruefungErforderlich = false;
        this.vonHandGeprueftAm = LocalDateTime.now();
    }

    /** Ein Mensch hat die Angaben geprüft und gespeichert; Auslesen darf nur noch Positionen ergänzen. */
    public boolean istVonHandGeprueft() {
        return vonHandGeprueftAm != null;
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
     * <p>Gezahlter Betrag (Issue #545), nur wenn noch keiner eingetragen ist: ohne Skonto der
     * Bruttobetrag; mit Skonto der Vorschlag zum Stichtag {@code heute} (Rechnungseingang) und
     * {@link #gezahltBestaetigen} – bei Skonto fragt die Oberfläche immer nach. Beträge und
     * Skonto müssen deshalb <em>vor</em> diesem Aufruf gesetzt sein. Gutschriften bekommen keinen
     * Betrag ({@link #istGutschrift()}); steht der Typ erst danach fest, räumt
     * {@link #verwirfGezahltenBetrag()} auf.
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
        if (this.tatsaechlichGezahlt == null && this.betragBrutto != null && !istGutschrift()) {
            this.tatsaechlichGezahlt = vorschlagGezahlt(heute);
            this.mitSkonto = tatsaechlichGezahlt.compareTo(betragBrutto) < 0;
            this.gezahltBestaetigen = hatSkonto();
        }
    }

    /**
     * Gutschrift: Belegtyp GUTSCHRIFT oder negativer Bruttobetrag. Bei Gutschriften wird kein
     * gezahlter Betrag erfasst (Issue #545) – sie mindern über ihren eigenen Betrag.
     */
    public boolean istGutschrift() {
        boolean typGutschrift = dokument != null && dokument.getTyp() == LieferantDokumentTyp.GUTSCHRIFT;
        return typGutschrift || (betragBrutto != null && betragBrutto.signum() < 0);
    }

    /** Gezahlten Betrag, Skonto-Marke und „Betrag bestätigen“ leeren; der Haken „bezahlt“ bleibt. */
    public void verwirfGezahltenBetrag() {
        this.tatsaechlichGezahlt = null;
        this.mitSkonto = false;
        this.gezahltBestaetigen = false;
    }

    /**
     * Zeigt die Rechnung auf eine Bankverbindung, die nicht zum Lieferanten ihres Dokuments gehört
     * (Lieferant gewechselt oder keiner), wird der Verweis entfernt – sonst sperrte die Sammelüberweisung
     * mit falschem Grund oder nähme das Konto des alten Lieferanten. Vergleicht nur IDs, lädt keinen Proxy.
     */
    public void entferneFremdeBankverbindung() {
        if (bankverbindung == null) {
            return;
        }
        Long lieferantId = dokument == null || dokument.getLieferant() == null ? null
                : dokument.getLieferant().getId();
        Long kontoLieferantId = bankverbindung.getLieferant() == null ? null : bankverbindung.getLieferant().getId();
        if (lieferantId == null || !lieferantId.equals(kontoLieferantId)) {
            bankverbindung = null;
        }
    }

    private Skonto skonto() {
        return new Skonto(skontoProzent, skontoTage);
    }

    /** Die Rechnung nennt Skonto (Prozentsatz über 0). */
    public boolean hatSkonto() {
        return skonto().istVorhanden();
    }

    /** Letzter Tag mit Skonto (Rechnungsdatum + Skonto-Tage) oder {@code null}. */
    public LocalDate skontoFrist() {
        return skonto().frist(dokumentDatum);
    }

    /**
     * Bruttobetrag minus Skonto (auf Cent gerundet), unabhängig von der Frist; ohne Skonto und bei
     * Gutschriften {@code null}.
     */
    public BigDecimal betragMitSkonto() {
        if (betragBrutto == null || !hatSkonto() || istGutschrift()) {
            return null;
        }
        return skonto().betragMitSkonto(betragBrutto);
    }

    /**
     * Vorschlag für den gezahlten Betrag zum {@code stichtag}: mit Skonto, wenn die Frist bis
     * dahin noch läuft, sonst brutto; ohne Bruttobetrag und bei Gutschriften {@code null}.
     */
    public BigDecimal vorschlagGezahlt(LocalDate stichtag) {
        if (istGutschrift()) {
            return null;
        }
        LocalDate frist = skontoFrist();
        BigDecimal mitSkonto = betragMitSkonto();
        if (mitSkonto != null && frist != null && !stichtag.isAfter(frist)) {
            return mitSkonto;
        }
        return betragBrutto;
    }

    /** Haken „bezahlt“ von Hand mit dem tatsächlich gezahlten Bruttobetrag (schon geprüft). */
    public void bezahleVonHand(BigDecimal gezahltBrutto, LocalDate am) {
        setzeBezahltVonHand(true);
        this.bezahltAm = am;
        aendereGezahlt(gezahltBrutto);
    }

    /** Kommen die Daten aus einer E-Rechnung (ZUGFeRD oder XML) und nicht von KI oder Hand? */
    public boolean stammtAusERechnung() {
        return "ZUGFERD".equals(datenquelle) || "XML".equals(datenquelle);
    }

    /** Betrag einer schon bezahlten Rechnung ändern; das Bezahldatum bleibt. */
    public void aendereGezahlt(BigDecimal gezahltBrutto) {
        this.tatsaechlichGezahlt = gezahltBrutto;
        this.mitSkonto = betragBrutto != null && gezahltBrutto != null && gezahltBrutto.compareTo(betragBrutto) < 0;
        this.gezahltBestaetigen = false;
    }

    /** Haken „bezahlt“ heraus: Datum, Betrag, Skonto und „Betrag bestätigen“ werden leer. */
    public void nimmBezahltZurueck() {
        setzeBezahltVonHand(false);
        this.bezahltAm = null;
        this.tatsaechlichGezahlt = null;
        this.mitSkonto = false;
        this.gezahltBestaetigen = false;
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
