package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Erlaubtes Buchungszeitfenster der Handy-App ({@code GET /api/zeiterfassung/mein/buchungszeitfenster}): Von wann
 * bis wann darf der Mitarbeiter heute stempeln? Die App beendet Buchungen außerhalb des Fensters selbst.
 * Ohne Zeiterfassung oder ohne hinterlegte Arbeitszeit bleiben beide Zeiten leer.
 */
@Service
@RequiredArgsConstructor
public class Buchungszeitfenster {

    private final AnmeldeCodes anmeldeCodes;
    private final ZeitkontoService zeitkontoService;

    /**
     * @throws RuntimeException „Mitarbeiter nicht gefunden“ bei unbekanntem oder inaktivem Code (Controller: 400)
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getBuchungszeitfenster(String token) {
        Mitarbeiter mitarbeiter = anmeldeCodes.findeAktiven(token)
                .orElseThrow(() -> new RuntimeException("Mitarbeiter nicht gefunden"));

        Optional<ZeitkontoVersion> version = zeitkontoService.versionAm(mitarbeiter.getId(), LocalDate.now());
        ZeitkontoVersion konto = Boolean.TRUE.equals(mitarbeiter.getFuehrtZeitkonto()) ? version.orElse(null) : null;

        Map<String, Object> result = new LinkedHashMap<>();
        ZeitkontoStatus.fuegeHinzu(result, mitarbeiter, version);
        result.put("buchungStartZeit", konto != null && konto.getBuchungStartZeit() != null
                ? konto.getBuchungStartZeit().toString() : null);
        result.put("buchungEndeZeit", konto != null && konto.getBuchungEndeZeit() != null
                ? konto.getBuchungEndeZeit().toString() : null);
        return result;
    }
}
