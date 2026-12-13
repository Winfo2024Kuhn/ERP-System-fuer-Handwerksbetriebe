package org.example.kalkulationsprogramm.mapper;

import java.nio.charset.StandardCharsets;

import org.example.kalkulationsprogramm.domain.LieferantBild;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBildDto;
import org.springframework.web.util.UriUtils;

/**
 * Wandelt ein {@link LieferantBild} in sein DTO – für die Bild-Endpunkte unter
 * {@code /api/lieferanten} und die Bilder einer Reklamation.
 */
public final class LieferantBildMapper {

    /** Adresse der Bilddatei; die Vorschau hängt {@code /vorschau} an. */
    static final String DATEI_URL = "/api/lieferanten/bilder/file/";

    private LieferantBildMapper() {
    }

    public static LieferantBildDto zuDto(LieferantBild bild) {
        LieferantBildDto dto = new LieferantBildDto();
        dto.id = bild.getId();
        dto.originalDateiname = bild.getOriginalDateiname();
        dto.url = DATEI_URL + pfadSegment(bild.getGespeicherterDateiname());
        dto.vorschauUrl = dto.url + "/vorschau";
        dto.beschreibung = bild.getBeschreibung();
        dto.erstelltAm = bild.getErstelltAm();
        if (bild.getHochgeladenVon() != null) {
            dto.mitarbeiterVorname = bild.getHochgeladenVon().getVorname();
            dto.mitarbeiterNachname = bild.getHochgeladenVon().getNachname();
        }
        return dto;
    }

    /**
     * Kodiert den gespeicherten Dateinamen für die Verwendung in einer Bild-URL.
     *
     * <p>Der Name enthält den Originalnamen vom Handy. Zeichen wie {@code #}, {@code ?}
     * oder {@code %} würden die URL sonst zerlegen – beim Vorschau-Link besonders
     * ärgerlich, weil das angehängte {@code /vorschau} dann im Query-Teil landet und
     * der Browser stillschweigend das große Originalbild lädt.</p>
     */
    static String pfadSegment(String gespeicherterDateiname) {
        return UriUtils.encodePathSegment(gespeicherterDateiname, StandardCharsets.UTF_8);
    }
}
