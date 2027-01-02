package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;

/**
 * Singleton-Entity für Firmenstammdaten.
 * Enthält alle wichtigen Informationen über die eigene Firma
 * für Dokumente, Rechnungen und Korrespondenz.
 */
@Getter
@Setter
@Entity
@Table(name = "firmeninformation")
public class Firmeninformation {

    @Id
    private Long id = 1L; // Singleton - nur ein Datensatz

    /**
     * Optimistisches Sperren: schuetzt gegen paralleles Speichern (auch aus
     * der Mobile-App, die keine Sperr-Oberflaeche hat).
     */
    @Version
    private Long version;

    @Column(nullable = false)
    private String firmenname;

    private String strasse;
    private String plz;
    private String ort;

    /** Amtliches Kürzel (BY, BW, …); bestimmt die gesetzlichen Feiertage (Issue #222). */
    @Column(name = "bundesland", nullable = false, length = 2)
    private String bundesland = Bundesland.STANDARD.name();

    private String telefon;
    private String fax;
    private String email;
    private String website;

    // Steuerliche Angaben
    private String steuernummer;
    private String ustIdNr;
    private String handelsregister;
    private String handelsregisterNummer;

    /**
     * Kleinunternehmer nach § 19 UStG: Neue Angebote, Auftragsbestätigungen und Rechnungen haben
     * keine Umsatzsteuer. Bestehende Dokumente ändert der Schalter nicht (siehe {@link Steuerart}).
     */
    @Column(name = "kleinunternehmer", nullable = false)
    private boolean kleinunternehmer = false;

    // Bankverbindung
    private String bankName;
    private String iban;
    private String bic;

    // Logo als Datei-Referenz
    private String logoDateiname;

    // Geschäftsführer / Inhaber
    private String geschaeftsfuehrer;

    // Zusätzliche Felder für Dokumente
    @Column(length = 1000)
    private String fusszeileText; // Text für Dokumenten-Fußzeile

    // Hausfarbe des Betriebs als Hex-Wert mit fuehrendem # (z.B. "#500010").
    // Wird in Dokumenten als Akzent gesetzt: Fortschrittsbalken im Abrechnungsstand
    // und die kleinen Nettobetraege. Leer = Standardfarbe.
    @Column(name = "firmenfarbe", length = 7)
    private String firmenfarbe;

    // URL zur Google-Bewertungsseite des Betriebs.
    // Wird in E-Mail-Vorlagen über den Platzhalter {{REVIEW_LINK}} als klickbarer Link eingesetzt.
    @Column(name = "google_bewertungs_link", length = 500)
    private String googleBewertungsLink;

    // --- Automatisches Mahnverfahren (Einstellungen → Nummern & Belege) ---
    // Je Schreiben eine Frist; ist sie abgelaufen, folgt die nächste Stufe (service/mahnwesen/Mahnfolge).
    // Lesen nur über mahnfristTage(Mahnstufe): Die Spaltennamen stammen aus der Zeit, als Abstand und
    // Zahlungsziel getrennt eingestellt wurden.
    // Opt-In: erst aktivieren, wenn die Tage vom Inhaber bestätigt sind.
    @Column(name = "mahnverfahren_aktiv", nullable = false)
    private boolean mahnverfahrenAktiv = false;

    // Tage nach Fälligkeit der Rechnung bis zur Zahlungserinnerung.
    @Column(name = "tage_bis_zahlungserinnerung", nullable = false)
    private int tageBisZahlungserinnerung = 7;

    // Frist auf der Zahlungserinnerung in Tagen.
    @Column(name = "tage_bis_erste_mahnung", nullable = false)
    private int tageBisErsteMahnung = 7;

    // Frist auf der 1. Mahnung in Tagen.
    @Column(name = "tage_bis_zweite_mahnung", nullable = false)
    private int tageBisZweiteMahnung = 7;

    // Frist auf der 2. Mahnung in Tagen.
    @Column(name = "mahnverfahren_neues_zahlungsziel_tage", nullable = false)
    private int mahnverfahrenNeuesZahlungszielTage = 7;

    // Gewerk der Firma - liefert den Default-BG-Satz (Unfallversicherung).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gewerk_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Gewerk gewerk;

    // Tatsaechlicher BG-Satz aus dem Beitragsbescheid. Wenn NULL, gilt der
    // Default-Satz aus dem zugeordneten Gewerk.
    @Column(name = "bg_satz_override", precision = 5, scale = 2)
    private BigDecimal bgSatzOverride;

    // --- Skonto auf Kundenrechnungen (Issue #472); geändert nur über SkontoEinstellungService ---
    @Enumerated(EnumType.STRING)
    @Column(name = "skonto_modus", nullable = false, length = 20)
    private SkontoModus skontoModus = SkontoModus.AUS;

    /** Vorgabe in Prozent; {@code null} = keine. */
    @Column(name = "skonto_prozent", precision = 5, scale = 2)
    private BigDecimal skontoProzent;

    @Column(name = "skonto_tage")
    private Integer skontoTage;

    /** Skonto aus beiden Feldern; nie {@code null}. */
    public Skonto skonto() {
        return new Skonto(skontoProzent, skontoTage);
    }

    /**
     * Frist in Tagen auf dem Schreiben dieser Stufe, mindestens 1. Einzige Stelle, die sagt, welche Spalte zu
     * welchem Schreiben gehört (Gegenstück {@link #setzeMahnfristen}).
     */
    public int mahnfristTage(Mahnstufe stufe) {
        return Math.max(1, switch (stufe) {
            case ZAHLUNGSERINNERUNG -> tageBisErsteMahnung;
            case ERSTE_MAHNUNG -> tageBisZweiteMahnung;
            case ZWEITE_MAHNUNG -> mahnverfahrenNeuesZahlungszielTage;
        });
    }

    /** Schreibt die Fristen auf Zahlungserinnerung, 1. und 2. Mahnung (Tage). */
    public void setzeMahnfristen(int zahlungserinnerung, int ersteMahnung, int zweiteMahnung) {
        this.tageBisErsteMahnung = zahlungserinnerung;
        this.tageBisZweiteMahnung = ersteMahnung;
        this.mahnverfahrenNeuesZahlungszielTage = zweiteMahnung;
    }
}
