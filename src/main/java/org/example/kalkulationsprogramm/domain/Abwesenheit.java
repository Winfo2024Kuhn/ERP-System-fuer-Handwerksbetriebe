package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Entity für Abwesenheiten (Urlaub, Krankheit, Fortbildung).
 * 
 * Ersetzt Zeitbuchung-Einträge mit typ != null.
 * Jede Abwesenheit ist ein einzelner Tag mit Sollstunden.
 */
@Getter
@Setter
@Entity
@Table(name = "abwesenheit", uniqueConstraints = @UniqueConstraint(name = "uk_abwesenheit_mitarbeiter_datum_typ", columnNames = {
        "mitarbeiter_id", "datum", "typ" }))
public class Abwesenheit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mitarbeiter_id", nullable = false)
    private Mitarbeiter mitarbeiter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "urlaubsantrag_id")
    private Urlaubsantrag urlaubsantrag;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "langzeitkrankmeldung_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Langzeitkrankmeldung langzeitkrankmeldung;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "langzeitkrankmeldung_phase_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private LangzeitkrankmeldungPhase langzeitkrankmeldungPhase;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AbwesenheitsTyp typ;

    @Column(nullable = false)
    private LocalDate datum;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal stunden;

    @Column(length = 500)
    private String notiz;

    /** Vom Programm wegen einer langen Krankheit eingetragen. Nur solche Tage löscht es auch wieder selbst. */
    @Column(nullable = false)
    private boolean automatisch = false;

    /** Der Krankheitstag war vorher ein Urlaubstag mit so vielen Stunden; {@code null} = kein Urlaub ersetzt. */
    @Column(precision = 10, scale = 2)
    private BigDecimal ersetzteUrlaubsstunden;

    /** Antrag des ersetzten Urlaubstags; {@code null} auch dann, wenn das Büro den Urlaub direkt gebucht hatte. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ersetzter_urlaubsantrag_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Urlaubsantrag ersetzterUrlaubsantrag;

    /** Notiz des ersetzten Urlaubstags; an ihr hängt auch, ob er als halber Tag zählt. */
    @Column(length = 500)
    private String ersetzteUrlaubsnotiz;

    /** Der Urlaub wurde wegen einer langen Krankheit ersetzt. Nur dann gibt ihn die lange Krankheit auch wieder zurück. */
    @Column(nullable = false)
    private boolean ersetztWegenLangerKrankheit = false;

    /** Krankheitsantrag, der den Urlaub ersetzt hat; sein Storno gibt ihn zurück. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ersetzt_durch_antrag_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Urlaubsantrag ersetztDurchAntrag;

    /** Stand am selben Tag schon Krankheit: deren Stunden vor dem Ersetzen; {@code null} = der Tag war nur Urlaub. */
    @Column(precision = 10, scale = 2)
    private BigDecimal krankheitsstundenVorher;

    /** Notiz zu {@link #krankheitsstundenVorher}. */
    @Column(length = 500)
    private String krankheitsnotizVorher;
}
