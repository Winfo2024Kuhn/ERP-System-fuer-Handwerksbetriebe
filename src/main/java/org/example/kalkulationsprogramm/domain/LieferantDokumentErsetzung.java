package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Die Antwort, ob eine Auftragsbestätigung eine ältere mit anderer Nummer ersetzt ({@code service/fassung}).
 * Höchstens eine Nachfolgerin je alter AB; das sichert in PostgreSQL ein Teilindex.
 *
 * <p>Die Belege stehen nur als ID hier. Löscht jemand einen davon, löscht die Datenbank die Antwort mit.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "lieferant_dokument_ersetzung", uniqueConstraints = @UniqueConstraint(
        name = "uk_lieferant_dokument_ersetzung_paar", columnNames = { "neu_dokument_id", "alt_dokument_id" }))
public class LieferantDokumentErsetzung {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "neu_dokument_id", nullable = false)
    private Long neuDokumentId;

    @Column(name = "alt_dokument_id", nullable = false)
    private Long altDokumentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ErsetzungsEntscheidung entscheidung;

    /** Benutzer ({@link FrontendUserProfile}); {@code null}, wenn es ihn nicht mehr gibt. */
    @Column(name = "entschieden_von_id")
    private Long entschiedenVonId;

    @Column(name = "entschieden_am", nullable = false)
    private LocalDateTime entschiedenAm;

    /** Erst das Bestätigen hat die Belege verknüpft. Nur dann löst „Rückgängig“ die Verknüpfung wieder. */
    @Column(name = "verknuepfung_angelegt", nullable = false)
    private boolean verknuepfungAngelegt;

    public LieferantDokumentErsetzung(Long neuDokumentId, Long altDokumentId, ErsetzungsEntscheidung entscheidung,
            Long entschiedenVonId, boolean verknuepfungAngelegt) {
        this.neuDokumentId = neuDokumentId;
        this.altDokumentId = altDokumentId;
        this.entscheidung = entscheidung;
        this.entschiedenVonId = entschiedenVonId;
        this.entschiedenAm = LocalDateTime.now();
        this.verknuepfungAngelegt = verknuepfungAngelegt;
    }
}
