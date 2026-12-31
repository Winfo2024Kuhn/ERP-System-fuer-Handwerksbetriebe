package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Belegerfassung für die Buchhaltung (Kasse, Privatentnahme, Bank etc.).
 *
 * Im Gegensatz zu LieferantDokument kann ein Beleg auch ohne Lieferant
 * existieren (z.B. Bar-Tankquittung, Kassenbon). Der Workflow ist auf schnelles
 * Scannen am Handy + spätere Validierung am PC ausgelegt.
 *
 * HARTE INVARIANTE: gespeicherter_dateiname ist nicht null — es gibt keine
 * Buchhaltungs-Buchung ohne Belegfoto.
 */
@Getter
@Setter
@Entity
@Table(name = "beleg")
public class Beleg {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Optimistisches Sperren: schuetzt gegen paralleles Speichern (auch aus
     * der Mobile-App, die keine Sperr-Oberflaeche hat).
     */
    @Version
    private Long version;

    @Enumerated(EnumType.STRING)
    @Column(name = "beleg_kategorie", nullable = false, length = 40)
    private BelegKategorie belegKategorie = BelegKategorie.UNZUGEORDNET;

    /**
     * Vom KI-Analyse-Service erkannter Dokumenttyp. Null = noch nicht analysiert
     * oder kein klassifizierbares Geschaeftsdokument. Wenn RECHNUNG/GUTSCHRIFT
     * und Lieferant gesetzt ist, wird automatisch ein LieferantGeschaeftsdokument
     * erzeugt, damit der Beleg auch in der Rechnungsuebersicht erscheint.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "dokument_typ", length = 30)
    private LieferantDokumentTyp dokumentTyp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BelegStatus status = BelegStatus.NEU;

    @Enumerated(EnumType.STRING)
    @Column(name = "ki_analyse_status", nullable = false, length = 20)
    private BelegKiAnalyseStatus kiAnalyseStatus = BelegKiAnalyseStatus.PENDING;

    /**
     * Steuert, ob der gesamte Beleg fuer die Firma gebucht wird ({@code VOLLSTAENDIG})
     * oder nur ausgewaehlte Positionen ({@code TEILWEISE}, z.B. Mischbon mit
     * privatem Einkauf + Buero-Kaffee). Bei TEILWEISE legt der KI-Analyse-Service
     * die einzelnen {@link BelegPosition} an und BelegSplitService berechnet
     * aus der Checkbox-Auswahl die Felder {@link #betragFirmaNetto}/{@link #betragFirmaBrutto}/
     * {@link #betragFirmaMwst}.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "aufteilungs_modus", nullable = false, length = 20)
    private BelegAufteilungsModus aufteilungsModus = BelegAufteilungsModus.VOLLSTAENDIG;

    /**
     * Anteil des Belegs, der tatsaechlich auf die Firma gebucht werden soll.
     * Bei VOLLSTAENDIG bleiben diese Felder null und die Buchhaltung liest
     * {@link #betragNetto}/{@link #betragBrutto}/{@link #mwstSatz}. Bei
     * TEILWEISE schreibt BelegSplitService die Summen aus den angehakten
     * Positionen hierhin — der Originalbeleg-Betrag bleibt unveraendert
     * (GoBD-Pflicht: Originalsumme dokumentiert).
     */
    @Column(name = "betrag_firma_netto", precision = 15, scale = 2)
    private BigDecimal betragFirmaNetto;

    @Column(name = "betrag_firma_brutto", precision = 15, scale = 2)
    private BigDecimal betragFirmaBrutto;

    @Column(name = "betrag_firma_mwst", precision = 15, scale = 2)
    private BigDecimal betragFirmaMwst;

    /**
     * true, wenn nur ein Teil des Belegs auf die Firma gebucht wird und dieser
     * Teil auch beziffert ist (Mischbon mit privatem Einkauf).
     */
    @Transient
    public boolean istTeilweiseFirma() {
        return aufteilungsModus == BelegAufteilungsModus.TEILWEISE
                && (betragFirmaNetto != null || betragFirmaBrutto != null);
    }

    /**
     * Der Netto-Betrag, der tatsaechlich auf die Firma gebucht wird -- bei
     * einem Mischbon also ohne den privaten Anteil.
     *
     * Verwendet von: Gemeinkosten im Stundensatz-Rechner,
     * Kostenstellen-Aufteilungen und Steuerberater-Export.
     *
     * Bewusst NICHT verwendet vom Kassenbuch und den Kassen-Summen: dort
     * fliesst real das ganze Bargeld ab, also zaehlt der Originalbetrag.
     * Der Originalbetrag bleibt in jedem Fall unveraendert stehen (GoBD).
     */
    @Transient
    public BigDecimal getBuchungsbetragNetto() {
        if (istTeilweiseFirma()) {
            return betragFirmaNetto != null ? betragFirmaNetto : betragFirmaBrutto;
        }
        return betragNetto != null ? betragNetto : betragBrutto;
    }

    /**
     * Brutto-Gegenstueck zu {@link #getBuchungsbetragNetto()}.
     */
    @Transient
    public BigDecimal getBuchungsbetragBrutto() {
        if (istTeilweiseFirma() && betragFirmaBrutto != null) {
            return betragFirmaBrutto;
        }
        return betragBrutto;
    }

    @Column(name = "beleg_datum")
    private LocalDate belegDatum;

    @Column(name = "beleg_nummer", length = 100)
    private String belegNummer;

    @Column(length = 500)
    private String beschreibung;

    @Column(name = "betrag_netto", precision = 15, scale = 2)
    private BigDecimal betragNetto;

    @Column(name = "betrag_brutto", precision = 15, scale = 2)
    private BigDecimal betragBrutto;

    /** In Prozent (19, nicht 0,19) – umrechnen nur über {@code util/MwstSatz}. Festgeschriebene Altbelege können 0,19 tragen (Issue #577). */
    @Column(name = "mwst_satz", precision = 5, scale = 2)
    private BigDecimal mwstSatz;

    @Column(length = 40)
    private String zahlungsart;

    // ===================== Zahlstand ohne eigenes Lieferanten-Dokument (V492) =====================

    /**
     * „Bezahlt“ oder „noch nicht“ aus dem Prüf-Fenster; {@code null} = nichts gewählt. Nur gesetzt, solange der Beleg
     * kein eigenes Lieferanten-Dokument hat, sonst zählt allein dessen Zahlstand.
     */
    private Boolean bezahlt;

    /** Zahldatum zu {@link #bezahlt}. */
    @Column(name = "bezahlt_am")
    private LocalDate bezahltAm;

    /**
     * Schon vorhandenes Lieferanten-Dokument, das zuletzt durch diesen Beleg als bezahlt galt. Steht es wieder auf
     * offen, hat es jemand von Hand geöffnet. Nur ein Merker, deshalb ohne Fremdschlüssel.
     */
    @Column(name = "bezahlt_dokument_id")
    private Long bezahltDokumentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lieferant_id")
    private Lieferanten lieferant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sachkonto_id")
    private Sachkonto sachkonto;

    /**
     * Kostenstelle des Belegs (z.B. "Werkstatt", "Gemeinkosten", "Lager").
     * Wenn die zugeordnete Kostenstelle als Fixkosten markiert ist
     * (Kostenstelle.istFixkosten=true), fliesst der Beleg-Brutto-Betrag im
     * Jahr des Belegdatums in den Gemeinkosten-Block des Verrechnungslohn-
     * Rechners ein. Nullable: Belege ohne Zuordnung bleiben in der Auswertung
     * neutral und tauchen als "noch zuzuordnen" auf.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kostenstelle_id")
    private Kostenstelle kostenstelle;

    @Column(name = "ki_vorgeschlagener_lieferant", length = 255)
    private String kiVorgeschlagenerLieferant;

    @Column(name = "ki_confidence", precision = 3, scale = 2)
    private BigDecimal kiConfidence;

    /**
     * KI-Vorschlag fuer die Kostenstelle (nur ID — ohne FK, damit ein
     * spaeteres Loeschen der Kostenstelle keinen Beleg kaputtmacht und der
     * historische Vorschlag erhalten bleibt).
     */
    @Column(name = "ki_vorgeschlagener_kostenstelle_id")
    private Long kiVorgeschlagenerKostenstelleId;

    /**
     * KI-Vorschlag fuer das Sachkonto. Buchhalter sieht beides nebeneinander
     * (Kostenstelle = "wofuer wird das Geld ausgegeben", Sachkonto = "in
     * welche SKR03-Schublade kommt es buchhalterisch").
     */
    @Column(name = "ki_vorgeschlagener_sachkonto_id")
    private Long kiVorgeschlagenerSachkontoId;

    @Column(name = "ki_kostenkonto_confidence", precision = 3, scale = 2)
    private BigDecimal kiKostenkontoConfidence;

    @Column(name = "ki_kostenkonto_begruendung", length = 500)
    private String kiKostenkontoBegruendung;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(name = "ki_extraktion_json")
    private String kiExtraktionJson;

    @Column(name = "ki_fehler_text", length = 1000)
    private String kiFehlerText;

    @Column(name = "original_dateiname", length = 255)
    private String originalDateiname;

    /**
     * Gespeicherter Dateiname (UUID-Prefix). Nullable, weil Umbuchungen
     * (ist_umbuchung=true) auch ohne Beleg-Datei erfasst werden duerfen.
     * Service erzwingt: NULL nur dann erlaubt wenn istUmbuchung=true.
     */
    @Column(name = "gespeicherter_dateiname", length = 255)
    private String gespeicherterDateiname;

    /**
     * Belegfreie Buchhaltungs-Bewegung (Privatentnahme, Kasse->Bank etc.).
     * Wenn true, darf gespeicherterDateiname NULL bleiben.
     */
    @Column(name = "ist_umbuchung", nullable = false)
    private Boolean istUmbuchung = false;

    /**
     * Bareinnahmen, Umbuchungen und private Einlagen/Entnahmen bilden zwar den tatsaechlichen
     * Bargeldfluss im Kassenbuch ab, sind aber keine betrieblichen Kosten.
     */
    @Transient
    public boolean istKostenrelevant() {
        return !Boolean.TRUE.equals(istUmbuchung)
                && belegKategorie != BelegKategorie.KASSE_EINNAHME
                && belegKategorie != BelegKategorie.PRIVATEINLAGE
                && belegKategorie != BelegKategorie.PRIVATENTNAHME
                && !(belegKategorie == BelegKategorie.KASSE_AUSGABE
                && sachkonto != null
                && "4120".equals(sachkonto.getNummer()));
    }

    @Column(name = "mime_type", length = 120)
    private String mimeType;

    @Column(name = "upload_datum", nullable = false)
    private LocalDateTime uploadDatum;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by_id")
    private Mitarbeiter uploadedBy;

    @Column(name = "validiert_am")
    private LocalDateTime validiertAm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "validiert_von_id")
    private Mitarbeiter validiertVon;

    @Column(length = 1000)
    private String notiz;

    // ===================== Kasse & Belege: Herkunft, Gegenpartei, KI-Rohwerte (V372) =====================

    /** Wie der Beleg entstanden ist (Scan, System-Quittung, Ersatzbeleg, Umbuchung) -- steuert die Anzeige im Kassenbuch. */
    @Enumerated(EnumType.STRING)
    @Column(name = "quelle", nullable = false, length = 20)
    private BelegQuelle quelle = BelegQuelle.SCAN;

    /** Wer gezahlt hat bzw. wer bezahlt wurde -- Freitext, weil nicht jede Gegenpartei ein Lieferant im System ist. */
    @Column(name = "gegenpartei", length = 120)
    private String gegenpartei;

    /** Verweist auf die Ausgangsrechnung, die dieser Beleg (z.B. eine Kundenzahlung per Überweisung) begleicht. */
    @Column(name = "ausgangsrechnung_id")
    private Long ausgangsrechnungId;

    /** Rohwert der KI-Zahlungsart-Erkennung, bevor ZahlungsartMapper ihn auf eine Stammdaten-Bezeichnung abbildet. */
    @Column(name = "ki_zahlungsart", length = 40)
    private String kiZahlungsart;

    /** Von der KI aus dem Belegfoto gelesenes Datum -- Vorschlag, bis der Buchhalter ihn beim Pruefen bestaetigt. */
    @Column(name = "ki_belegdatum")
    private LocalDate kiBelegdatum;

    /** Von der KI aus dem Belegfoto gelesener Bruttobetrag -- Vorschlag, bis der Buchhalter ihn beim Pruefen bestaetigt. */
    @Column(name = "ki_betrag_brutto", precision = 15, scale = 2)
    private BigDecimal kiBetragBrutto;

    /** Hinweistext der KI-Kostenkonto-Klassifikation, wenn kein eindeutiger Vorschlag moeglich war. */
    @Column(name = "ki_kostenkonto_hinweis", length = 255)
    private String kiKostenkontoHinweis;

    // ===================== Scan aus der Handy-App (V486) =====================

    /**
     * Gesetzt, wenn der Scan nicht angenommen wurde, weil der Mitarbeiter diese Dokumentart nicht scannen darf. Der
     * Status ist dann {@code VERWORFEN}; ohne diesen Wert hat das Büro den Beleg verworfen.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "scan_ablehnung", length = 20)
    private ScanAblehnung scanAblehnung;

    /** Beginn eines späteren Lesevorgangs (Positionen nachlesen); {@code null} = die KI liest seit dem Hochladen. */
    @Column(name = "ki_gestartet_am")
    private LocalDateTime kiGestartetAm;

    /** Die Auswahl Firma/Privat ist gespeichert, auch wenn keine Position für die Firma dabei ist. */
    @Column(name = "positionen_gewaehlt", nullable = false)
    private boolean positionenGewaehlt;

    // ===================== Festschreibung (GoBD / § 146 Abs. 4 AO) =====================

    /**
     * Dauerhafte, lueckenlose Belegnummer. Vergeben beim Monatsabschluss und
     * danach unveraenderlich. NULL heisst: der Beleg gehoert noch zu einem
     * offenen Monat und hat seine endgueltige Nummer noch nicht.
     *
     * Nicht zu verwechseln mit {@link #belegNummer} -- das ist die Nummer, die
     * der Lieferant auf die Quittung gedruckt hat.
     */
    @Column(name = "laufende_nummer")
    private Long laufendeNummer;

    /**
     * Festgeschrieben = der Monat ist abgeschlossen. Ab hier sind Datum,
     * Betrag, MwSt, Kategorie, Zahlungsart und Verwendungszweck gesperrt;
     * korrigiert wird nur noch per Storno und Neubuchung. Die Kontierung
     * (Sachkonto, Kostenstelle, Lieferant, Notiz) bleibt aenderbar, jede
     * Aenderung landet aber im Protokoll.
     */
    @Column(nullable = false)
    private Boolean festgeschrieben = false;

    @Column(name = "festgeschrieben_am")
    private LocalDateTime festgeschriebenAm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "festgeschrieben_von_id")
    private Mitarbeiter festgeschriebenVon;

    /** Monatsabschluss, der diesen Beleg festgeschrieben hat. */
    @Column(name = "monatsabschluss_id")
    private Long monatsabschlussId;

    // ===================== Storno =====================

    /**
     * Gesetzt, wenn dieser Beleg die Gegenbuchung zu einem anderen ist.
     * Ohne Foreign Key, damit die Verweise auch dann lesbar bleiben, wenn am
     * Original einmal etwas schiefgeht.
     */
    @Column(name = "storno_fuer_beleg_id")
    private Long stornoFuerBelegId;

    /** Gesetzt am Original, sobald es storniert wurde: zeigt auf die Gegenbuchung. */
    @Column(name = "storniert_durch_beleg_id")
    private Long storniertDurchBelegId;

    @Column(name = "storniert_am")
    private LocalDateTime storniertAm;

    @Column(name = "storno_grund", length = 500)
    private String stornoGrund;

    /**
     * SHA-256 der hochgeladenen Belegdatei, einmal beim Upload berechnet.
     * Macht im Steuerberater-Paket beweisbar, dass das Bild im Ordner genau
     * das ist, das der Buchhalter geprueft hat. NULL bei Umbuchungen (keine
     * Datei) und bei Altbestand von vor dieser Aenderung.
     */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "datei_hash", columnDefinition = "CHAR(64)")
    private String dateiHash;

    /** Der Mitarbeiter darf diese Dokumentart nicht scannen; der Status ist dann {@code VERWORFEN}. */
    @Transient
    public boolean istNichtAngenommen() {
        return scanAblehnung != null;
    }

    /** Kurzform fuer die vielen Null-Pruefungen auf dem Flag. */
    @Transient
    public boolean istFestgeschrieben() {
        return Boolean.TRUE.equals(festgeschrieben);
    }

    /** true, sobald eine Gegenbuchung existiert -- der Beleg ist dann wirkungslos gestellt. */
    @Transient
    public boolean istStorniert() {
        return storniertDurchBelegId != null;
    }

    @PrePersist
    protected void onCreate() {
        if (uploadDatum == null) {
            uploadDatum = LocalDateTime.now();
        }
    }
}
