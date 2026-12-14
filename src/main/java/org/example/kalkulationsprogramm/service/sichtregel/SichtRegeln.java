package org.example.kalkulationsprogramm.service.sichtregel;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.example.kalkulationsprogramm.repository.SichtregelRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Die eine Prüfung „Wer sieht was“ für alle {@link SichtBereich}e – PC und Handy gleich.
 *
 * <p>Reihenfolge: Admin oder Geschäftsführung → ja; betrifft es den Betrachter selbst → ja; Regel „Alle“ → ja;
 * sonst ja, wenn sich die Abteilungen des Betrachters mit denen der Regel schneiden. Ohne gespeicherte Regel
 * gilt {@link SichtBereich#isStandardFuerAlle()}.
 *
 * <p>Aufrufer laden die Regeln einmal je Anfrage ({@link #fuer}) und prüfen dann je Eintrag im Speicher.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SichtRegeln {

    private final SichtregelRepository repository;

    /** Alle Regeln auf einmal – höchstens eine Zeile je Enum-Wert, also immer klein. */
    public Sichten fuer(SichtBetrachter betrachter) {
        Map<SichtBereich, Sichtregel> regeln = new EnumMap<>(SichtBereich.class);
        repository.findAll().forEach(r -> regeln.put(r.getBereich(), r));
        return new Sichten(betrachter == null ? SichtBetrachter.NIEMAND : betrachter, regeln);
    }

    /** Geladene Regeln für einen Betrachter. */
    public record Sichten(SichtBetrachter betrachter, Map<SichtBereich, Sichtregel> regeln) {

        /**
         * @param betroffenerMitarbeiterId Mitarbeiter, um den es geht (z. B. wer Urlaub hat), sonst {@code null}
         */
        public boolean darfSehen(SichtBereich bereich, Long betroffenerMitarbeiterId) {
            if (betrachter.siehtAlles()) {
                return true;
            }
            if (betroffenerMitarbeiterId != null && betroffenerMitarbeiterId.equals(betrachter.mitarbeiterId())) {
                return true;
            }
            Sichtregel regel = regeln.get(bereich);
            if (regel == null) {
                return bereich.isStandardFuerAlle();
            }
            if (!regel.isNurAbteilungen()) {
                return true;
            }
            Set<Long> erlaubt = regel.getAbteilungIds();
            return erlaubt != null && betrachter.abteilungIds().stream().anyMatch(erlaubt::contains);
        }
    }
}
