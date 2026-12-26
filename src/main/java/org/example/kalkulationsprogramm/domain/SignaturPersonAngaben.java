package org.example.kalkulationsprogramm.domain;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Was ein Benutzer in seiner Signatur selbst festgelegt hat. {@code null} = automatisch, {@code ""} = bewusst leer. */
@Getter
@Setter
@Entity
@Table(name = "signatur_person")
public class SignaturPersonAngaben {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profil_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private FrontendUserProfile profil;

    @Column(name = "name", length = 300)
    private String name;

    @Column(name = "position", length = 300)
    private String position;

    @Column(name = "abteilung", length = 300)
    private String abteilung;

    @Column(name = "telefon", length = 300)
    private String telefon;

    @Column(name = "mobil", length = 300)
    private String mobil;

    @Column(name = "email", length = 300)
    private String email;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(name = "foto_url")
    private String fotoUrl;

    @Column(name = "geaendert_am", nullable = false)
    private LocalDateTime geaendertAm;
}
