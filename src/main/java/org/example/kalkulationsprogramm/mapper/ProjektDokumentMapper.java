package org.example.kalkulationsprogramm.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektDokumentResponseDto;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.util.Briefanrede;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Projektdokument für die Dokumentliste, die offenen Posten und die Antwort nach einer Zahlung. */
@Component
@RequiredArgsConstructor
public class ProjektDokumentMapper {

    private final DateiSpeicherService dateiSpeicherService;
    private final ProduktkategorieMapper produktkategorieMapper;

    public ProjektDokumentResponseDto toDto(ProjektDokument dokument) {
        ProjektDokumentResponseDto dto = new ProjektDokumentResponseDto();
        dto.setId(dokument.getId());
        dto.setOriginalDateiname(dokument.getOriginalDateiname());
        dto.setGespeicherterDateiname(dokument.getGespeicherterDateiname());
        dto.setDateityp(dokument.getDateityp());
        // AusgangsGeschaeftsDokument-Einträge: PDF-Datei noch nicht gespeichert → Fallback-URL
        String gespeichert = dokument.getGespeicherterDateiname();
        if (gespeichert != null && gespeichert.startsWith("ausgangs-dok-")) {
            String ausgangsId = gespeichert.replace("ausgangs-dok-", "").replace(".pdf", "");
            dto.setUrl("/api/ausgangs-dokumente/" + ausgangsId + "/pdf");
        } else {
            dto.setUrl("/api/dokumente/" + gespeichert);
            // Kachelansicht lädt das verkleinerte Vorschaubild statt des Originals.
            // Nur für Bilder setzen: Bei PDFs oder CAD-Dateien liefert der Endpoint das
            // vollständige Original zurück – das wäre das Gegenteil des gewünschten Effekts.
            if (istBilddatei(dokument.getOriginalDateiname(), dokument.getDateityp())) {
                dto.setThumbnailUrl("/api/dokumente/" + gespeichert + "/thumbnail");
            }
        }
        String nameForType = dokument.getOriginalDateiname() != null ? dokument.getOriginalDateiname().toLowerCase()
                : (dokument.getGespeicherterDateiname() != null ? dokument.getGespeicherterDateiname().toLowerCase()
                        : "");
        boolean isHiCAD = nameForType.endsWith(".sza") || nameForType.endsWith(".tcd")
                || nameForType.endsWith(".xlsx") || nameForType.endsWith(".xls") || nameForType.endsWith(".xlsm")
                || nameForType.endsWith(".xlsb");
        if (isHiCAD) {
            try {
                dto.setNetzwerkPfad(dateiSpeicherService.holeNetzwerkPfad(dokument.getGespeicherterDateiname()));
            } catch (Exception ignored) {
            }
        }
        dto.setDokumentGruppe(dokument.getDokumentGruppe().name());
        dto.setUploadDatum(dokument.getUploadDatum());
        dto.setEmailVersandDatum(dokument.getEmailVersandDatum());
        if (dokument instanceof ProjektGeschaeftsdokument geschaeftsdokument) {
            dto.setRechnungsnummer(geschaeftsdokument.getDokumentid());
            dto.setRechnungsdatum(geschaeftsdokument.getRechnungsdatum());
            dto.setFaelligkeitsdatum(geschaeftsdokument.getFaelligkeitsdatum());
            dto.setRechnungsbetrag(geschaeftsdokument.getBruttoBetrag());
            dto.setGutgeschrieben(geschaeftsdokument.getGutgeschrieben() != null
                    ? geschaeftsdokument.getGutgeschrieben() : BigDecimal.ZERO);
            dto.setOffenerBetrag(geschaeftsdokument.getOffenerBetrag());
            dto.setGeschaeftsdokumentart(geschaeftsdokument.getGeschaeftsdokumentart());
            dto.setBezahlt(geschaeftsdokument.isBezahlt());
            uebernimmSkontoUndZahlung(dto, geschaeftsdokument);
            dto.setPerPost(geschaeftsdokument.isPerPost());
            dto.setGedrucktAm(geschaeftsdokument.getGedrucktAm());
            boolean istMahnung = geschaeftsdokument.getGeschaeftsdokumentart() != null
                    && "mahnung".equalsIgnoreCase(geschaeftsdokument.getGeschaeftsdokumentart());
            boolean hatMahnstufe = geschaeftsdokument.getMahnstufe() != null;
            dto.setMahnung(istMahnung || hatMahnstufe);
            if (hatMahnstufe) {
                dto.setMahnstufe(geschaeftsdokument.getMahnstufe().name());
            }
            if (istMahnung && dto.getMahnstufe() == null) {
                dto.setMahnstufe(Mahnstufe.ZAHLUNGSERINNERUNG.name());
            }
            if (geschaeftsdokument.getReferenzDokument() != null) {
                dto.setReferenzDokumentId(geschaeftsdokument.getReferenzDokument().getId());
                dto.setReferenzDokumentNummer(geschaeftsdokument.getReferenzDokument().getDokumentid());
            }
        } else {
            dto.setMahnung(false);
            // Ältere Zeichnungs-PDFs, die noch keine Geschäftsart tragen, als "Zeichnung"
            // kennzeichnen
            String name = dokument.getOriginalDateiname() != null ? dokument.getOriginalDateiname().toLowerCase() : "";
            boolean isPdf = (dokument.getDateityp() != null && dokument.getDateityp().toLowerCase().contains("pdf"))
                    || name.endsWith(".pdf") || name.endsWith(".pdf.html");
            boolean isDrawing = name.contains("zeichnung") || name.contains("entwurf");
            if (isPdf && isDrawing) {
                dto.setGeschaeftsdokumentart("Zeichnung");
            }
        }
        if (dokument.getProjekt() != null && MobilePrincipal.current() == null) {
            dto.setProjektId(dokument.getProjekt().getId());
            dto.setProjektAuftragsnummer(dokument.getProjekt().getAuftragsnummer());
            dto.setProjektKunde(dokument.getProjekt().getKunde());
            // Anrede aus Kunde ableiten
            Kunde kundeEntity = dokument.getProjekt().getKundenId();
            if (kundeEntity != null) {
                dto.setAnrede(Briefanrede.fuer(kundeEntity));
            }
            if (dokument.getProjekt().getProjektProduktkategorien() != null
                    && !dokument.getProjekt().getProjektProduktkategorien().isEmpty()) {
                String katText = dokument.getProjekt().getProjektProduktkategorien().stream()
                        .map(ppk -> produktkategorieMapper
                                .toProduktkategorieResponseDto(ppk.getProduktkategorie())
                                .getPfad())
                        .map(pfad -> {
                            int sepIndex = pfad.indexOf(" > ");
                            return sepIndex > -1 ? pfad.substring(0, sepIndex) : pfad;
                        })
                        .distinct()
                        .collect(Collectors.joining("\n\n"));
                dto.setProjektKategorie(katText);
            }
        }
        // Lieferant-Zuordnung
        if (dokument.getLieferant() != null) {
            dto.setLieferantId(dokument.getLieferant().getId());
            dto.setLieferantenname(dokument.getLieferant().getLieferantenname());
        }
        // Uploader-Zuordnung
        if (dokument.getUploadedBy() != null) {
            dto.setUploadedByVorname(dokument.getUploadedBy().getVorname());
            dto.setUploadedByNachname(dokument.getUploadedBy().getNachname());
        }
        return dto;
    }

    /** Ohne Skonto oder Zahlung bleiben die Felder leer. */
    private static void uebernimmSkontoUndZahlung(ProjektDokumentResponseDto dto, ProjektGeschaeftsdokument rechnung) {
        Skonto skonto = rechnung.skonto();
        if (skonto.istVorhanden()) {
            LocalDate frist = skonto.frist(rechnung.getRechnungsdatum());
            BigDecimal offen = rechnung.getOffenerBetrag();
            dto.setSkontoProzent(skonto.prozent());
            dto.setSkontoTage(skonto.tage());
            dto.setSkontoFrist(frist);
            dto.setSkontoAbgelaufen(frist != null && LocalDate.now().isAfter(frist));
            dto.setBetragMitSkonto(offen == null ? null : skonto.betragMitSkonto(offen));
        }
        dto.setBezahltAm(rechnung.getBezahltAm());
        dto.setGezahltBrutto(rechnung.getGezahltBrutto());
        dto.setAbzugBrutto(rechnung.getAbzugBrutto());
        dto.setAbzugNetto(rechnung.getAbzugNetto());
        dto.setAbzugSteuer(rechnung.getAbzugSteuer());
        dto.setAbzugArt(rechnung.getAbzugArt());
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
