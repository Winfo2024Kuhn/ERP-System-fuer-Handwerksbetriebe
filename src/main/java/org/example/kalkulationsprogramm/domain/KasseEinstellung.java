package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Einstellungen der Kasse (höchstens eine Zeile): Mindestbestand, Ehegattengehalt und die Angaben für den
 * Steuerberater-Export.
 *
 * <p>Das Ehegattengehalt bucht niemand von selbst: Ist es eingeschaltet, erinnert das Programm ab
 * {@link #ehegattengehaltErinnerungAb} jeden Monat ({@code service/kasse/EhegattengehaltFaelligkeit}). Gebucht wird
 * erst, wenn jemand bestätigt, dass das Geld übergeben ist. Welche Monate erledigt sind, steht in
 * {@link EhegattengehaltZahlung}.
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

    /** Bar aus der Kasse oder per Überweisung (steht dann nicht im Kassenbuch). */
    @Enumerated(EnumType.STRING)
    @Column(name = "ehegattengehalt_zahlweg", nullable = false, length = 20)
    private EhegattengehaltZahlweg ehegattengehaltZahlweg = EhegattengehaltZahlweg.BAR;

    /** Erster Monat (JJJJ-MM), an den das Programm erinnert; gesetzt beim Einschalten. */
    @Column(name = "ehegattengehalt_erinnerung_ab", length = 7)
    private String ehegattengehaltErinnerungAb;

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
