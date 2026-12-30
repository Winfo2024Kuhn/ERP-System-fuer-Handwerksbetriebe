package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/** Foto zu einer Wareneingangskontrolle. Die Datei gehört zum {@link LieferantBild}. */
@Getter
@Setter
@Entity
@Table(name = "wareneingang_foto", uniqueConstraints = @UniqueConstraint(name = "uk_wareneingang_foto_foto",
        columnNames = {"kontrolle_id", "foto_id"}))
public class WareneingangFoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "kontrolle_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private WareneingangKontrolle kontrolle;

    /** {@code null} = Foto der ganzen Lieferung. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "position_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private WareneingangPosition position;

    /** Vom Handy vergeben, damit wiederholtes Senden kein zweites Foto ergibt. */
    @Column(name = "foto_id", nullable = false, length = 36)
    private String fotoId;

    /** {@code null}, wenn es vor V490 gelöscht wurde; seitdem lässt das Programm das nicht mehr zu. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bild_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private LieferantBild bild;
}
