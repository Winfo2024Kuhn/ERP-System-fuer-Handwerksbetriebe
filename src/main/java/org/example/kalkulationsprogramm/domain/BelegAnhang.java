package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Eine Datei, die zu einem Beleg dazugekommen ist, z. B. das Foto der unterschriebenen Lohnquittung. Anhänge kommen
 * nur dazu und werden nie geändert oder gelöscht; die Datei des Belegs selbst bleibt immer dieselbe.
 */
@Getter
@Setter
@Entity
@Table(name = "beleg_anhang")
public class BelegAnhang {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "beleg_id", nullable = false)
    private Beleg beleg;

    @Column(name = "original_dateiname", nullable = false)
    private String originalDateiname;

    @Column(name = "gespeicherter_dateiname", nullable = false)
    private String gespeicherterDateiname;

    @Column(name = "mime_type", nullable = false, length = 120)
    private String mimeType;

    /** SHA-256 des Dateiinhalts. */
    @Column(name = "datei_hash", nullable = false, length = 64)
    private String dateiHash;

    @Column(name = "hochgeladen_am", nullable = false)
    private LocalDateTime hochgeladenAm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hochgeladen_von_id")
    private Mitarbeiter hochgeladenVon;
}
