package org.example.kalkulationsprogramm.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Mitarbeiter-Übersicht in Seiten: ohne Filter dieselben Personen wie {@link MitarbeiterService#list()} (alle
 * Menschen, auch ausgeschiedene), sortiert nach Nachname, Vorname. Suche, Filter ({@link MitarbeiterFilter}: Abteilung,
 * Aktiv), Zählung, Sortierung und Seitenschnitt laufen in einer Abfrage in der Datenbank; erst die IDs der Seite,
 * dann die Personen dieser Seite samt Abteilungen und Krankenkasse
 * in einer Abfrage (kein Fetch-Join mit Paging, keine Abfrage je Person für die Abteilungen).
 */
@Service
@RequiredArgsConstructor
public class MitarbeiterSeiten {

    /** Standard-Seitengröße als Text für {@code @RequestParam(defaultValue = …)}. */
    public static final String STANDARD_GROESSE_TEXT = "24";
    static final int MAX_GROESSE = 48;
    static final int MAX_SUCHE = 100;

    private final MitarbeiterRepository repository;
    private final MitarbeiterService mitarbeiterService;

    /**
     * @param seite   ab 0; Grenzen setzt {@link SeitenAnfrage} (negativ → 0)
     * @param groesse zwischen 1 und {@value #MAX_GROESSE} (Standard am Endpunkt {@value #STANDARD_GROESSE_TEXT})
     * @param filter  Suche ohne Groß-/Kleinschreibung über Vorname, Nachname, „Vorname Nachname“ und E-Mail
     *                (getrimmt, höchstens {@value #MAX_SUCHE} Zeichen, Längeres wird gekürzt, leer = alle), dazu
     *                optional Abteilung und Aktiv; {@link MitarbeiterFilter#ALLE} = alle Menschen
     */
    @Transactional(readOnly = true)
    public Seite<MitarbeiterDto> seite(int seite, int groesse, MitarbeiterFilter filter) {
        Pageable anfrage = SeitenAnfrage.von(seite, groesse, MAX_GROESSE, Sort.unsorted());
        String begriff = begriff(filter.suche());
        Page<Long> ids = repository.filtereMenschenIds(begriff == null ? null : LikeMuster.enthaelt(begriff),
                filter.abteilungId(), filter.aktiv(), anfrage);
        List<MitarbeiterDto> eintraege = laden(ids.getContent()).stream().map(mitarbeiterService::mapToDto).toList();
        return new Seite<>(eintraege, ids.getTotalElements(), anfrage.getPageNumber(), anfrage.getPageSize());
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
