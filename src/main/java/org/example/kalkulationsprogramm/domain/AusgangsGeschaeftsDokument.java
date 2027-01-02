package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Set;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Zentrale Entity für alle ausgehenden Geschäftsdokumente.
 * Anfragen, Auftragsbestätigungen, Rechnungen, etc.
 * 
 * Verknüpfungskette: Anfrage → AB → Rechnung(en)
 */
@Entity
@Table(name = "ausgangs_geschaeftsdokument")
@Getter
@Setter
public class AusgangsGeschaeftsDokument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Optimistisches Sperren: schuetzt gegen paralleles Speichern (auch aus
     * der Mobile-App, die keine Sperr-Oberflaeche hat).
     */
    @Version
    private Long version;

    /**
     * Dokumentnummer, vergeben von {@code service.nummern.DokumentNummern} nach der Regel des Betriebs
     * (ausgeliefert „RE-2026/12/00043“): bis 60 Zeichen plus Endung.
     */
    @Column(nullable = false, unique = true, length = 80)
    private String dokumentNummer;

    /**
     * Zahl des Vorgangs ohne Präfix und Suffix („2026-1042-2“), die Folgedokumente übernehmen. Nur
     * gesetzt, wenn der Betrieb die Übernahme eingestellt hatte, als die Nummer vergeben wurde.
     */
    @Column(name = "nummer_basis", length = 60)
    private String nummerBasis;

    /**
     * Typ des Dokuments (Anfrage, AB, Rechnung, etc.)
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, columnDefinition = "varchar(30)")
    private AusgangsGeschaeftsDokumentTyp typ;

    /**
     * Datum des Dokuments
     */
    @Column(nullable = false)
    private LocalDate datum;

    /**
     * Betreff / Titel des Dokuments
     */
    @Column(length = 500)
    private String betreff;

    // --- Beträge ---

    @Column(precision = 12, scale = 2)
    private BigDecimal betragNetto;

    @Column(precision = 12, scale = 2)
    private BigDecimal betragBrutto;

    /**
     * MwSt-Satz als Dezimalzahl, z.B. 0.19 für 19%
     */
    @Column(precision = 5, scale = 4)
    private BigDecimal mwstSatz;

    /** Grund für den Satz (Regelbesteuerung, Kleinunternehmer, Bauleistung § 13b); {@link #mwstSatz} folgt ihr. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Steuerart steuerart = Steuerart.REGEL;

    /**
     * Für Abschlagsrechnungen: Nummer innerhalb der Rechnungskette (1, 2, 3...)
     */
    private Integer abschlagsNummer;

    // --- Inhalt ---

    /**
     * HTML-Inhalt aus dem Dokumenteditor
     */
    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String htmlInhalt;

    /**
     * JSON der Leistungspositionen (für Neuberechnung bei Konvertierung)
     */
    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    private String positionenJson;

    /** Archivierte PDF, auch für Stornos und Rechnungen ohne Projekt. */
    private String pdfDateiname;

    // --- Buchhaltungs-Status ---

    /**
     * Wenn true: Dokument wurde exportiert und ist gesperrt (nicht mehr bearbeitbar).
     * Nur durch Stornierung "rückgängig" zu machen.
     */
    @Column(nullable = false)
    private boolean gebucht = false;

    /**
     * Datum des ersten Exports (Buchung)
     */
    private LocalDate gebuchtAm;

    /**
     * Wenn true: Dokument wurde storniert
     */
    @Column(nullable = false)
    private boolean storniert = false;

    /**
     * Wenn true: Kunde hat das Dokument digital angenommen (über DokumentFreigabe).
     * Sperrt das Dokument für Bearbeitung — bei Verhandlung muss ein neues Folgedokument
     * erstellt werden, statt das angenommene zu ändern. Bewahrt den Beweis-Charakter
     * der Annahme.
     */
    @Column(nullable = false)
    private boolean digitalAngenommen = false;

    /**
     * Datum der Stornierung
     */
    private LocalDate storniertAm;

    // --- Verknüpfungen ---

    /**
     * Verknüpftes Projekt (optional)
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "projekt_id")
    private Projekt projekt;

    /**
     * Verknüpftes Anfrage (für Dokumente die aus Anfrage-Kontext erstellt wurden)
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "anfrage_id")
    private Anfrage anfrage;

    /**
     * Verknüpfter Kunde - für Rechnungsadresse!
     * Die Adresse kommt immer aus Kunde, nicht aus Projekt/Anfrage.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kunde_id")
    private Kunde kunde;

    /**
     * Vorgänger-Dokument für Dokumentenkette.
     * z.B. AB verweist auf Anfrage, Rechnung verweist auf AB
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vorgaenger_id")
    private AusgangsGeschaeftsDokument vorgaenger;

    /**
     * Alle Nachfolger-Dokumente
     */
    @OneToMany(mappedBy = "vorgaenger")
    private List<AusgangsGeschaeftsDokument> nachfolger = new ArrayList<>();

    /**
     * Stornierte Rechnung, die dieser Entwurf ersetzt („Neue Rechnung aus Storno“,
     * {@code StornoNeuauflageService}). Je stornierter Rechnung höchstens ein Ersatz
     * (eindeutiger Index, V454). Unabhängig von {@link #vorgaenger}: Der Ersatz hängt in der
     * Kette am Vorgänger der stornierten Rechnung (AB/Angebot).
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ersatz_fuer_id", unique = true)
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.SET_NULL)
    private AusgangsGeschaeftsDokument ersatzFuer;

    // --- Leistungsdatum ---

    /**
     * Tag oder Beginn der Arbeiten (§ 14 UStG); {@code null} = nichts eingetragen. Prüfen, Übernehmen
     * und Anzeigen nur über {@link org.example.kalkulationsprogramm.service.leistungsdatum.Leistungszeitraum}.
     */
    private LocalDate leistungsdatum;

    /** Ende der Arbeiten; {@code null} = einzelner Tag. */
    private LocalDate leistungsdatumBis;

    // --- Zahlungsverfolgung ---

    /**
     * Zahlungsziel in Tagen
     */
    private Integer zahlungszielTage;

    /** Skonto in Prozent; {@code null} = keines. Immer zusammen mit {@link #skontoTage}. */
    @Column(name = "skonto_prozent", precision = 5, scale = 2)
    private BigDecimal skontoProzent;

    @Column(name = "skonto_tage")
    private Integer skontoTage;

    /**
     * Über das Skonto ist entschieden, auch wenn es aus ist. {@code false} nur bei Dokumenten aus der Zeit vor V495;
     * ihre Folgedokumente richten sich nach Einstellung und Kunde. Nur intern.
     */
    @Column(name = "skonto_festgelegt", nullable = false)
    private boolean skontoFestgelegt;

    /** Jemand hat bestätigt, dass dieses Dokument schlechter sein darf als zugesagt; gilt bis zu den Werten darunter. */
    @Column(name = "skonto_abweichung_bestaetigt", nullable = false)
    private boolean skontoAbweichungBestaetigt;

    /** Bestätigtes Skonto; beide {@code null} = bestätigt, dass es keines gibt. */
    @Column(name = "skonto_bestaetigt_prozent", precision = 5, scale = 2)
    private BigDecimal skontoBestaetigtProzent;

    @Column(name = "skonto_bestaetigt_tage")
    private Integer skontoBestaetigtTage;

    /**
     * Versanddatum (z.B. E-Mail-Versand)
     */
    private LocalDate versandDatum;

    /**
     * Optionaler Override der Rechnungsadresse für dieses Dokument.
     * Wenn gesetzt, wird diese Adresse statt der Kundenadresse verwendet.
     * Ändert NICHT die Kundenstammdaten.
     */
    @Column(length = 500)
    private String rechnungsadresseOverride;

    /**
     * Wie oft ein älterer Stand zurückgeholt wurde. Ein Editor schickt beim Speichern den Wert mit,
     * den er kennt; weicht er ab, hätte er das Zurücksetzen überschrieben (409, siehe
     * {@code WiederherstellungsZaehlerPruefung}). Nur das Wiederherstellen erhöht ihn.
     */
    @Column(name = "wiederherstellungs_zaehler", nullable = false)
    private int wiederherstellungsZaehler = 0;

    // --- Ersteller ---

    /**
     * Der Benutzer, der das Dokument erstellt hat
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "erstellt_von_id")
    private FrontendUserProfile erstelltVon;

    // --- Timestamps ---

    @Column(nullable = false, updatable = false)
    private LocalDateTime erstelltAm;

    private LocalDateTime geaendertAm;

    @PrePersist
    protected void onCreate() {
        erstelltAm = LocalDateTime.now();
        geaendertAm = LocalDateTime.now();
        if (datum == null) {
            datum = LocalDate.now();
        }
        if (mwstSatz == null) {
            mwstSatz = steuerart.getSatz();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        geaendertAm = LocalDateTime.now();
    }

    // --- Helper Methods ---

    /** Setzt Steuerart und passenden Satz zusammen; die Beträge rechnet der Aufrufer neu. */
    public void wendeSteuerartAn(Steuerart neu) {
        wendeSteuerAn(neu, null);
    }

    /** Wie {@link #wendeSteuerartAn}, behält aber einen abweichenden Altsatz; {@code null} = Satz der Steuerart. */
    public void wendeSteuerAn(Steuerart neu, BigDecimal satz) {
        steuerart = neu;
        mwstSatz = satz != null ? satz : neu.getSatz();
    }

    /**
     * Übernimmt Steuerart und Satz genau so vom Original (Storno, Gutschrift, Ersatzrechnung), auch
     * wenn die Firmeneinstellung inzwischen anders steht.
     */
    public void uebernimmSteuerVon(AusgangsGeschaeftsDokument original) {
        wendeSteuerAn(original.getSteuerart(), original.getMwstSatz());
    }

    /**
     * Berechnet den MwSt-Betrag aus Netto und MwSt-Satz
     */
    public BigDecimal getMwstBetrag() {
        if (betragNetto == null || mwstSatz == null) {
            return BigDecimal.ZERO;
        }
        return betragNetto.multiply(mwstSatz);
    }

    /** Rechnungstypen, die nach Buchung/Versand gesperrt bleiben */
    private static final Set<AusgangsGeschaeftsDokumentTyp> SPERRBARE_TYPEN = EnumSet.of(
            AusgangsGeschaeftsDokumentTyp.RECHNUNG,
            AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT,
            AusgangsGeschaeftsDokumentTyp.STORNO
    );

    /**
     * Prüft ob das Dokument bearbeitet werden darf.
     *
     * Sperrlogik:
     * - Stornierte Dokumente sind immer gesperrt (Korrekturnachweis).
     * - Digital angenommene Angebote/ABs sind gesperrt (verbindlich, Beweis-Charakter).
     * - Gebuchte Rechnungen/Gutschriften/Stornos sind gesperrt (GoBD).
     * - Sonst: Anfragen und ABs bleiben bearbeitbar (Verhandlungsspielraum).
     */
    public boolean istBearbeitbar() {
        if (storniert) return false;
        if (digitalAngenommen) return false;
        if (gebucht && SPERRBARE_TYPEN.contains(typ)) return false;
        return true;
    }

    /** Skonto aus beiden Feldern; nie {@code null}. */
    public Skonto skonto() {
        return new Skonto(skontoProzent, skontoTage);
    }

    /** Schreibt beide Felder; {@link Skonto#KEINES} leert sie. */
    public void uebernimmSkonto(Skonto skonto) {
        this.skontoProzent = skonto.prozent();
        this.skontoTage = skonto.tage();
    }

    /** Wie {@link #uebernimmSkonto} und merkt, dass darüber entschieden ist. */
    public void legeSkontoFest(Skonto skonto) {
        uebernimmSkonto(skonto);
        this.skontoFestgelegt = true;
    }

    /** Hält fest, dass dieses Skonto trotz besserer Zusage gewollt ist. */
    public void bestaetigeSkontoAbweichung(Skonto skonto) {
        this.skontoAbweichungBestaetigt = true;
        this.skontoBestaetigtProzent = skonto.prozent();
        this.skontoBestaetigtTage = skonto.tage();
    }

    /** Dieses Skonto ist trotz besserer Zusage schon bestätigt. */
    public boolean istSkontoAbweichungBestaetigt(Skonto skonto) {
        return skontoAbweichungBestaetigt
                && !skonto.istSchlechterAls(new Skonto(skontoBestaetigtProzent, skontoBestaetigtTage));
    }
}
