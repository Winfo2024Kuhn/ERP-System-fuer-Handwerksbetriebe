package org.example.kalkulationsprogramm.dto.Mitarbeiter;

import lombok.Data;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class MitarbeiterDto {
    private Long id;
    private String vorname;
    private String nachname;
    private String strasse;
    private String plz;
    private String ort;
    private String email;
    private String telefon;
    private String festnetz;
    private String qualifikation;
    /** Aufgabe im Betrieb (z. B. Werkstattleiter), beide null ohne Position. */
    private Long positionId;
    private String positionName;
    private BigDecimal stundenlohn;
    private Integer jahresUrlaub;
    private LocalDate geburtstag;
    private LocalDate eintrittsdatum;
    /** Letzter Tag im Betrieb, null = keiner eingetragen. */
    private LocalDate austrittsdatum;
    private Boolean aktiv;
    private MitarbeiterArt art;
    private Boolean fuehrtZeitkonto;
    private List<Long> abteilungIds;
    private String abteilungNames; // Komma-separierte Namen für Anzeige
    /** Hat der Mitarbeiter einen Anmelde-Code für die Handy-App? Den Code selbst liefert nur {@code /anmelde-code}. */
    private boolean hatAnmeldeCode;

    // Lohn-/Sozialversicherungs-Felder (siehe V297__mitarbeiter_sv_felder.sql).
    private String beschaeftigungsart;
    private String beschaeftigungsartLabel;
    private Long krankenkasseId;
    private String krankenkasseName;
    private Boolean kinderlos;

    // Geschaeftsfuehrer-Felder (siehe V300__mitarbeiter_geschaeftsfuehrer.sql).
    // Wenn istGeschaeftsfuehrer=true, fliesst kalkulatorischerLohnMonat statt
    // echtes Brutto in die Lohnsumme des Verrechnungslohn-Rechners ein.
    private Boolean istGeschaeftsfuehrer;
    private BigDecimal kalkulatorischerLohnMonat;
    private BigDecimal geldwertVorteilMonat;

    // Lohnart (V452). monatslohnAktuell nur in der Antwort: wirksamer Monatslohn im laufenden
    // Monat (MONATSLOHN -> festerMonatslohn, MINIJOB_GRENZE -> Grenze des Monats, sonst null).
    private String lohnart;
    private BigDecimal festerMonatslohn;
    private Boolean keineVerkaufbarenStunden;
    private BigDecimal monatslohnAktuell;
    /** Nur beim Geschäftsführer: produktive Stunden pro Woche (0–80), sonst null (V453). */
    private BigDecimal produktiveStundenProWoche;
}
