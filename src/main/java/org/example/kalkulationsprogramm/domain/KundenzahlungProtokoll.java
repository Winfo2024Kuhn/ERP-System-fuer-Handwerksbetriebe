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
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Zahlung, Änderung oder Rücknahme auf einer Kundenrechnung ohne eigenes Ausgangsdokument (hochgeladen oder von Hand
 * erfasst). Nur anhängen, nie ändern. Eigene Rechnungen stehen in {@link AusgangsGeschaeftsDokumentAudit}.
 */
@Entity
@Table(name = "kundenzahlung_protokoll")
@Getter
@NoArgsConstructor
public class KundenzahlungProtokoll {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Ohne Fremdschlüssel: Der Eintrag bleibt, wenn die Rechnung gelöscht wird. */
    @Column(name = "rechnung_id", nullable = false)
    private Long rechnungId;

    @Column(nullable = false)
    private String rechnungsnummer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AusgangsGeschaeftsDokumentAuditAktion aktion;

    /** Betrag, Datum und Abzug als Text. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String grund;

    /** Benutzerprofil; {@code null} = nicht bekannt. */
    @Column(name = "bearbeiter_id")
    private Long bearbeiterId;

    @Column(name = "ip_adresse", length = 45)
    private String ipAdresse;

    @Column(nullable = false)
    private LocalDateTime zeitpunkt = LocalDateTime.now();

    public KundenzahlungProtokoll(ProjektGeschaeftsdokument rechnung, AusgangsGeschaeftsDokumentAuditAktion aktion,
            String grund, Long bearbeiterId, String ipAdresse) {
        this.rechnungId = rechnung.getId();
        this.rechnungsnummer = rechnung.getDokumentid();
        this.aktion = aktion;
        this.grund = grund;
        this.bearbeiterId = bearbeiterId;
        this.ipAdresse = ipAdresse;
    }
}
