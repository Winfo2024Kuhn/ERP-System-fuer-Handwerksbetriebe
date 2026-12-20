package org.example.kalkulationsprogramm.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Bankverbindung eines Lieferanten (1:n, V472). Neue IBANs aus eingelesenen Rechnungen entstehen
 * immer unbestätigt ({@code service/lieferantbankverbindung/BankverbindungAbgleich}); bestätigt wird
 * nur mit dem Recht „Rechnungen genehmigen“. In die Sammelüberweisung kommen nur bestätigte, aktive
 * Verbindungen. Es gibt kein Löschen, nur {@link #aktiv} (Nachvollziehbarkeit). IBAN ohne Leerzeichen,
 * groß, geprüft über {@code util/IbanPruefung}.
 */
@Getter
@Setter
@Entity
@Table(name = "lieferant_bankverbindung",
        uniqueConstraints = @UniqueConstraint(name = "uk_lieferant_bankverbindung_iban",
                columnNames = { "lieferant_id", "iban" }))
public class LieferantBankverbindung {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lieferant_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Lieferanten lieferant;

    @Column(nullable = false, length = 34)
    private String iban;

    @Column(length = 11)
    private String bic;

    @Column(length = 140)
    private String kontoinhaber;

    @Column(name = "bank_name", length = 140)
    private String bankName;

    @Column(nullable = false)
    private boolean bestaetigt;

    private LocalDateTime bestaetigtAm;

    @Column(length = 200)
    private String bestaetigtVon;

    private LocalDate zuletztGesehenAm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BankverbindungQuelle quelle;

    @Column(nullable = false)
    private boolean aktiv = true;

    @Column(nullable = false)
    private boolean standard;

    @Column(nullable = false)
    private LocalDateTime erstelltAm;

    /** Als geprüft markieren (wer und wann). */
    public void bestaetige(String von, LocalDateTime am) {
        this.bestaetigt = true;
        this.bestaetigtVon = von;
        this.bestaetigtAm = am;
    }

    /** Bestätigung zurücknehmen, z. B. wenn jemand ohne Recht die IBAN ändert. */
    public void hebeBestaetigungAuf() {
        this.bestaetigt = false;
        this.bestaetigtVon = null;
        this.bestaetigtAm = null;
    }

    /** Darf in eine Überweisung: aktiv und bestätigt. */
    public boolean istUeberweisbar() {
        return aktiv && bestaetigt;
    }
}
