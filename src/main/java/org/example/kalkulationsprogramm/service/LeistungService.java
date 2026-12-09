package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Leistung;
import org.example.kalkulationsprogramm.dto.Leistung.LeistungCreateDto;
import org.example.kalkulationsprogramm.dto.Leistung.LeistungDto;
import org.example.kalkulationsprogramm.dto.Leistung.LeistungVerwendungDto;
import org.example.kalkulationsprogramm.mapper.LeistungMapper;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.LeistungRepository;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.example.kalkulationsprogramm.util.LeistungEinheit;
import org.example.kalkulationsprogramm.util.LeistungsPositionen;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LeistungService {

    /** Laenge der Spalte {@code leistung.bezeichnung} (VARCHAR(255)). */
    static final int MAX_NAME_LAENGE = 255;
    /** So viele Dokumente zeigt der Lösch-Dialog; {@code dokumentAnzahl} nennt alle. */
    static final int MAX_DOKUMENTE = 20;

    private final LeistungRepository leistungRepository;
    private final LeistungMapper leistungMapper;
    private final ProduktkategorieRepository produktkategorieRepository;
    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;

    @Transactional(readOnly = true)
    public List<LeistungDto> getAllLeistungen() {
        return leistungRepository.findAll().stream()
                .map(leistungMapper::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public LeistungDto createLeistung(LeistungCreateDto dto) {
        pruefeEingaben(dto);
        // Wie im Leistungseditor: neue Leistungen nur in der untersten Ordnerebene.
        // Bestehende Leistungen in Zwischenordnern (Altdaten) bleiben beim Bearbeiten erlaubt.
        if (dto.getFolderId() != null && produktkategorieRepository.existsByUebergeordneteKategorieId(dto.getFolderId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Leistungen können nur in der untersten Ordnerebene gespeichert werden.");
        }
        Leistung leistung = leistungMapper.toEntity(dto);
        leistung = leistungRepository.save(leistung);
        return leistungMapper.toDto(leistung);
    }

    @Transactional
    public LeistungDto updateLeistung(Long id, LeistungCreateDto dto) {
        Leistung leistung = leistungRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Diese Leistung gibt es nicht mehr."));
        pruefeEingaben(dto);
        leistungMapper.updateEntity(leistung, dto);
        leistung = leistungRepository.save(leistung);
        return leistungMapper.toDto(leistung);
    }

    /**
     * In welchen Angeboten, Auftragsbestätigungen und Rechnungen die Leistung steckt.
     * Die Positionen speichern Text und Preis fest; Löschen ändert an diesen Dokumenten nichts.
     */
    @Transactional(readOnly = true)
    public LeistungVerwendungDto ermittleVerwendung(Long id) {
        if (id == null || id <= 0 || !leistungRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Leistung gibt es nicht mehr.");
        }
        // Vorauswahl per Textmuster, danach genau prüfen, weil "leistungId":12 auch in
        // "leistungId":120 steckt.
        List<AusgangsGeschaeftsDokument> treffer = dokumentRepository
                .findeMitLeistungInPositionen("%\"leistungId\":" + id + "%", "%\"leistungId\": " + id + "%",
                        "%\"leistungId\":\"" + id + "\"%")
                .stream()
                .filter(d -> LeistungsPositionen.leistungIds(d.getPositionenJson()).contains(id))
                .toList();
        return new LeistungVerwendungDto(treffer.size(), treffer.stream()
                .limit(MAX_DOKUMENTE)
                .map(d -> new LeistungVerwendungDto.Dokument(d.getId(), d.getDokumentNummer(), d.getTyp(),
                        d.getDatum(),
                        d.getProjekt() != null ? d.getProjekt().getId() : null,
                        d.getProjekt() != null ? d.getProjekt().getBauvorhaben() : null))
                .toList());
    }

    @Transactional
    public void deleteLeistung(Long id) {
        leistungRepository.deleteById(id);
    }

    /**
     * Faengt fehlende oder ungueltige Angaben ab, bevor die Datenbank sie mit
     * einem unverstaendlichen Fehler ablehnt. Name ist Pflicht; die Einheit ist frei und darf
     * nach dem Bereinigen ({@link LeistungEinheit}) hoechstens 20 Zeichen haben. Bereinigt und
     * vorbelegt (Ordner-Einheit bzw. „Stk“) wird sie nur im Mapper; hier wird nur geprueft.
     */
    private void pruefeEingaben(LeistungCreateDto dto) {
        if (dto == null || dto.getName() == null || dto.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte geben Sie der Leistung einen Namen.");
        }
        dto.setName(dto.getName().strip());
        if (dto.getName().length() > MAX_NAME_LAENGE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Der Name der Leistung ist zu lang (höchstens " + MAX_NAME_LAENGE + " Zeichen).");
        }
        if (LeistungEinheit.istZuLang(LeistungEinheit.bereinige(dto.getUnit()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Die Einheit darf höchstens " + LeistungEinheit.MAX_LAENGE + " Zeichen lang sein.");
        }
        if (dto.getFolderId() != null
                && (dto.getFolderId() <= 0 || !produktkategorieRepository.existsById(dto.getFolderId()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der gewählte Ordner existiert nicht mehr.");
        }
    }
}
