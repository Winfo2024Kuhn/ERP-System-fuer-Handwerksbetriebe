package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Wohin die Kosten eines Belegs gehen, der kein Lieferanten-Dokument hat (Kassenbon, Ersatzbeleg, Parkschein): je Zeile
 * ein Projekt oder eine Kostenstelle, nie beides. Trägt eine einzige Kostenstelle den ganzen Beleg, steht sie statt
 * dessen direkt am Beleg ({@link Beleg#getKostenstelle()}) und es gibt keine Zeile.
 *
 * <p>Gerechnet wird wie an {@link LieferantDokumentProjektAnteil}: Projekt brutto, Kostenstelle netto. Mit
 * {@code streckungJahre} verteilen sich Kosten auf mehrere Jahre, z. B. eine Zertifizierung über 4 Jahre.
 */
@Getter
@Setter
@Entity
@Table(name = "beleg_kostenstellen_anteil")
public class BelegKostenstellenAnteil {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "beleg_id", nullable = false)
    private Beleg beleg;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "projekt_id")
    private Projekt projekt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kostenstelle_id")
    private Kostenstelle kostenstelle;

    /**
     * Prozentuale Zuordnung (0-100). Wird verwendet, wenn absoluterBetrag null
     * ist. Genau eines der beiden Felder muss gesetzt sein.
     */
    private Integer prozent;

    /**
     * Absoluter Betrag in EUR. Wenn gesetzt, hat er Vorrang vor prozent.
     */
    @Column(name = "absoluter_betrag", precision = 15, scale = 2)
    private BigDecimal absoluterBetrag;

    /**
     * Automatisch berechnet beim Speichern.
     */
    @Column(name = "berechneter_betrag", precision = 15, scale = 2)
    private BigDecimal berechneterBetrag;

    @Column(length = 255)
    private String beschreibung;

    @Column(name = "zugeordnet_am")
    private LocalDateTime zugeordnetAm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "zugeordnet_von_user_id")
    private FrontendUserProfile zugeordnetVon;

    @Column(name = "streckung_jahre", nullable = false)
    private Integer streckungJahre = 1;

    @Column(name = "streckung_start_jahr")
    private Integer streckungStartJahr;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        if (zugeordnetAm == null) {
            zugeordnetAm = LocalDateTime.now();
        }
        if (streckungJahre == null) {
            streckungJahre = 1;
        }
        if ((projekt == null) == (kostenstelle == null)) {
            throw new IllegalStateException(
                    "BelegKostenstellenAnteil: genau eines von projekt oder kostenstelle muss gesetzt sein");
        }
        // Genau EINES der beiden Felder muss gesetzt sein — andernfalls hat der
        // Split keinen ableitbaren Betrag und ist ein stiller Datenmuell-Eintrag.
        if (prozent == null && absoluterBetrag == null) {
            throw new IllegalStateException(
                    "BelegKostenstellenAnteil: entweder prozent ODER absoluterBetrag muss gesetzt sein");
        }
        if (prozent != null && absoluterBetrag != null) {
            throw new IllegalStateException(
                    "BelegKostenstellenAnteil: nur EINES von prozent oder absoluterBetrag darf gesetzt sein");
        }
        if (prozent != null && (prozent < 0 || prozent > 100)) {
            throw new IllegalStateException(
                    "BelegKostenstellenAnteil: prozent muss zwischen 0 und 100 liegen");
        }
    }

    /**
     * Kostenstellen werden netto verrechnet (die Vorsteuer gibt es vom Finanzamt zurück), Projekte brutto. Fehlt der
     * Nettobetrag, zählt auch bei der Kostenstelle brutto.
     */
    public void berechneAnteil(BigDecimal nettoBetrag, BigDecimal bruttoBetrag) {
        if (absoluterBetrag != null) {
            this.berechneterBetrag = absoluterBetrag;
            return;
        }
        if (prozent == null) {
            return;
        }
        BigDecimal basis = kostenstelle != null && nettoBetrag != null ? nettoBetrag : bruttoBetrag;
        if (basis == null) {
            return;
        }
        this.berechneterBetrag = basis
                .multiply(BigDecimal.valueOf(prozent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    @Transient
    public BigDecimal getJahresanteil() {
        if (berechneterBetrag == null) {
            return BigDecimal.ZERO;
        }
        if (streckungJahre == null || streckungJahre <= 1) {
            return berechneterBetrag;
        }
        return berechneterBetrag.divide(
                BigDecimal.valueOf(streckungJahre), 2, RoundingMode.HALF_UP);
    }

    @Transient
    public boolean isStreckungAktivFuerJahr(int jahr) {
        if (streckungStartJahr == null || streckungJahre == null || streckungJahre <= 1) {
            return streckungStartJahr == null || streckungStartJahr == jahr;
        }
        return jahr >= streckungStartJahr && jahr < streckungStartJahr + streckungJahre;
    }
}
