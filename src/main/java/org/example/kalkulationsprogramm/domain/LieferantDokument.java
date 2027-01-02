package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Dokument eines Lieferanten (Anfrage, Auftragsbestätigung, Lieferschein,
 * Rechnung).
 * Unterstützt:
 * - Referenz auf LieferantEmailAttachment (kein Kopieren von Dateien)
 * - Prozentuale Zuordnung zu Projekten
 * - Rekursive Verknüpfung für Dokumentenketten
 * - Optionale Geschäftsmetadaten (1:1 mit LieferantGeschaeftsdokument)
 */
@Getter
@Setter
@Entity
@EntityListeners(ZeugnisDokumentBeobachter.class)
@Table(name = "lieferant_dokument")
public class LieferantDokument {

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

    // Referenz auf Email-Anhang (optional - kann auch manuell hochgeladen sein)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attachment_id")
    private EmailAttachment attachment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LieferantDokumentTyp typ;

    // Fallback für manuell hochgeladene Dokumente ohne Email-Anhang
    private String originalDateiname;
    /**
     * Die Anzeige-Datei. Nach Möglichkeit immer ein PDF: das PDF des Lieferanten oder – bei einer
     * reinen XML-E-Rechnung – die vom Programm erzeugte Lesefassung (siehe {@link #lesefassung}).
     */
    private String gespeicherterDateiname;

    /**
     * Gespeicherter Name der Original-XML einer E-Rechnung, die neben der Anzeige-Datei liegt
     * ({@code null} = Beleg ohne XML). Maßgeblich ist immer diese XML; sie wird nie verändert
     * und nie automatisch gelöscht – nur wenn ein Admin den Beleg selbst löscht.
     */
    @Column(name = "original_xml_dateiname")
    private String originalXmlDateiname;

    /**
     * {@code true} nur, wenn das Anzeige-PDF vom Programm aus der XML erzeugt wurde
     * ({@code service/erechnung/ERechnungLesefassung}). Kommt später das echte PDF des
     * Lieferanten, ersetzt es die Lesefassung und das Feld ist wieder {@code false}.
     */
    @Column(nullable = false)
    private boolean lesefassung = false;

    @Column(nullable = false)
    private LocalDateTime uploadDatum;

    @Column(nullable = false)
    private boolean ausgeblendet = false;

    /**
     * Darf dieses Werkstoffzeugnis in einzelne Zeugnisse geteilt werden? {@code false} nur bei Dokumenten, die es vor
     * der Aufteilung schon gab (V493, docs/WERKSTOFFZEUGNISSE.md); wird nie nachträglich geändert.
     */
    @Column(name = "zeugnis_aufteilen", nullable = false, updatable = false)
    private boolean zeugnisAufteilen = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by_id")
    private Mitarbeiter uploadedBy;

    // Verknuepfung zum Scan: Ein Lieferschein oder eine geprüfte Rechnung mit
    // Lieferant steht als dieses Dokument in der Bestellkette (Regeln:
    // service/beleg/BelegKette). Die Datei bleibt am Beleg.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "beleg_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Beleg beleg;

    // Geschäftsmetadaten (1:1 optional) - durch KI extrahiert
    @OneToOne(mappedBy = "dokument", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private LieferantGeschaeftsdokument geschaeftsdaten;

    // Prozentuale Zuordnung zu Projekten (ersetzt alte M:N)
    @OneToMany(mappedBy = "dokument", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 50)
    private Set<LieferantDokumentProjektAnteil> projektAnteile = new HashSet<>();

    // Rekursive Verknüpfung: Dokument-Kette (z.B. Rechnung -> Lieferschein -> AB ->
    // Anfrage)
    @ManyToMany
    @JoinTable(name = "lieferant_dokument_verknuepfung", joinColumns = @JoinColumn(name = "dokument_id"), inverseJoinColumns = @JoinColumn(name = "verknuepft_id"))
    @BatchSize(size = 50)
    private Set<LieferantDokument> verknuepfteDokumente = new HashSet<>();

    // Inverse Seite der Verknüpfung (Dokumente, die DIESES Dokument verknüpft
    // haben)
    @ManyToMany(mappedBy = "verknuepfteDokumente")
    @BatchSize(size = 50)
    private Set<LieferantDokument> verknuepftVon = new HashSet<>();

    @PrePersist
    protected void onCreate() {
        if (uploadDatum == null) {
            uploadDatum = LocalDateTime.now();
        }
    }

    /**
     * Gibt den Dateinamen zurück - priorisiert Attachment, dann Fallback.
     */
    public String getEffektiverDateiname() {
        if (attachment != null) {
            return attachment.getOriginalFilename();
        }
        return originalDateiname;
    }

    /** So heißt das Dokument in Listen und Hinweisen; {@code null}, wenn es weder Nummer noch Dateiname gibt. */
    public String nummerOderDateiname() {
        String nummer = geschaeftsdaten == null ? null : geschaeftsdaten.getDokumentNummer();
        String name = nummer == null || nummer.isBlank() ? getEffektiverDateiname() : nummer;
        return name == null || name.isBlank() ? null : name;
    }

    /**
     * Gibt den gespeicherten Dateinamen zurück - priorisiert Attachment, dann
     * Fallback.
     */
    public String getEffektiverGespeicherterDateiname() {
        if (attachment != null) {
            return attachment.getStoredFilename();
        }
        return gespeicherterDateiname;
    }

    /**
     * Ist eine Datei hinterlegt, am Mail-Anhang oder unter dem eigenen Namen? Dieselben zwei Namen sucht der Download
     * ({@code LieferantDokumentDateiService}); bei Scans verweist der eigene Name auf die Datei des Belegs.
     */
    public boolean hatDatei() {
        return attachment != null && hatText(attachment.getStoredFilename()) || hatText(gespeicherterDateiname);
    }

    private static boolean hatText(String wert) {
        return wert != null && !wert.isBlank();
    }

    /**
     * Lieferant setzen; eine Bankverbindung des alten Lieferanten an den Geschäftsdaten fällt dabei weg
     * ({@link LieferantGeschaeftsdokument#entferneFremdeBankverbindung()}). Eine Stelle für alle Schreibwege.
     */
    public void setLieferant(Lieferanten lieferant) {
        this.lieferant = lieferant;
        if (geschaeftsdaten != null) {
            geschaeftsdaten.entferneFremdeBankverbindung();
        }
    }
}
