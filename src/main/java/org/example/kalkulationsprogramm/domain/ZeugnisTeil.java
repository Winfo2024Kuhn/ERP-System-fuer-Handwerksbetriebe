package org.example.kalkulationsprogramm.domain;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Ein einzelnes Zeugnis in einem Dokument: nur seine Seiten, keine eigene Datei. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "zeugnis_teil")
public class ZeugnisTeil {

    /** Reicht für 60 einzeln genannte Seiten. */
    public static final int MAX_SEITENTEXT = 200;
    public static final int MAX_BEZEICHNUNG = 500;
    public static final int MAX_ART = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dokument_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ZeugnisAufteilung aufteilung;

    /** Reihenfolge im Dokument, ab 1. */
    @Column(nullable = false)
    private int nr;

    /** Wie {@code PdfSeitenAuswahl.alsText}, z. B. „1-2,4“; {@code null} = alle Seiten. */
    @Column(length = MAX_SEITENTEXT)
    private String seiten;

    @Column(nullable = false, length = MAX_BEZEICHNUNG)
    private String bezeichnung;

    /** Art der Bescheinigung nach EN 10204, z. B. „3.1“. */
    @Column(length = MAX_ART)
    private String art;

    /** Die KI war sich nicht sicher. */
    @Column(nullable = false)
    private boolean unsicher;

    @Column(length = PositionsSuchtext.MAX_LAENGE)
    private String suchtext;

    public ZeugnisTeil(ZeugnisAufteilung aufteilung) {
        this.aufteilung = aufteilung;
    }

    @PrePersist
    @PreUpdate
    void baueSuchtext() {
        suchtext = PositionsSuchtext.bilde(bezeichnung);
    }
}
