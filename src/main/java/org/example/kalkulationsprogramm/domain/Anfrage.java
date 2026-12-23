package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.ColumnDefault;

@Entity
@Table(name = "anfrage")
@EntityListeners(AnfrageAntwortBeobachter.class)
@Getter
@Setter
public class Anfrage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Optimistisches Sperren: schuetzt gegen paralleles Speichern (auch aus
     * der Mobile-App, die keine Sperr-Oberflaeche hat).
     */
    @Version
    private Long version;

    private String bauvorhaben;
    private BigDecimal betrag;

    private LocalDate emailVersandDatum;

    private LocalDate anlegedatum;

    /**
     * Eigene Nummer der Anfrage, vergeben beim Anlegen, wenn der Betrieb dafür ein Muster eingestellt hat;
     * sonst {@code null}. Nicht verwechseln mit der Nummer des Angebots zur Anfrage.
     */
    @Column(name = "anfragenummer", length = 60)
    private String anfragenummer;

    // Optionales Profilbild für Anfrages-Kacheln
    private String bildUrl;

    private String projektStrasse;
    private String projektPlz;
    private String projektOrt;

    @Column(length = 1000)
    private String kurzbeschreibung;

    @OneToMany(mappedBy = "anfrage", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AnfrageDokument> dokumente = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "anfrage_kunden_emails", joinColumns = @JoinColumn(name = "anfrage_id"))
    @Column(name = "email")
    private List<String> kundenEmails = new ArrayList<>();

    @ManyToOne
    @JoinColumn(name = "kunde_id")
    private Kunde kunde;

    @ManyToOne
    @JoinColumn(name = "projekt_id")
    private Projekt projekt;

    @ColumnDefault("CURRENT_TIMESTAMP(6)")
    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private boolean abgeschlossen = false;

    @OneToMany(mappedBy = "anfrage", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<AnfrageNotiz> notizen = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (anlegedatum == null) {
            anlegedatum = LocalDate.now();
        }
    }
}
