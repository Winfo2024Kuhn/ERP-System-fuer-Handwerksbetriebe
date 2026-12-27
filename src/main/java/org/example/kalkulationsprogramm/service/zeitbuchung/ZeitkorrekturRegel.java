package org.example.kalkulationsprogramm.service.zeitbuchung;

import java.time.Clock;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.example.kalkulationsprogramm.service.ZeiterfassungEinstellungService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Welche Tage darf der Angemeldete am PC bearbeiten? Admins jeden, alle anderen (auch die Geschäftsführung ohne
 * Admin-Rolle) nur heute, für eigene wie fremde Zeiten. Die Einstellung
 * {@link ZeiterfassungEinstellungService#nachtraeglicheKorrekturErlaubt()} hebt die Grenze für alle auf.
 *
 * <p>Gilt nur für {@link ZeitbuchungBearbeitung}. Das Stempeln am Handy läuft daran vorbei, auch mit Zeiten vom
 * Vortag, die ohne Netz gestempelt wurden.</p>
 */
@Service
@RequiredArgsConstructor
public class ZeitkorrekturRegel {

    private final ZeiterfassungEinstellungService einstellungen;
    private final Clock clock;

    /** Die Rolle kommt immer aus der Anmeldung, nie aus dem Request. */
    public ZeitkorrekturRecht fuer(Authentication authentication) {
        boolean jederTag = PostfachSichtbarkeitService.istAdmin(authentication)
                || einstellungen.nachtraeglicheKorrekturErlaubt();
        return new ZeitkorrekturRecht(LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE)), !jederTag);
    }
}
