package org.example.kalkulationsprogramm.dto.Mitarbeiter;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Setter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class MitarbeiterErstellenDto {
    private String vorname;
    private String nachname;
    private String strasse;
    private String plz;
    private String ort;
    private String email;
    private String telefon;
    private String festnetz;
    private String qualifikation;
    private BigDecimal stundenlohn;
    private Integer jahresUrlaub;
    private LocalDate geburtstag;
    private LocalDate eintrittsdatum;
    private Boolean aktiv;
    private MitarbeiterArt art;
    /** Null: bei Neuanlage true, bei Update bisherigen Wert beibehalten.
     * Änderungen bestehender Kontoführung erfordern eine atomare Versionsoperation. */
    private Boolean fuehrtZeitkonto;
    private List<Long> abteilungIds;
    private String beschaeftigungsart;
    private Long krankenkasseId;
    private Boolean kinderlos;
    private Boolean istGeschaeftsfuehrer;
    private BigDecimal kalkulatorischerLohnMonat;
    private BigDecimal geldwertVorteilMonat;
    /** STUNDENLOHN (Standard, auch wenn leer), MONATSLOHN oder MINIJOB_GRENZE. */
    private String lohnart;
    /** Nur bei MONATSLOHN, sonst wird leer gespeichert. */
    private BigDecimal festerMonatslohn;
    /** Fehlt: false. */
    private Boolean keineVerkaufbarenStunden;
    /** Nur beim Geschäftsführer, 0–80, leer = nicht angegeben; bei allen anderen wird leer gespeichert. */
    private BigDecimal produktiveStundenProWoche;
    /**
     * {@code true}, wenn das Formular die Lohnfelder wirklich mitschickt. Fehlt es oder ist es
     * {@code false}, bleiben die Lohnfelder beim Speichern unverändert.
     */
    private Boolean mitLohnfeldern;

    /** Aufgabe im Betrieb. Fehlt das Feld im JSON, bleibt sie unverändert; ausdrücklich null nimmt sie weg. */
    private Long positionId;
    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean positionGesendet;

    /** Letzter Tag im Betrieb. Fehlt das Feld im JSON, bleibt es unverändert; ausdrücklich null nimmt es weg. */
    private LocalDate austrittsdatum;
    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean austrittsdatumGesendet;

    public void setPositionId(Long positionId) {
        this.positionId = positionId;
        this.positionGesendet = true;
    }

    public void setAustrittsdatum(LocalDate austrittsdatum) {
        this.austrittsdatum = austrittsdatum;
        this.austrittsdatumGesendet = true;
    }
}
