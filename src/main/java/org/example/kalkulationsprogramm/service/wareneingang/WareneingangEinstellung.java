package org.example.kalkulationsprogramm.service.wareneingang;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Schalter für den ganzen Betrieb: Kontrollieren die Mitarbeiter am Handy angekommene Ware Position für Position?
 * Voreinstellung nein, dann genügt der Scan des Lieferscheins. Frühere Kontrollen bleiben beim Umschalten erhalten.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WareneingangEinstellung {

    static final String SCHLUESSEL = "wareneingang.erweiterte-kontrolle";

    private final SystemSettingsService settings;

    public boolean istErweitert() {
        return "true".equalsIgnoreCase(settings.get(SCHLUESSEL, "false"));
    }

    @Transactional
    public boolean speichere(Boolean erweitert) {
        if (erweitert == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Bitte angeben, ob Mitarbeiter angekommene Ware am Handy kontrollieren.");
        }
        settings.save(SCHLUESSEL, erweitert.toString(), "Kontrollieren Mitarbeiter angekommene Ware am Handy?");
        log.info("Wareneingangskontrolle am Handy: eingeschaltet={}", erweitert);
        return erweitert;
    }
}
