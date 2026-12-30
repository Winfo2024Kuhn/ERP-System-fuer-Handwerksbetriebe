package org.example.kalkulationsprogramm.service;

import java.util.List;

import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.dto.Position.PositionDto;
import org.example.kalkulationsprogramm.dto.Position.PositionSpeichernDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterPositionRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.example.kalkulationsprogramm.util.NamensReihenfolge;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Positionen (Werkstattleiter, Bauleiter, Büro) anlegen, ändern und löschen. Zuordnung: {@link PositionUndAustritt}. */
@Service
@RequiredArgsConstructor
public class PositionService {

    static final int MAX_NAME = 100;
    static final int MAX_BESCHREIBUNG = 2000;

    private final MitarbeiterPositionRepository positionen;
    private final MitarbeiterRepository mitarbeiter;

    /** Nach Name; ohne Seiten, weil ein Betrieb nur wenige Positionen hat. */
    @Transactional(readOnly = true)
    public List<PositionDto> liste() {
        return positionen.findMitAnzahl().stream()
                .sorted((a, b) -> NamensReihenfolge.vergleiche(a.name(), b.name())).toList();
    }

    @Transactional
    public PositionDto erstelle(PositionSpeichernDto eingabe) {
        String name = name(eingabe);
        if (positionen.existsByNameIgnoreCase(name)) {
            throw schonVorhanden(name);
        }
        return speichere(new MitarbeiterPosition(), name, eingabe, 0);
    }

    @Transactional
    public PositionDto aendere(Long id, PositionSpeichernDto eingabe) {
        MitarbeiterPosition position = finde(id);
        String name = name(eingabe);
        if (positionen.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw schonVorhanden(name);
        }
        return speichere(position, name, eingabe, mitarbeiter.countByPosition_Id(id));
    }

    /** Nur solange niemand sie hat, auch kein Ausgeschiedener. Karten im Organigramm behalten den letzten Namen. */
    @Transactional
    public void loesche(Long id) {
        MitarbeiterPosition position = finde(id);
        long anzahl = mitarbeiter.countByPosition_Id(id);
        if (anzahl > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "„" + position.getName()
                    + "“ kann nicht gelöscht werden: " + anzahl + " Mitarbeiter " + (anzahl == 1 ? "hat" : "haben")
                    + " diese Position noch. Wähle dort zuerst eine andere (auch bei ausgeschiedenen).");
        }
        try {
            positionen.delete(position);
            positionen.flush();
        } catch (DataIntegrityViolationException geradeZugewiesen) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "„" + position.getName()
                    + "“ kann nicht gelöscht werden: Sie wurde gerade einem Mitarbeiter zugewiesen.");
        }
    }

    private PositionDto speichere(MitarbeiterPosition position, String name, PositionSpeichernDto eingabe, long anzahl) {
        position.setName(name);
        position.setBeschreibung(beschreibung(eingabe));
        try {
            MitarbeiterPosition gespeichert = positionen.saveAndFlush(position);
            return new PositionDto(gespeichert.getId(), gespeichert.getName(), gespeichert.getBeschreibung(), anzahl);
        } catch (DataIntegrityViolationException gleichzeitigVergeben) {
            throw schonVorhanden(name);
        }
    }

    private MitarbeiterPosition finde(Long id) {
        return positionen.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Position gibt es nicht mehr."));
    }

    private static String name(PositionSpeichernDto eingabe) {
        String name = eingabe == null ? null : DruckTextBegrenzung.begrenze(eingabe.name(), Integer.MAX_VALUE);
        if (name == null) {
            throw ungueltig("Bitte einen Namen für die Position eingeben.");
        }
        if (name.length() > MAX_NAME) {
            throw ungueltig("Der Name ist zu lang, höchstens " + MAX_NAME + " Zeichen.");
        }
        return name;
    }

    private static String beschreibung(PositionSpeichernDto eingabe) {
        // PostgreSQL nimmt das Zeichen U+0000 nicht an; Zeilenumbrüche bleiben
        String text = eingabe.beschreibung() == null ? "" : eingabe.beschreibung().replace('\0', ' ').strip();
        if (text.length() > MAX_BESCHREIBUNG) {
            throw ungueltig("Die Beschreibung ist zu lang, höchstens " + MAX_BESCHREIBUNG + " Zeichen.");
        }
        return text.isEmpty() ? null : text;
    }

    private static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }

    private static ResponseStatusException schonVorhanden(String name) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Eine Position „" + name + "“ gibt es schon.");
    }
}
