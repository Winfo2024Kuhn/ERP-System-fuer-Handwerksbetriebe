package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Singleton-Konfiguration des Kassenbuchs (max. 1 Zeile).
 *
 * Steuert:
 *   - Kassen-Mindestbestand: KasseSaldoService verhindert Buchungen, die den Saldo
 *     unter diesen Wert fallen lassen wuerden. Default 0 EUR.
 *   - Ehegattengehalt-Automatik: Monatlicher Scheduler bucht am konfigurierten
 *     Tag den Monatslohn der gewaehlten Person (ehegattengehaltMitarbeiter) als
 *     Kassenausgabe, mit Lohnquittung als Belegdatei. Das Buchungskonto ist hart "4120 Loehne
 *     & Gehaelter" (siehe V307) — Ehegattengehalt ist rein buchhalterisch, der
 *     Handwerker soll kein Konto auswaehlen muessen. Keine Kostenstelle.
 *     Wenn der Bar-Saldo nicht reicht, wird vorher automatisch eine Privatein-
 *     lage in genau passender Hoehe gebucht (Privateinlage-Sachkonto unten).
 *
 * letzteBuchungJahrmonat ist die Idempotenz-Sperre: pro YYYY-MM nur einmal
 * buchen, auch wenn der Scheduler mehrfach laeuft.
 */
@Getter
@Setter
@Entity
@Table(name = "kasse_einstellung")
public class KasseEinstellung {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal mindestbestand = BigDecimal.ZERO;

    @Column(name = "ehegattengehalt_aktiv", nullable = false)
    private boolean ehegattengehaltAktiv = false;

    /**
     * Tag des Monats (1-28). Max. 28, damit jeder Monat denselben Stichtag
     * haben kann.
     */
    @Column(name = "ehegattengehalt_tag")
    private Integer ehegattengehaltTag;

    /**
     * Wer das Ehegattengehalt bekommt (V452). Der Betrag steht nicht hier, sondern am Mitarbeiter
     * (Lohnart Monatslohn oder Minijob-Grenze) und wird zum Buchungszeitpunkt über
     * {@code MitarbeiterMonatslohn} gelesen – einmal eingestellt, keine zweite Stelle.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ehegattengehalt_mitarbeiter_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Mitarbeiter ehegattengehaltMitarbeiter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "privateinlage_sachkonto_id")
    private Sachkonto privateinlageSachkonto;

    @Column(name = "letzte_buchung_jahrmonat", length = 7)
    private String letzteBuchungJahrmonat;

    @Column(name = "aktualisiert_am")
    private LocalDateTime aktualisiertAm;

    // ===================== Angaben fuer den Steuerberater-Export (DATEV, V372) =====================

    /** DATEV-Beraternummer fuer den EXTF-700-CSV-Export. */
    @Column(name = "datev_beraternummer", length = 7)
    private String datevBeraternummer;

    /** DATEV-Mandantennummer fuer den EXTF-700-CSV-Export. */
    @Column(name = "datev_mandantennummer", length = 5)
    private String datevMandantennummer;

    /** Startmonat des Wirtschaftsjahres (1-12, Standard Januar) -- bestimmt, in welches WJ ein Exportmonat faellt. */
    @Column(name = "wirtschaftsjahr_beginn_monat", nullable = false)
    private Integer wirtschaftsjahrBeginnMonat = 1;

    /** Sachkonto-Nummer der Kasse -- Gegenkonto im DATEV-Export bei Barbuchungen. */
    @Column(name = "kassenkonto_nummer", length = 8)
    private String kassenkontoNummer = "1000";

    /** Sachkonto-Nummer der Bank -- Gegenkonto im DATEV-Export bei Bankbuchungen. */
    @Column(name = "bankkonto_nummer", length = 8)
    private String bankkontoNummer = "1200";

    @PreUpdate
    @PrePersist
    void onSave() {
        aktualisiertAm = LocalDateTime.now();
        if (mindestbestand == null) {
            mindestbestand = BigDecimal.ZERO;
        }
    }
}
