package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.BwaPositionDto;
import org.example.kalkulationsprogramm.dto.BwaUploadDto;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/** Wandelt BWA und Zeilen in die DTOs der Oberfläche. Rein, ohne Datenbank. */
public final class BwaMapper {

    /** Zeilen nach Kostengruppe (Reihenfolge der Oberfläche), dann Kontonummer. */
    static final Comparator<BwaPosition> ZEILEN_REIHENFOLGE = Comparator
            .comparing((BwaPosition p) -> p.getKostengruppe() == null ? Integer.MAX_VALUE : p.getKostengruppe().ordinal())
            .thenComparing(p -> p.getKontonummer() == null ? "" : p.getKontonummer())
            .thenComparing(p -> p.getId() == null ? Long.MAX_VALUE : p.getId());

    private BwaMapper() {
    }

    /** Ohne Zeilen; Summe und Anzahl kommen aus einer Sammelabfrage. */
    public static BwaUploadDto alsDto(BwaUpload b, long anzahlZeilen, BigDecimal summeKosten) {
        BwaUploadDto dto = new BwaUploadDto();
        dto.setId(b.getId());
        dto.setJahr(b.getJahr());
        dto.setMonat(b.getMonat());
        dto.setTyp(b.getTyp());
        dto.setDokumentArt(b.getDokumentArt());
        dto.setZaehltFuerStundensatz(b.zaehltFuerStundensatz());
        dto.setLeseStatus(b.getLeseStatus());
        dto.setLeseQuelle(b.getLeseQuelle());
        dto.setKontenrahmen(b.getKontenrahmen());
        dto.setOriginalDateiname(b.getOriginalDateiname());
        dto.setPdfUrl(b.getHerkunft() == BwaHerkunft.HAND ? null : "/api/bwa/" + b.getId() + "/pdf");
        dto.setUploadDatum(b.getUploadDatum());
        dto.setHerkunft(b.getHerkunft());
        dto.setSteuerberaterName(b.getSteuerberater() != null ? b.getSteuerberater().getName() : null);
        dto.setAnzahlZeilen(anzahlZeilen);
        dto.setSummeKosten(summeKosten == null ? BigDecimal.ZERO : summeKosten);
        return dto;
    }

    /** Mit Zeilen (geladen über die BWA). */
    public static BwaUploadDto alsDtoMitZeilen(BwaUpload b) {
        List<BwaPosition> zeilen = b.getPositionen().stream().sorted(ZEILEN_REIHENFOLGE).toList();
        BigDecimal summe = zeilen.stream()
                .map(p -> p.getBetragKumuliert() != null ? p.getBetragKumuliert() : p.getBetragMonat())
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BwaUploadDto dto = alsDto(b, zeilen.size(), summe);
        dto.setPositionen(zeilen.stream().map(BwaMapper::alsDto).toList());
        return dto;
    }

    public static BwaPositionDto alsDto(BwaPosition p) {
        BwaPositionDto dto = new BwaPositionDto();
        dto.setId(p.getId());
        dto.setKontonummer(p.getKontonummer() == null ? "" : p.getKontonummer());
        dto.setBezeichnung(p.getBezeichnung());
        dto.setBetragMonat(p.getBetragMonat());
        dto.setBetragKumuliert(p.getBetragKumuliert());
        dto.setKostengruppe(p.getKostengruppe());
        dto.setKostengruppeName(p.getKostengruppe() == null ? null : p.getKostengruppe().anzeigename());
        dto.setQuelle(p.getQuelle());
        dto.setManuellGeaendert(p.isManuellGeaendert());
        return dto;
    }
}
