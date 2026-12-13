package org.example.kalkulationsprogramm.service.mail.liste;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.EmailOrdner;
import org.example.kalkulationsprogramm.dto.Email.UnifiedEmailDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.FristOrdnerAbfragen;
import org.example.kalkulationsprogramm.repository.FristOrdnerAbfragen.Leser;
import org.example.kalkulationsprogramm.service.EmailGelesenService;
import org.example.kalkulationsprogramm.service.GelesenStand;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeit;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Spam, Newsletter und Papierkorb: Seit nichts mehr gelöscht wird, blenden diese Ordner Mails nach
 * {@value #SICHTBAR_TAGE} Tagen aus (Spam/Newsletter ab der Einordnung, Papierkorb ab dem Löschen).
 * Die Mails bleiben gespeichert, die Suche findet sie weiter.
 *
 * <p>Die eine Stelle für diese Frist: Ordnerliste, Zähler ({@code /api/emails/stats}) und „alle als
 * gelesen markieren“ fragen hier und meinen so dieselben Mails. Gefiltert, sortiert und geschnitten
 * wird in der Datenbank ({@link FristOrdnerAbfragen}).</p>
 */
@Service
@RequiredArgsConstructor
public class FristOrdner {

    /** So viele Tage zeigen Spam, Newsletter und Papierkorb eine Mail. */
    public static final int SICHTBAR_TAGE = 30;

    /** Höchstens so viele Mails je Seite (größere Werte werden begrenzt). */
    public static final int MAX_LIMIT = 200;

    private static final List<EmailOrdner> ORDNER = List.of(EmailOrdner.SPAM, EmailOrdner.NEWSLETTER,
            EmailOrdner.TRASH);

    private final FristOrdnerAbfragen abfragen;
    private final PostfachSichtbarkeitService postfachSichtbarkeitService;
    private final EmailGelesenService emailGelesenService;
    private final EmailListenDtoMapper mapper;
    private final Clock clock;

    /** Gesamtzahl und ungelesene Mails eines Ordners (innerhalb der Frist). */
    public record Zaehler(long gesamt, long ungelesen) {
    }

    /** Ab hier zeigen die Ordner Mails. */
    public LocalDateTime ab() {
        return LocalDateTime.now(clock).minusDays(SICHTBAR_TAGE);
    }

    /**
     * Eine Seite des Ordners für den angemeldeten Benutzer, neueste zuerst.
     *
     * @throws UngueltigeEingabeException bei negativem {@code offset} oder {@code limit} unter 1
     */
    @Transactional(readOnly = true)
    public List<UnifiedEmailDto> seite(EmailOrdner ordner, int offset, int limit, boolean nurUngelesen,
            Authentication authentication) {
        pruefeFristOrdner(ordner);
        if (offset < 0) {
            throw new UngueltigeEingabeException("Die Startposition der Liste darf nicht negativ sein.");
        }
        if (limit < 1) {
            throw new UngueltigeEingabeException("Es muss mindestens eine E-Mail je Seite geladen werden.");
        }
        GelesenStand gelesen = emailGelesenService.fuer(authentication);
        return abfragen.seite(ordner, ab(), leser(authentication), nurUngelesen, offset, Math.min(limit, MAX_LIMIT))
                .stream()
                .map(email -> mapper.listenDto(email, gelesen))
                .toList();
    }

    /** Zähler für Spam, Newsletter und Papierkorb – gezählt in der Datenbank. */
    @Transactional(readOnly = true)
    public Map<EmailOrdner, Zaehler> zaehler(Authentication authentication) {
        Leser leser = leser(authentication);
        LocalDateTime ab = ab();
        Map<EmailOrdner, Zaehler> zaehler = new EnumMap<>(EmailOrdner.class);
        for (EmailOrdner ordner : ORDNER) {
            zaehler.put(ordner, new Zaehler(abfragen.zaehle(ordner, ab, leser, false),
                    abfragen.zaehle(ordner, ab, leser, true)));
        }
        return zaehler;
    }

    /**
     * Markiert alle sichtbaren, ungelesenen Mails des Ordners innerhalb der Frist für den Benutzer als
     * gelesen. Ausgeblendete Mails bleiben, wie sie sind.
     *
     * @return Anzahl der eben gelesenen Mails
     */
    @Transactional
    public int alleAlsGelesen(EmailOrdner ordner, Authentication authentication) {
        pruefeFristOrdner(ordner);
        return emailGelesenService.alsGelesenMarkieren(authentication,
                abfragen.alleUngelesenen(ordner, ab(), leser(authentication))).size();
    }

    private Leser leser(Authentication authentication) {
        PostfachSichtbarkeit sichtbarkeit = postfachSichtbarkeitService.fuer(authentication);
        Long benutzerId = emailGelesenService.benutzerIdFuer(authentication).orElse(null);
        return new Leser(benutzerId,
                sichtbarkeit == null || sichtbarkeit.alles() ? null : sichtbarkeit.sichtbarePostfachIds());
    }

    private static void pruefeFristOrdner(EmailOrdner ordner) {
        if (!FristOrdnerAbfragen.hatFrist(ordner)) {
            throw new IllegalArgumentException("Ordner ohne Frist: " + ordner);
        }
    }
}
