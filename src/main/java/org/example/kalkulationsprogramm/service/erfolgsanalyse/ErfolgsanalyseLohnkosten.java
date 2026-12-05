package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetzeLader;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Lädt die tatsächlich gezahlten Löhne eines Jahres für die Erfolgsanalyse: eine Aggregat-Abfrage
 * über die Lohnabrechnungen und einmal die Sätze für Sozialversicherung und BG. Lohndaten – nur
 * für Admins aufrufen.
 */
@Component
@RequiredArgsConstructor
public class ErfolgsanalyseLohnkosten {

    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnnebenkostenSaetzeLader saetzeLader;

    public LohnkostenJahr fuerJahr(int jahr) {
        return LohnkostenJahr.aus(jahr, lohnabrechnungRepository.summeBruttoJeMonatUndSvGruppe(jahr),
                saetzeLader.fuerJahr(jahr));
    }
}
