package org.example.kalkulationsprogramm.service.einordnung;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.dto.Email.SpamAuswertungDto;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.SpamUrteilRepository;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.SpamUrteilArt;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.UrteilQuelle;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiTagesgrenze;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Zahlen für die Spam-Auswertung (Admin): Urteile von Hand, automatisch aussortierter Spam,
 * KI-Aufrufe und offene „Vielleicht Spam“. Alles als {@code COUNT} in der Datenbank; der Zeitraum
 * beginnt um Mitternacht (deutsche Zeit) vor {@code tage - 1} Tagen.
 */
@Service
@RequiredArgsConstructor
public class SpamAuswertungService {

    static final int HOECHSTENS_TAGE = 365;
    static final String FALSCHER_ZEITRAUM = "Bitte einen Zeitraum zwischen 1 und 365 Tagen wählen.";

    private final EmailRepository emails;
    private final SpamUrteilRepository urteile;
    private final KiTagesgrenze tagesgrenze;
    private final Clock uhr;

    /** @throws IllegalArgumentException wenn {@code tage} nicht zwischen 1 und 365 liegt */
    @Transactional(readOnly = true)
    public SpamAuswertungDto auswerten(int tage) {
        if (tage < 1 || tage > HOECHSTENS_TAGE) {
            throw new IllegalArgumentException(FALSCHER_ZEITRAUM);
        }
        LocalDateTime ab = LocalDate.now(uhr).minusDays(tage - 1L).atStartOfDay();
        return new SpamAuswertungDto(tage,
                urteile.zaehleAb(UrteilQuelle.HAND, SpamUrteilArt.SPAM, ab),
                urteile.zaehleAb(UrteilQuelle.HAND, SpamUrteilArt.KEIN_SPAM, ab),
                emails.zaehleAutomatischSpamAb(ab),
                tagesgrenze.verbrauchDerLetztenTage(KiFunktion.SPAM_PRUEFUNG, tage),
                emails.zaehleVielleichtSpamOffen());
    }
}
