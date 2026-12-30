package org.example.kalkulationsprogramm.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Getter
@Setter
@Entity
public class Mitarbeiter {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Optimistisches Sperren: schuetzt gegen paralleles Speichern (auch aus
     * der Mobile-App, die keine Sperr-Oberflaeche hat).
     */
    @Version
    private Long version;

    @Column(nullable = false)
    private String vorname;

    @Column(nullable = false)
    private String nachname;

    private String strasse;
    private String plz;
    private String ort;

    @Column
    private String email;

    @Column
    private String telefon; // Mobiltelefon

    @Column
    private String festnetz; // Festnetznummer

    @Enumerated(EnumType.STRING)
    @Column
    private Qualifikation qualifikation;

    @Column
    private LocalDate geburtstag;

    @Column
    private LocalDate eintrittsdatum;

    /** Letzter Tag im Betrieb (V489). Am Tag danach stellt {@code service.austritt.AustrittTageslauf} auf nicht aktiv. */
    @Column
    private LocalDate austrittsdatum;

    @Column(nullable = false)
    private Boolean aktiv = true;

    /**
     * Wann zuletzt auf nicht aktiv gestellt wurde (V489), pflegt {@link #setAktiv}. Leer bei Aktiven und bei allen, die
     * schon vorher ausgeschieden waren. Nur Kennung für die Glocke (Organigramm), kein Austrittsdatum.
     */
    @Setter(AccessLevel.NONE)
    @Column(name = "nicht_aktiv_seit")
    private LocalDateTime nichtAktivSeit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MitarbeiterArt art = MitarbeiterArt.MENSCH;

    @Column(nullable = false)
    private Boolean fuehrtZeitkonto = true;

    @Column(precision = 10, scale = 2)
    private BigDecimal stundenlohn;

    @Enumerated(EnumType.STRING)
    @Column(name = "beschaeftigungsart", nullable = false)
    private Beschaeftigungsart beschaeftigungsart = Beschaeftigungsart.REGULAER;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "krankenkasse_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Krankenkasse krankenkasse;

    @Column(nullable = false)
    private Boolean kinderlos = false;

    @Column(name = "ist_geschaeftsfuehrer", nullable = false)
    private Boolean istGeschaeftsfuehrer = false;

    @Column(name = "kalkulatorischer_lohn_monat", precision = 12, scale = 2)
    private BigDecimal kalkulatorischerLohnMonat;

    @Column(name = "geldwert_vorteil_monat", precision = 12, scale = 2)
    private BigDecimal geldwertVorteilMonat;

    /** Wie die Person bezahlt wird (V452); Monatslohn nur über service.lohn.MitarbeiterMonatslohn. */
    @Enumerated(EnumType.STRING)
    @Column(name = "lohnart", nullable = false, length = 20)
    private Lohnart lohnart = Lohnart.STUNDENLOHN;

    /** Fester Lohn je Monat, nur bei {@link Lohnart#MONATSLOHN}, sonst leer. */
    @Column(name = "fester_monatslohn", precision = 10, scale = 2)
    private BigDecimal festerMonatslohn;

    /**
     * Arbeitet nur im Büro: zählt im Stundensatz-Rechner mit 0 verkaufbaren Stunden und ohne
     * Hinweise zu fehlenden Zeitbuchungen. Zeiterfassung und Zeitkonto bleiben unberührt.
     */
    @Column(name = "keine_verkaufbaren_stunden", nullable = false)
    private Boolean keineVerkaufbarenStunden = false;

    /**
     * Nur beim Geschäftsführer (V453): Stunden pro Woche, die er selbst produktiv arbeitet
     * (Baustelle, Werkstatt), 0–80. Der Stundensatz-Rechner rechnet damit statt mit dem Zeitkonto
     * (Fachregel 11). Leer = nicht angegeben; bei allen anderen Personen immer leer.
     */
    @Column(name = "produktive_stunden_woche", precision = 5, scale = 2)
    private BigDecimal produktiveStundenProWoche;

    @Column
    private Integer jahresUrlaub;

    /**
     * Manuelle Urlaubskorrektur (in Tagen).
     * Positiv = zusätzliche Tage, Negativ = weniger Tage.
     */
    @Column
    private Integer urlaubsKorrektur;

    /**
     * Anmelde-Code der Handy-App, nur als SHA-256-Hash zum Suchen (V461). Gebildet, gesucht und erneuert
     * wird er ausschließlich über {@code service/anmeldecode/} ({@code AnmeldeCodes}); den Code selbst
     * speichert das Programm nie im Klartext.
     */
    @JsonIgnore
    @Column(name = "anmelde_code_hash", length = 64, unique = true)
    private String anmeldeCodeHash;

    /**
     * Derselbe Code verschlüsselt ({@code MailSecretService}), damit das Büro ihn wieder anzeigen kann.
     * Leer, wenn kein Schlüssel eingerichtet war – dann gilt der Code weiter, ist aber nicht mehr anzeigbar.
     */
    @JsonIgnore
    @Column(name = "anmelde_code_verschluesselt", length = 255)
    private String anmeldeCodeVerschluesselt;

    /**
     * Feste Kennung eines System-Mitarbeiters ({@link MitarbeiterArt#SYSTEM}), z. B. {@code __SYSTEM_FUNNEL__}
     * für „Webseite“ (V461, vorher in {@code login_token}). Kein Geheimnis und kein Anmelde-Code: Mit ihr
     * kann sich niemand anmelden.
     */
    @Column(name = "system_kennung", length = 64, unique = true)
    private String systemKennung;

    /** Aufgabe im Betrieb (V489), unabhängig von der Qualifikation. */
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "position_id")
    private MitarbeiterPosition position;

    // N:M Beziehung - Mitarbeiter kann mehreren Abteilungen angehören
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "mitarbeiter_abteilung", joinColumns = @JoinColumn(name = "mitarbeiter_id"), inverseJoinColumns = @JoinColumn(name = "abteilung_id"))
    private Set<Abteilung> abteilungen = new HashSet<>();

    @OneToMany(mappedBy = "mitarbeiter", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MitarbeiterDokument> dokumente = new ArrayList<>();

    @OneToMany(mappedBy = "mitarbeiter", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MitarbeiterNotiz> notizen = new ArrayList<>();

    @OneToMany(mappedBy = "mitarbeiter", cascade = CascadeType.ALL)
    private List<Lohnabrechnung> lohnabrechnungen = new ArrayList<>();

    /** Merkt beim Wechsel auf nicht aktiv den Zeitpunkt ({@link #getNichtAktivSeit()}). */
    public void setAktiv(Boolean aktiv) {
        boolean warAktiv = !Boolean.FALSE.equals(this.aktiv);
        boolean wirdAktiv = !Boolean.FALSE.equals(aktiv);
        if (wirdAktiv) {
            nichtAktivSeit = null;
        } else if (warAktiv) {
            nichtAktivSeit = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);
        }
        this.aktiv = aktiv;
    }
}
