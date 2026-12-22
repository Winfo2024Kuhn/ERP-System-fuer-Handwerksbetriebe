package org.example.kalkulationsprogramm.mapper;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageDokumentResponseDto;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.springframework.stereotype.Component;

/** Dokument einer Anfrage → {@link AnfrageDokumentResponseDto}, samt Vorschaubild und Netzwerkpfad. */
@Component
@RequiredArgsConstructor
public class AnfrageDokumentMapper {
    private final DateiSpeicherService dateiSpeicherService;

    public AnfrageDokumentResponseDto toDto(AnfrageDokument dokument) {
        AnfrageDokumentResponseDto dto = new AnfrageDokumentResponseDto();
        dto.setId(dokument.getId());
        dto.setOriginalDateiname(dokument.getOriginalDateiname());
        dto.setGespeicherterDateiname(dokument.getGespeicherterDateiname());
        dto.setDateityp(dokument.getDateityp());
        dto.setUrl("/api/dokumente/" + dokument.getGespeicherterDateiname());
        // Vorschaubild nur für Bilder: Bei PDFs oder CAD-Dateien liefert der Endpoint das
        // vollständige Original zurück – das wäre das Gegenteil des gewünschten Effekts.
        if (istBilddatei(dokument.getOriginalDateiname(), dokument.getDateityp())) {
            dto.setThumbnailUrl("/api/dokumente/" + dokument.getGespeicherterDateiname() + "/thumbnail");
        }
        String nameForType = dokument.getOriginalDateiname() != null ? dokument.getOriginalDateiname().toLowerCase()
                : (dokument.getGespeicherterDateiname() != null ? dokument.getGespeicherterDateiname().toLowerCase()
                        : "");
        // Wie bei Projekten: Zeichnungen und Excel-Tabellen öffnet der OpenFile Launcher direkt aus dem Ordner
        boolean imOrdnerOeffnen = nameForType.endsWith(".sza") || nameForType.endsWith(".tcd")
                || nameForType.endsWith(".xlsx") || nameForType.endsWith(".xls") || nameForType.endsWith(".xlsm")
                || nameForType.endsWith(".xlsb");
        if (imOrdnerOeffnen) {
            try {
                dto.setNetzwerkPfad(dateiSpeicherService.holeNetzwerkPfad(dokument.getGespeicherterDateiname()));
            } catch (Exception ignored) {
            }
        }
        dto.setDokumentGruppe(dokument.getDokumentGruppe().name());
        dto.setUploadDatum(dokument.getUploadDatum());
        dto.setEmailVersandDatum(dokument.getEmailVersandDatum());
        if (dokument instanceof AnfrageGeschaeftsdokument geschaeftsdokument) {
            dto.setRechnungsnummer(geschaeftsdokument.getDokumentid());
            dto.setGeschaeftsdokumentart(geschaeftsdokument.getGeschaeftsdokumentart());
            dto.setRechnungsbetrag(geschaeftsdokument.getBruttoBetrag());

        }
        return dto;
    }

    /**
     * Prüft, ob es sich um eine Bilddatei handelt – nur dafür lohnt sich ein Vorschaubild.
     * Der Dateityp wird bevorzugt, weil er beim Upload vom Browser gemeldet wird; fehlt er,
     * entscheidet die Dateiendung.
     */
    private static boolean istBilddatei(String originalDateiname, String dateityp) {
        if (dateityp != null && dateityp.toLowerCase().startsWith("image/")) {
            return true;
        }
        if (originalDateiname == null) {
            return false;
        }
        return originalDateiname.toLowerCase().matches(".*\\.(jpg|jpeg|png|gif|webp|bmp)$");
    }
}
