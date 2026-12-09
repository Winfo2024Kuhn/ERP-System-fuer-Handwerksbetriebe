package org.example.kalkulationsprogramm.mapper;

import org.example.kalkulationsprogramm.domain.Leistung;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.dto.Leistung.LeistungCreateDto;
import org.example.kalkulationsprogramm.dto.Leistung.LeistungDto;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.example.kalkulationsprogramm.util.LeistungEinheit;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class LeistungMapper {

    private final ProduktkategorieRepository produktkategorieRepository;
    private final ProduktkategorieMapper produktkategorieMapper;

    public LeistungDto toDto(Leistung leistung) {
        if (leistung == null)
            return null;
        LeistungDto dto = new LeistungDto();
        dto.setId(leistung.getId());
        dto.setName(leistung.getBezeichnung());
        dto.setDescription(leistung.getBeschreibung());
        dto.setPrice(leistung.getPreis());
        dto.setUnit(LeistungEinheit.zurAnzeige(leistung.getEinheit()));
        if (leistung.getKategorie() != null) {
            dto.setFolderId(leistung.getKategorie().getId());
            dto.setKategoriePfad(produktkategorieMapper.toProduktkategorieResponseDto(leistung.getKategorie()).getPfad());
        }
        return dto;
    }

    public Leistung toEntity(LeistungCreateDto dto) {
        if (dto == null)
            return null;
        Leistung leistung = new Leistung();
        updateEntity(leistung, dto);
        return leistung;
    }

    /**
     * Überträgt die Eingaben. Ohne eigene Einheit gilt die Kurzform der Ordner-Einheit, ohne
     * Ordner „Stk“ (siehe {@link LeistungEinheit}). Länge und Pflichtfelder prüft der Service.
     */
    public void updateEntity(Leistung leistung, LeistungCreateDto dto) {
        leistung.setBezeichnung(dto.getName());
        leistung.setBeschreibung(dto.getDescription());
        leistung.setPreis(dto.getPrice());

        Produktkategorie kat = dto.getFolderId() != null
                ? produktkategorieRepository.findById(dto.getFolderId()).orElse(null)
                : null;
        leistung.setKategorie(kat);
        String einheit = LeistungEinheit.bereinige(dto.getUnit());
        leistung.setEinheit(einheit != null ? einheit
                : LeistungEinheit.ersatzFuer(kat != null ? kat.getVerrechnungseinheit() : null));
    }
}
