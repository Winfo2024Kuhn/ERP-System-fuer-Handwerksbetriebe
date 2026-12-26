package org.example.kalkulationsprogramm.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "email_signature")
public class EmailSignature {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(name = "html", nullable = false)
    private String html;

    @Transient
    private boolean defaultSignature;

    @Column(name = "is_system_default", nullable = false)
    private boolean isSystemDefault = false;

    /** Benutzer, dem die Signatur gehoert; {@code null} = ohne Besitzer, nur Admins sehen sie. */
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "besitzer_id")
    private FrontendUserProfile besitzer;

    /**
     * Angaben, aus denen die Signatur entstand, als JSON. {@code null} bei alten, von Hand geschriebenen Signaturen und bei
     * erzeugten ({@link #ausFirmenstandard}) – deren Angaben stehen im Firmenstandard und beim Benutzer.
     */
    @JsonIgnore
    @JdbcTypeCode(SqlTypes.LONG32VARCHAR)
    @Column(name = "vorlage_daten")
    private String vorlageDaten;

    /** Altbestand: frühere Firmen-Vorlage. Dient nur noch als Vorschlag für den ersten Firmenstandard. */
    @Column(name = "firmen_vorlage", nullable = false)
    private boolean firmenVorlage = false;

    /** Vom Programm aus dem Firmenstandard erzeugt; je Benutzer höchstens eine Zeile. */
    @Column(name = "aus_firmenstandard", nullable = false)
    private boolean ausFirmenstandard = false;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @com.fasterxml.jackson.annotation.JsonManagedReference
    @OneToMany(mappedBy = "signature", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<EmailSignatureImage> images = new ArrayList<>();

    @PrePersist
    public void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getHtml() { return html; }
    public void setHtml(String html) { this.html = html; }
    public boolean isDefaultSignature() { return defaultSignature; }
    public void setDefaultSignature(boolean defaultSignature) { this.defaultSignature = defaultSignature; }
    public boolean isSystemDefault() { return isSystemDefault; }
    public void setSystemDefault(boolean systemDefault) { this.isSystemDefault = systemDefault; }
    public FrontendUserProfile getBesitzer() { return besitzer; }
    public void setBesitzer(FrontendUserProfile besitzer) { this.besitzer = besitzer; }
    public String getVorlageDaten() { return vorlageDaten; }
    public void setVorlageDaten(String vorlageDaten) { this.vorlageDaten = vorlageDaten; }
    public boolean isFirmenVorlage() { return firmenVorlage; }
    public void setFirmenVorlage(boolean firmenVorlage) { this.firmenVorlage = firmenVorlage; }
    public boolean isAusFirmenstandard() { return ausFirmenstandard; }
    public void setAusFirmenstandard(boolean ausFirmenstandard) { this.ausFirmenstandard = ausFirmenstandard; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public List<EmailSignatureImage> getImages() { return images; }
    public void setImages(List<EmailSignatureImage> images) { this.images = images; }
}
