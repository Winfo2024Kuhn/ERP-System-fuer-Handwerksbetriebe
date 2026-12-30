package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
public class LieferantReklamation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Optimistisches Sperren: schuetzt gegen paralleles Speichern (auch aus
     * der Mobile-App, die keine Sperr-Oberflaeche hat).
     */
    @Version
    private Long version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lieferant_id", nullable = false)
    private Lieferanten lieferant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lieferschein_id")
    private LieferantDokument lieferschein;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "erstellt_von_id")
    private Mitarbeiter erstelltVon;

    /**
     * Aus welcher Wareneingangskontrolle sie stammt; {@code null} = von Hand angelegt. Bleibt für immer, auch wenn an
     * der Kontrolle inzwischen eine neuere hängt: Text und Fotos gehören zum Nachweis.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wareneingang_kontrolle_id")
    private WareneingangKontrolle kontrolle;

    @Column(nullable = false)
    private LocalDateTime erstelltAm;

    @Column(columnDefinition = "TEXT")
    private String beschreibung;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private ReklamationStatus status = ReklamationStatus.OFFEN;

    @OneToMany(mappedBy = "reklamation", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<LieferantBild> bilder = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        if (erstelltAm == null) {
            erstelltAm = LocalDateTime.now();
        }
    }

    /** Gehört zum Nachweis und lässt sich deshalb nicht löschen. */
    public boolean stammtAusKontrolle() {
        return kontrolle != null;
    }
}
