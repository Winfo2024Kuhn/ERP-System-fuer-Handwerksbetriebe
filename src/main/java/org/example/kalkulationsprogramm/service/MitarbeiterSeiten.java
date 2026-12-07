package org.example.kalkulationsprogramm.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterSeiteDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Mitarbeiter-Übersicht in Seiten: dieselben Personen wie {@link MitarbeiterService#list()} (alle
 * Menschen, auch ausgeschiedene), sortiert nach Nachname, Vorname. Suche, Sortierung und Seitenschnitt laufen in der
 * Datenbank; erst die IDs der Seite, dann die Personen dieser Seite samt Abteilungen und Krankenkasse
 * in einer Abfrage (kein Fetch-Join mit Paging, keine Abfrage je Person für die Abteilungen).
 */
@Service
@RequiredArgsConstructor
public class MitarbeiterSeiten {

    static final int STANDARD_GROESSE = 24;
    static final int MAX_GROESSE = 48;
    static final int MAX_SUCHE = 100;

    private final MitarbeiterRepository repository;
    private final MitarbeiterService mitarbeiterService;

    /**
     * @param seite  ab 0, negativ → 0
     * @param groesse Standard {@value #STANDARD_GROESSE}, zwischen 1 und {@value #MAX_GROESSE}
     * @param suche  ohne Groß-/Kleinschreibung über Vorname, Nachname, „Vorname Nachname“ und E-Mail;
     *               getrimmt, höchstens {@value #MAX_SUCHE} Zeichen, leer = alle
     */
    @Transactional(readOnly = true)
    public MitarbeiterSeiteDto seite(Integer seite, Integer groesse, String suche) {
        int nummer = Math.max(seite == null ? 0 : seite, 0);
        int anzahl = Math.min(Math.max(groesse == null ? STANDARD_GROESSE : groesse, 1), MAX_GROESSE);
        PageRequest anfrage = PageRequest.of(nummer, anzahl);
        String begriff = begriff(suche);
        Page<Long> ids = begriff == null
                ? repository.findMenschenIds(anfrage)
                : repository.sucheMenschenIds(LikeMuster.enthaelt(begriff), anfrage);
        return new MitarbeiterSeiteDto(laden(ids.getContent()).stream().map(mitarbeiterService::mapToDto).toList(),
                ids.getTotalElements(), nummer, anzahl);
    }

    /** Die Personen in der Reihenfolge der IDs (die Detail-Abfrage sortiert nicht). */
    private List<Mitarbeiter> laden(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Mitarbeiter> nachId = repository.findMitDetailsByIdIn(ids).stream()
                .collect(Collectors.toMap(Mitarbeiter::getId, Function.identity(), (a, b) -> a));
        return ids.stream().map(nachId::get).filter(Objects::nonNull).toList();
    }

    private static String begriff(String suche) {
        if (suche == null || suche.isBlank()) {
            return null;
        }
        String getrimmt = suche.strip();
        String gekuerzt = getrimmt.length() > MAX_SUCHE ? getrimmt.substring(0, MAX_SUCHE) : getrimmt;
        return gekuerzt.toLowerCase(Locale.ROOT);
    }
}
