package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * BWA-Datei vom Steuerberater (per Mail oder hochgeladen) oder eine von Hand angelegte BWA.
 *
 * <p>Die Zeilen ({@link BwaPosition}) liest {@code service.bwa.BwaLeseService} zuerst lokal aus
 * der PDF, eine KI nur mit ausdrücklicher Zustimmung. Gespeichert werden nur Konten der
 * laufenden Kosten (keine Löhne, kein Privat, keine Erlöse). Nur eine
 * {@link BwaDokumentArt#SUMMEN_SALDEN} mit Zeilen zählt für den Stundensatz-Rechner;
 * eine Freigabe gibt es nicht.</p>
 */
@Getter
@Setter
@Entity
@Table(name = "bwa_upload")
public class BwaUpload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BwaTyp typ;

    @Column(nullable = false)
    private Integer jahr;

    /** Monat (1-12), {@code null} = Jahreswerte. */
    private Integer monat;

    private String originalDateiname;

    /**
     * Name der gespeicherten Datei: bei {@link BwaHerkunft#EMAIL} der Mail-Anhang im
     * Anhang-Ordner, bei {@link BwaHerkunft#HOCHGELADEN} eine UUID in der BWA-Ablage,
     * bei {@link BwaHerkunft#HAND} {@code null}.
     */
    private String gespeicherterDateiname;

    @Column(nullable = false)
    private LocalDateTime uploadDatum;

    /** Letzter Leseversuch (lokal oder KI); {@code null} = noch nie versucht. */
    private LocalDateTime analyseDatum;

    @Enumerated(EnumType.STRING)
    @Column(name = "dokument_art", length = 20, nullable = false)
    private BwaDokumentArt dokumentArt = BwaDokumentArt.UNBEKANNT;

    @Enumerated(EnumType.STRING)
    @Column(name = "lese_status", length = 20, nullable = false)
    private BwaLeseStatus leseStatus = BwaLeseStatus.NICHT_GELESEN;

    /** Quelle des letzten Lesens; {@code null} = noch nicht (erfolgreich) gelesen. */
    @Enumerated(EnumType.STRING)
    @Column(name = "lese_quelle", length = 10)
    private BwaLeseQuelle leseQuelle;

    @Enumerated(EnumType.STRING)
    @Column(name = "kontenrahmen", length = 10, nullable = false)
    private BwaKontenrahmen kontenrahmen = BwaKontenrahmen.UNBEKANNT;

    @Enumerated(EnumType.STRING)
    @Column(name = "herkunft", length = 15, nullable = false)
    private BwaHerkunft herkunft = BwaHerkunft.EMAIL;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "steuerberater_id")
    private SteuerberaterKontakt steuerberater;

    /** Quellmail, aus der die BWA importiert wurde. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "email_id")
    private Email sourceEmail;

    @OneToMany(mappedBy = "bwaUpload", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BwaPosition> positionen = new ArrayList<>();

    /**
     * „Ergebnis vor Steuern“ seit Jahresbeginn aus einer {@link BwaDokumentArt#AUSWERTUNG}
     * (gelesen von {@code service.bwa.BwaErgebnisLeser}); {@code null} = nicht sicher lesbar
     * oder keine Auswertung. Nur zum Vergleich in der Erfolgsanalyse.
     */
    @Column(name = "ergebnis_vor_steuern_kumuliert", precision = 14, scale = 2)
    private java.math.BigDecimal ergebnisVorSteuernKumuliert;

    /** Zählt diese BWA für den Stundensatz-Rechner (sofern sie Zeilen hat)? */
    public boolean zaehltFuerStundensatz() {
        return dokumentArt == BwaDokumentArt.SUMMEN_SALDEN;
    }

    @PrePersist
    protected void onCreate() {
        if (uploadDatum == null) {
            uploadDatum = LocalDateTime.now();
        }
    }
}
