package org.example.kalkulationsprogramm.mapper;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.dto.Kunde.KundeListItemDto;
import org.example.kalkulationsprogramm.dto.Kunde.KundeResponseDto;
import org.springframework.stereotype.Component;

@Component
public class KundeMapper {
    public KundeListItemDto toListItem(Kunde kunde) {
        if (kunde == null) {
            return null;
        }
        KundeListItemDto dto = new KundeListItemDto();
        dto.setId(kunde.getId());
        dto.setKundennummer(kunde.getKundennummer());
        dto.setName(kunde.getName());
        dto.setAnrede(kunde.getAnrede() != null ? kunde.getAnrede().name() : null);
        dto.setAnsprechspartner(kunde.getAnsprechspartner());
        dto.setAnredeAnschreiben(anredeAnschreiben(kunde));
        dto.setKundenart(kundenart(kunde));
        dto.setUstIdNr(kunde.getUstIdNr());
        dto.setLeitwegId(kunde.getLeitwegId());
        dto.setStrasse(kunde.getStrasse());
        dto.setPlz(kunde.getPlz());
        dto.setOrt(kunde.getOrt());
        dto.setTelefon(kunde.getTelefon());
        dto.setMobiltelefon(kunde.getMobiltelefon());
        dto.setKundenEmails(kunde.getKundenEmails());
        dto.setZahlungsziel(kunde.getZahlungsziel());
        dto.setSkontoRegel(kunde.getSkontoRegel());
        dto.setSkontoProzent(kunde.getSkontoProzent());
        dto.setSkontoTage(kunde.getSkontoTage());
        dto.setHatProjekte(kunde.getProjekts() != null && !kunde.getProjekts().isEmpty());
        dto.setGesperrt(kunde.istGesperrt());
        return dto;
    }

    public KundeResponseDto toResponseDto(Kunde kunde) {
        if (kunde == null) {
            return null;
        }
        KundeResponseDto dto = new KundeResponseDto();
        dto.setId(kunde.getId());
        dto.setKundennummer(kunde.getKundennummer());
        dto.setName(kunde.getName());
        dto.setAnrede(kunde.getAnrede() != null ? kunde.getAnrede().name() : null);
        dto.setAnsprechspartner(kunde.getAnsprechspartner());
        dto.setAnredeAnschreiben(anredeAnschreiben(kunde));
        dto.setKundenart(kundenart(kunde));
        dto.setUstIdNr(kunde.getUstIdNr());
        dto.setLeitwegId(kunde.getLeitwegId());
        dto.setStrasse(kunde.getStrasse());
        dto.setPlz(kunde.getPlz());
        dto.setOrt(kunde.getOrt());
        dto.setTelefon(kunde.getTelefon());
        dto.setMobiltelefon(kunde.getMobiltelefon());
        dto.setKundenEmails(kunde.getKundenEmails());
        return dto;
    }

    /** {@link Kunde#anredeAnschreiben} für Antworten: Name des Enum oder {@code null}. */
    public static String anredeAnschreiben(Kunde kunde) {
        return kunde.anredeAnschreiben() != null ? kunde.anredeAnschreiben().name() : null;
    }

    /** Kundenart für Antworten: nie {@code null}, ohne Angabe Privatkunde. */
    public static String kundenart(Kunde kunde) {
        return kunde.getKundenart() != null ? kunde.getKundenart().name() : KundenArt.PRIVAT.name();
    }
}
