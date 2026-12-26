package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

/**
 * Abwesenheit: Von {@link #startAt} bis {@link #endAt} (beide Tage zählen mit) beantwortet das ERP eingehende Mails
 * automatisch, und zwar aus dem Postfach, in dem die Mail ankam.
 *
 * <p>Entweder persönlich ({@link #benutzer} gesetzt, gilt für das Postfach, das ihm gerade zugeordnet ist) oder des
 * Betriebs: für {@link #allePostfaecher alle Postfächer} oder die gewählten {@link #postfaecher}.</p>
 */
@Getter
@Setter
@Entity
@Table(name = "out_of_office_schedule")
public class OutOfOfficeSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nur intern: kann den Grund verraten und geht deshalb nie in Betreff oder Text einer neuen Notiz. */
    @Column(nullable = false, length = 200)
    private String title;

    /** Besitzer einer persönlichen Notiz; {@code null} = Notiz des Betriebs. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "benutzer_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private FrontendUserProfile benutzer;

    /** Notiz des Betriebs für jedes Postfach, das automatisch antwortet – auch für später angelegte. */
    @Column(name = "alle_postfaecher", nullable = false)
    private boolean allePostfaecher;

    @Column(name = "start_at", nullable = false)
    private LocalDate startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDate endAt;

    /** Beim Senden die dann aktuelle Signatur anhängen (Benutzer bzw. automatische E-Mails). */
    @Column(name = "signatur_anhaengen", nullable = false)
    private boolean signaturAnhaengen;

    /** Nur Altbestand: fest gewählte Signatur. Beim nächsten Speichern gilt {@link #signaturAnhaengen}. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "signature_id")
    private EmailSignature signature;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "subject_template", length = 300)
    private String subjectTemplate;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(name = "body_template")
    private String bodyTemplate;

    /**
     * Gewählte Postfächer einer Notiz des Betriebs. Leer bei persönlichen und bei {@link #allePostfaecher}. Sonst leer
     * nur bei alten Notizen aus Betrieben ganz ohne Postfach – die beantworten weiter Mails des Standard-Kontos.
     */
    @ManyToMany
    @BatchSize(size = 50)
    @JoinTable(name = "out_of_office_schedule_postfach",
            joinColumns = @JoinColumn(name = "schedule_id"),
            inverseJoinColumns = @JoinColumn(name = "postfach_id"))
    private Set<EmailAbsender> postfaecher = new LinkedHashSet<>();
}
