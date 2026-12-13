package org.example.kalkulationsprogramm.service.einordnung;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;

/**
 * Einordnung einer Mail: Ablage (Posteingang, Newsletter, Spam), Verdacht, wer entschieden hat und
 * warum. Eingebettet in {@code Email} (Spalten {@code einordnung_*} und {@code eingeordnet_am}).
 *
 * <p><b>Ein Besitzer:</b> Die Klasse hat nur Getter. Ändern kann sie allein der Kern
 * {@link EinordnungService} über die paketinternen Methoden; die Klasse liegt deshalb im
 * Einordnungs-Paket und nicht unter {@code domain}. Abfragen setzen die Spalten nie direkt
 * ({@code EinordnungSchreibstellenTest}).</p>
 */
@Embeddable
@Getter
public class Einordnung {

    @Enumerated(EnumType.STRING)
    @Column(name = "einordnung_kategorie", length = 20)
    private EinordnungKategorie kategorie;

    @Enumerated(EnumType.STRING)
    @Column(name = "einordnung_verdacht", length = 20)
    private EinordnungVerdacht verdacht;

    @Enumerated(EnumType.STRING)
    @Column(name = "einordnung_quelle", length = 20)
    private EinordnungQuelle quelle;

    /** Kürzel der Belege, kommagetrennt (z. B. {@code PUNKTE_92} oder {@code ZUGEORDNET}). */
    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(name = "einordnung_belege")
    private String belege;

    /** Ändert sich nur, wenn die Kategorie wechselt (Grundlage für das spätere Ausblenden nach 30 Tagen). */
    @Column(name = "eingeordnet_am")
    private LocalDateTime eingeordnetAm;

    /** Version der Entscheidungsregel bei automatischer Einordnung, sonst leer. */
    @Column(name = "einordnung_regel_version")
    private Integer regelVersion;

    /** Leere Einordnung (noch nicht eingeordnet). Öffentlich nur für JPA und {@code Email}. */
    public Einordnung() {
        // für JPA
    }

    /** Wurde die Mail schon eingeordnet? */
    public boolean istEingeordnet() {
        return kategorie != null;
    }

    /** Hat ein Mensch entschieden oder ist die Mail geschützt? Dann rührt die Automatik sie nicht an. */
    public boolean istVonHandOderGeschuetzt() {
        return quelle == EinordnungQuelle.HAND || quelle == EinordnungQuelle.SCHUTZ;
    }

    /** „Vielleicht Spam“? */
    public boolean hatVerdacht() {
        return verdacht != null;
    }

    /**
     * Neue Einordnung ohne Verdacht. {@code eingeordnetAm} wird nur bei einem Wechsel der Kategorie neu
     * gesetzt.
     */
    void setze(EinordnungKategorie neueKategorie, EinordnungQuelle neueQuelle, String neueBelege,
            Integer neueRegelVersion, LocalDateTime jetzt) {
        setze(neueKategorie, neueQuelle, neueBelege, neueRegelVersion, jetzt, null);
    }

    /**
     * Neue Einordnung mit Verdacht ({@code null} = keiner). Jede neue Einordnung ersetzt einen alten
     * Verdacht – eine Entscheidung von Hand löscht ihn so immer.
     */
    void setze(EinordnungKategorie neueKategorie, EinordnungQuelle neueQuelle, String neueBelege,
            Integer neueRegelVersion, LocalDateTime jetzt, EinordnungVerdacht neuerVerdacht) {
        if (neueKategorie != kategorie || eingeordnetAm == null) {
            eingeordnetAm = jetzt;
        }
        kategorie = neueKategorie;
        quelle = neueQuelle;
        belege = neueBelege;
        regelVersion = neueRegelVersion;
        verdacht = neuerVerdacht;
    }
}
