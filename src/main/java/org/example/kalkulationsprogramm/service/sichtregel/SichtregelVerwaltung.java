package org.example.kalkulationsprogramm.service.sichtregel;

import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.SichtregelRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Lesen und Speichern der Sichtregeln für die Einstellungsseiten (nur Admins, das prüft der Aufrufer).
 * Jeder Fachbereich (z. B. Kalender) zeigt nur seine eigenen {@link SichtBereich}e.
 */
@Service
@RequiredArgsConstructor
public class SichtregelVerwaltung {

    static final String UNBEKANNTE_ABTEILUNG = "Unbekannte Abteilung.";
    /** Mehr Abteilungen hat kein Betrieb; schützt vor riesigen Eingaben. */
    static final int MAX_ABTEILUNGEN = 500;

    private final SichtregelRepository repository;
    private final AbteilungRepository abteilungRepository;

    /** Gespeicherte Regeln der Bereiche; fehlt eine, steht der Standard des Bereichs drin (nicht gespeichert). */
    @Transactional(readOnly = true)
    public Map<SichtBereich, Sichtregel> lade(Collection<SichtBereich> bereiche) {
        Map<SichtBereich, Sichtregel> ergebnis = new EnumMap<>(SichtBereich.class);
        repository.findAllById(bereiche).forEach(r -> ergebnis.put(r.getBereich(), r));
        for (SichtBereich bereich : bereiche) {
            ergebnis.computeIfAbsent(bereich, SichtregelVerwaltung::standard);
        }
        return ergebnis;
    }

    /**
     * Speichert eine Regel. Bei „Alle“ werden die Abteilungen geleert; bei „nur Abteilungen“ ist auch eine
     * leere Liste erlaubt (dann sehen es nur Admin, Geschäftsführung und der Betroffene).
     *
     * @throws UngueltigeEingabeException bei unbekannten oder ungültigen Abteilungen
     */
    @Transactional
    public Sichtregel speichere(SichtBereich bereich, boolean nurAbteilungen, Collection<Long> abteilungIds) {
        Set<Long> ids = nurAbteilungen ? gepruefteAbteilungen(abteilungIds) : Set.of();
        Sichtregel regel = repository.findById(bereich).orElseGet(() -> new Sichtregel(bereich));
        regel.setNurAbteilungen(nurAbteilungen);
        regel.getAbteilungIds().clear();
        regel.getAbteilungIds().addAll(ids);
        return repository.save(regel);
    }

    private Set<Long> gepruefteAbteilungen(Collection<Long> abteilungIds) {
        if (abteilungIds == null || abteilungIds.isEmpty()) {
            return Set.of();
        }
        if (abteilungIds.size() > MAX_ABTEILUNGEN
                || abteilungIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new UngueltigeEingabeException(UNBEKANNTE_ABTEILUNG);
        }
        Set<Long> ids = new HashSet<>(abteilungIds);
        if (abteilungRepository.countByIdIn(ids) != ids.size()) {
            throw new UngueltigeEingabeException(UNBEKANNTE_ABTEILUNG);
        }
        return ids;
    }

    private static Sichtregel standard(SichtBereich bereich) {
        Sichtregel regel = new Sichtregel(bereich);
        regel.setNurAbteilungen(!bereich.isStandardFuerAlle());
        regel.setAbteilungIds(new HashSet<>(List.of()));
        return regel;
    }
}
