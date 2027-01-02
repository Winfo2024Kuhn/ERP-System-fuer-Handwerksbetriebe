package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter

public class ProjektGeschaeftsdokument extends ProjektDokument
{
    private static final BigDecimal RUNDUNG = new BigDecimal("0.01");

    @Column(nullable = false)
    private String dokumentid;
    @Column(nullable = false)
    private String geschaeftsdokumentart;
    private LocalDate rechnungsdatum;
    /**
     * Bei Mahnungen das Ende der Frist auf dem Schreiben; leer, solange ein {@link #perPost}-Brief weder gedruckt
     * noch gemailt ist.
     */
    private LocalDate faelligkeitsdatum;
    private BigDecimal bruttoBetrag;
    @Column(nullable = false)
    private boolean bezahlt = false;
    @Enumerated(EnumType.STRING)
    private Mahnstufe mahnstufe;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "referenz_dokument_id")
    private ProjektGeschaeftsdokument referenzDokument;
    @OneToMany(mappedBy = "referenzDokument", fetch = FetchType.LAZY)
    private List<ProjektGeschaeftsdokument> mahnungen = new ArrayList<>();

    /**
     * {@code true} wenn dieser Eintrag automatisch vom System via
     * {@code AusgangsGeschaeftsDokumentService#erstelleOffenenPostenEintrag} erzeugt wurde.
     * Nur systemgenerierte Rechnungen erhalten automatische Zahlungserinnerungen per E-Mail.
     * Manuell im Offene-Posten-Editor erfasste Einträge haben dieses Flag {@code false}.
     */
    @Column(name = "system_generiert", nullable = false)
    private boolean systemGeneriert = false;

    /** Brutto der gebuchten Kunden-Gutschriften zu dieser Rechnung (Issue #223); 0 = keine. */
    @Column(name = "gutgeschrieben", nullable = false, precision = 38, scale = 2)
    private BigDecimal gutgeschrieben = BigDecimal.ZERO;

    /** Mahnung an einen Kunden ohne E-Mail-Adresse: wird gedruckt und per Post verschickt (V483). */
    @Column(name = "per_post", nullable = false)
    private boolean perPost = false;

    /** Tag des ersten Drucks einer {@link #perPost}-Mahnung; {@code null} = noch nicht gedruckt. */
    @Column(name = "gedruckt_am")
    private LocalDate gedrucktAm;

    /**
     * Fristende, das auf der gespeicherten PDF einer {@link #perPost}-Mahnung steht (V497). Erst wenn der Brief
     * hinausgeht, wird es zum {@link #faelligkeitsdatum}.
     */
    @Column(name = "frist_laut_brief")
    private LocalDate fristLautBrief;

    /** Ein noch nicht gedruckter Brief ging per E-Mail hinaus: Ab jetzt gilt die Frist, die darauf steht. */
    public void uebernimmFristNachMailversand() {
        if (perPost && gedrucktAm == null && fristLautBrief != null) {
            faelligkeitsdatum = fristLautBrief;
        }
    }

    /** Skonto der Rechnung, beim Buchen übernommen; {@code null} = keines. */
    @Column(name = "skonto_prozent", precision = 5, scale = 2)
    private BigDecimal skontoProzent;

    @Column(name = "skonto_tage")
    private Integer skontoTage;

    /**
     * Tag des Geldeingangs. {@code null} bei {@link #bezahlt} heißt „Datum unbekannt“ (Altbestand) oder erledigt
     * ohne Zahlung (Storno, volle Gutschrift). Zahlung und Abzug schreibt nur {@code service.kundenzahlung}.
     */
    @Column(name = "bezahlt_am")
    private LocalDate bezahltAm;

    /** Eingegangener Betrag. */
    @Column(name = "gezahlt_brutto", precision = 15, scale = 2)
    private BigDecimal gezahltBrutto;

    /**
     * Kassenbeleg, aus dem die Zahlung stammt; {@code null} = nicht aus der Kasse oder danach ersetzt. Nur die Nummer,
     * ohne Fremdschlüssel: Sie sagt beim Storno, ob hier noch die Zahlung dieses Belegs steht.
     */
    @Column(name = "kassenbeleg_id")
    private Long kassenbelegId;

    /** Was der Kunde weniger gezahlt hat als offen war; {@code null} = nichts. */
    @Column(name = "abzug_brutto", precision = 15, scale = 2)
    private BigDecimal abzugBrutto;

    /** Netto- und Steueranteil des Abzugs, zusammen genau {@link #abzugBrutto} (§ 17 UStG). */
    @Column(name = "abzug_netto", precision = 15, scale = 2)
    private BigDecimal abzugNetto;

    @Column(name = "abzug_steuer", precision = 15, scale = 2)
    private BigDecimal abzugSteuer;

    @Enumerated(EnumType.STRING)
    @Column(name = "abzug_art", length = 20)
    private KundenabzugArt abzugArt;

    /** Was der Kunde noch schuldet: Rechnungsbetrag minus Gutschriften; null ohne Betrag. */
    public BigDecimal getOffenerBetrag() {
        if (bruttoBetrag == null) {
            return null;
        }
        return gutgeschrieben == null ? bruttoBetrag : bruttoBetrag.subtract(gutgeschrieben);
    }

    /** Skonto aus beiden Feldern; nie {@code null}. */
    public Skonto skonto() {
        return new Skonto(skontoProzent, skontoTage);
    }

    /** Schreibt beide Felder; {@link Skonto#KEINES} leert sie. */
    public void uebernimmSkonto(Skonto skonto) {
        this.skontoProzent = skonto.prozent();
        this.skontoTage = skonto.tage();
    }

    /** Eine Zahlung des Kunden ist erfasst (nicht nur der Haken). */
    public boolean hatZahlung() {
        return gezahltBrutto != null;
    }

    /** Gutschriften decken den ganzen Rechnungsbetrag (1 Cent Rundung); dann schuldet der Kunde nichts mehr. */
    public boolean istDurchGutschriftErledigt() {
        return bruttoBetrag != null && gutgeschrieben != null && gutgeschrieben.signum() > 0
                && gutgeschrieben.compareTo(bruttoBetrag.abs().subtract(RUNDUNG)) >= 0;
    }
}
