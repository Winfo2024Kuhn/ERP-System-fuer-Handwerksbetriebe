package org.example.kalkulationsprogramm.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIncludeProperties;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
public class Urlaubsantrag {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mitarbeiter_id", nullable = false)
    // Whitelist statt Blacklist: Die Urlaubs-API liefert die Entity direkt aus.
    // Nur die von den Frontends genutzten Felder serialisieren – alles andere
    // (Krankenkasse als Lazy-Proxy, Lohn- und Personaldaten) bleibt draußen.
    @JsonIncludeProperties({ "id", "vorname", "nachname", "jahresUrlaub" })
    private Mitarbeiter mitarbeiter;

    @Column(nullable = false)
    private LocalDate vonDatum;

    @Column(nullable = false)
    private LocalDate bisDatum;

    @Column(length = 2000)
    private String bemerkung;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.OFFEN;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Typ typ = Typ.URLAUB;

    /** Zeitpunkt der letzten Entscheidung, auch über das Zurückziehen; null, solange der Antrag offen ist. */
    private LocalDateTime entschiedenAm;

    /**
     * false, solange der Mitarbeiter die Entscheidung in der Handy-App noch nicht
     * mit „Verstanden" bestätigt hat. Neue Anträge starten mit true, erst die
     * Entscheidung setzt die Markierung zurück.
     */
    @Column(nullable = false)
    private boolean entscheidungGesehen = true;

    /**
     * Der Mitarbeiter möchte den genehmigten Antrag zurückziehen, ein Admin hat noch nicht entschieden. Bewusst kein
     * eigener Status: Bis dahin gilt der Antrag wie jeder andere genehmigte.
     */
    @JsonIgnore
    private LocalDateTime rueckzugBeantragtAm;

    /** Wie die letzte Anfrage zum Zurückziehen ausging; leer, wenn es keine gab oder gerade eine läuft. */
    @JsonIgnore
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RueckzugErgebnis rueckzugErgebnis;

    public enum Status {
        OFFEN, GENEHMIGT, ABGELEHNT, STORNIERT
    }

    public enum RueckzugErgebnis {
        GENEHMIGT, ABGELEHNT
    }

    public enum Typ {
        URLAUB, KRANKHEIT, FORTBILDUNG, ZEITAUSGLEICH, ARBEIT, PAUSE
    }
}
