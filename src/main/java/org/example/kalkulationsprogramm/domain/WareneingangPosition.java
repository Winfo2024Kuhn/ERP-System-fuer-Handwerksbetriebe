package org.example.kalkulationsprogramm.domain;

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
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Eine Position, wie sie bei der Kontrolle war. Bewusst eine Kopie ohne Verweis auf {@link LieferantDokumentPosition}:
 * Deren Zeilen verschwinden, wenn der Lieferschein neu ausgelesen wird.
 */
@Getter
@Setter
@Entity
@Table(name = "wareneingang_position", uniqueConstraints = @UniqueConstraint(name = "uk_wareneingang_position_nr",
        columnNames = {"kontrolle_id", "position_nr"}))
public class WareneingangPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OnDelete(action = OnDeleteAction.CASCADE)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "kontrolle_id", nullable = false)
    private WareneingangKontrolle kontrolle;

    @Column(name = "position_nr", nullable = false)
    private int positionNr;

    /** Stelle in der Eingabe des Handys; {@code null} = nicht genannt, also passend. */
    @Column(name = "eingabe_index")
    private Integer eingabeIndex;

    @Column(nullable = false, length = 500)
    private String bezeichnung;

    @Column(length = 64)
    private String artikelnummer;

    @Column(length = 100)
    private String werkstoff;

    @Column(length = 100)
    private String abmessung;

    @Column(length = 100)
    private String charge;

    @Column(length = 20)
    private String einheit;

    @Column(precision = 15, scale = 3)
    private BigDecimal bestellt;

    @Column(name = "bestellt_einheit", length = 20)
    private String bestelltEinheit;

    /** {@code null}, wenn die Position nicht auf dem Lieferschein stand oder ihre Menge nicht lesbar war. */
    @Column(name = "laut_lieferschein", precision = 15, scale = 3)
    private BigDecimal lautLieferschein;

    /** Summe der anderen Lieferscheine damals; {@code null} = keine, oder eine Kontrolle von vor V490. */
    @Column(name = "schon_geliefert", precision = 15, scale = 3)
    private BigDecimal schonGeliefert;

    @Column(precision = 15, scale = 3)
    private BigDecimal angekommen;

    /** Was dem Programm beim Vergleich auffiel. */
    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private WareneingangHinweis hinweis;

    /** Was der Mitarbeiter beanstandet hat; {@code null} = in Ordnung. */
    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private WareneingangMangel mangel;

    /** Die den Mangel meldet. Ist sie geschlossen, ist der Mangel geklärt. {@code null} ohne Mangel. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reklamation_id")
    private LieferantReklamation reklamation;

    @Column(length = 500)
    private String bemerkung;
}
