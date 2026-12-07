package org.example.kalkulationsprogramm.dto;

import lombok.Getter;
import lombok.Setter;
import org.example.kalkulationsprogramm.domain.Lohnabrechnung;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO für Lohnabrechnung-Anzeige im Frontend.
 *
 * <p>{@code hatPdf} ist {@code false} bei von Hand nachgetragenem Lohn ohne PDF; dann ist auch
 * {@code downloadUrl} leer. {@code status} ist {@code VON_HAND} für von Hand nachgetragene
 * Abrechnungen, sonst der Stand des Imports ({@code IMPORTIERT}, {@code ANALYSIERT} …).
 * {@code anzahlFassungen} zählt die früheren Fassungen (0 ohne); {@link #aus} setzt sie nicht, das macht
 * {@code LohnabrechnungAnzeige} mit einer Abfrage für die ganze Liste.</p>
 */
@Getter
@Setter
public class LohnabrechnungDto {
    private Long id;
    private Long mitarbeiterId;
    private String mitarbeiterName;
    private Long steuerberaterId;
    private String steuerberaterName;
    private Integer jahr;
    private Integer monat;
    private String originalDateiname;
    private String downloadUrl;
    private boolean hatPdf;
    private BigDecimal bruttolohn;
    private BigDecimal nettolohn;
    private LocalDateTime importDatum;
    private String status;
    private int anzahlFassungen;

    /** Baut das DTO aus der Entity (Mitarbeiter und Steuerberater werden gelesen: in einer Transaktion aufrufen). */
    public static LohnabrechnungDto aus(Lohnabrechnung la) {
        LohnabrechnungDto dto = new LohnabrechnungDto();
        dto.setId(la.getId());
        dto.setMitarbeiterId(la.getMitarbeiter().getId());
        dto.setMitarbeiterName(la.getMitarbeiter().getVorname() + " " + la.getMitarbeiter().getNachname());
        if (la.getSteuerberater() != null) {
            dto.setSteuerberaterId(la.getSteuerberater().getId());
            dto.setSteuerberaterName(la.getSteuerberater().getName());
        }
        dto.setJahr(la.getJahr());
        dto.setMonat(la.getMonat());
        dto.setOriginalDateiname(la.getOriginalDateiname());
        boolean hatPdf = la.getGespeicherterDateiname() != null && !la.getGespeicherterDateiname().isBlank();
        dto.setHatPdf(hatPdf);
        dto.setDownloadUrl(hatPdf ? "/api/lohnabrechnungen/" + la.getId() + "/download" : null);
        dto.setBruttolohn(la.getBruttolohn());
        dto.setNettolohn(la.getNettolohn());
        dto.setImportDatum(la.getImportDatum());
        dto.setStatus(la.getStatus() == null ? null : la.getStatus().name());
        return dto;
    }
}
