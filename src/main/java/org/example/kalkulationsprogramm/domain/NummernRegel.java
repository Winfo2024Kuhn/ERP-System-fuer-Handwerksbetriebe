package org.example.kalkulationsprogramm.domain;

import java.util.EnumMap;
import java.util.Map;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Regel eines Nummernkreises (V473), eine Zeile je {@link NummernBereich}. Geschrieben wird sie nur von
 * {@code service.nummern.NummernEinstellungen}, jede Änderung steht im {@link NummernProtokoll}.
 */
@Entity
@Table(name = "nummern_regel")
@Getter
@Setter
public class NummernRegel {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "bereich", length = 20, columnDefinition = "VARCHAR(20)")
    private NummernBereich bereich;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private NummernFormat format;

    @Column(name = "muster", nullable = false, length = 40)
    private String muster;

    @Column(name = "praefix", nullable = false, length = 10)
    private String praefix = "";

    @Column(name = "suffix", nullable = false, length = 10)
    private String suffix = "";

    @Enumerated(EnumType.STRING)
    @Column(name = "zaehlt_neu", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private NummernZeitraum zaehltNeu;

    @Enumerated(EnumType.STRING)
    @Column(name = "zaehlt_je", nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private NummernZaehlbereich zaehltJe;

    /** Womit {NR} in jedem neuen Zeitraum bzw. bei jedem Kunden beginnt (0 oder 1). */
    @Column(name = "erste_zahl", nullable = false)
    private int ersteZahl = 1;

    @Column(name = "folgedokumente_uebernehmen", nullable = false)
    private boolean folgedokumenteUebernehmen;

    /** Zählt bei jeder echten Änderung hoch; ein veralteter Stand aus der Oberfläche ergibt 409. */
    @Column(name = "version", nullable = false)
    private long version;

    /** Text vor der Nummer je Dokumenttyp, nur bei {@link NummernBereich#DOKUMENT}. */
    @ElementCollection
    @CollectionTable(name = "nummern_dokument_praefix", joinColumns = @JoinColumn(name = "bereich"))
    @MapKeyColumn(name = "typ", length = 30, columnDefinition = "VARCHAR(30)")
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "praefix", nullable = false, length = 10)
    private Map<AusgangsGeschaeftsDokumentTyp, String> dokumentPraefixe = new EnumMap<>(AusgangsGeschaeftsDokumentTyp.class);
}
