package org.example.kalkulationsprogramm.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantCreateRequestDto;
import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.util.Telefonnummer;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Stammdaten eines Lieferanten anlegen und ändern sowie E-Mail-Adressen ergänzen. Nach jeder
 * Adressänderung lernt die Mail-Zuordnung die neuen Adressen ({@link LieferantEmailResolver})
 * und ordnet alte Mails rückwirkend zu ({@link EmailAddressChangedEvent}).
 */
@Service
@RequiredArgsConstructor
public class LieferantStammdatenService {

    private final LieferantenRepository lieferantenRepository;
    private final KostenstelleRepository kostenstelleRepository;
    private final LieferantEmailResolver lieferantEmailResolver;
    private final ApplicationEventPublisher eventPublisher;

    /** Legt den Lieferanten an; 409, wenn der Name (ohne Groß-/Kleinschreibung) schon vergeben ist. */
    @Transactional
    public Lieferanten anlegen(LieferantCreateRequestDto request) {
        String name = request.getLieferantenname().trim();
        pruefeNameFrei(name);
        Lieferanten lieferant = new Lieferanten();
        uebernehme(lieferant, name, request);
        Lieferanten saved = lieferantenRepository.save(lieferant);
        meldeAdressen(EmailAddressChangedEvent.forNewEntity(EmailAddressChangedEvent.EntityType.LIEFERANT,
                saved.getId(), saved.getKundenEmails()));
        return saved;
    }

    /** Überschreibt alle Stammdaten; 409, wenn der neue Name einem anderen Lieferanten gehört. */
    @Transactional
    public void aktualisiere(Lieferanten lieferant, LieferantCreateRequestDto request) {
        String name = request.getLieferantenname().trim();
        if (!lieferant.getLieferantenname().equalsIgnoreCase(name)) {
            pruefeNameFrei(name);
        }
        uebernehme(lieferant, name, request);
        lieferantenRepository.save(lieferant);
        meldeAdressen(EmailAddressChangedEvent.forAddressChange(EmailAddressChangedEvent.EntityType.LIEFERANT,
                lieferant.getId(), lieferant.getKundenEmails(), lieferant.getKundenEmails()));
    }

    /**
     * Ergänzt eine E-Mail-Adresse (klein geschrieben, ohne Leerraum).
     *
     * @return {@code false}, wenn der Lieferant sie schon hat
     */
    @Transactional
    public boolean fuegeEmailHinzu(Lieferanten lieferant, String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (lieferant.getKundenEmails() == null) {
            lieferant.setKundenEmails(new ArrayList<>());
        }
        if (lieferant.getKundenEmails().contains(normalized)) {
            return false;
        }
        lieferant.getKundenEmails().add(normalized);
        lieferantenRepository.save(lieferant);
        meldeAdressen(EmailAddressChangedEvent.forAddressChange(EmailAddressChangedEvent.EntityType.LIEFERANT,
                lieferant.getId(), List.of(normalized), new ArrayList<>(lieferant.getKundenEmails())));
        return true;
    }

    private void pruefeNameFrei(String name) {
        lieferantenRepository.findByLieferantennameIgnoreCase(name)
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Lieferant existiert bereits.");
                });
    }

    private void uebernehme(Lieferanten lieferant, String name, LieferantCreateRequestDto request) {
        lieferant.setLieferantenname(name);
        lieferant.setAliasName(trimToNull(request.getAliasName()));
        lieferant.setEigeneKundennummer(trimToNull(request.getEigeneKundennummer()));
        lieferant.setLieferantenTyp(trimToNull(request.getLieferantenTyp()));
        lieferant.setRollen(request.getRollen() != null ? new HashSet<>(request.getRollen()) : new HashSet<>());
        lieferant.setStrasse(trimToNull(request.getStrasse()));
        lieferant.setPlz(trimToNull(request.getPlz()));
        lieferant.setOrt(trimToNull(request.getOrt()));
        lieferant.setTelefon(Telefonnummer.ohneReineVorwahl(request.getTelefon()));
        lieferant.setMobiltelefon(Telefonnummer.ohneReineVorwahl(request.getMobiltelefon()));
        lieferant.setIstAktiv(request.getIstAktiv() != null ? request.getIstAktiv() : Boolean.TRUE);
        lieferant.setStartZusammenarbeit(toDate(request.getStartZusammenarbeit()));
        lieferant.setKundenEmails(new ArrayList<>(normalizeEmails(request.getKundenEmails())));
        lieferant.setStandardKostenstelle(resolveKostenstelle(request.getStandardKostenstelleId()));
        lieferant.setVorauskasse(Boolean.TRUE.equals(request.getVorauskasse()));
    }

    /**
     * Mail-Zuordnung nach dem Commit auffrischen und Rückwirkung anstoßen; ein Fehler dort darf das
     * Speichern nicht kippen. Der Backfill lädt die Zuordnung vor dem Prüfen selbst neu, die Reihenfolge
     * der beiden Nach-Commit-Aufgaben spielt also keine Rolle.
     */
    private void meldeAdressen(EmailAddressChangedEvent event) {
        try {
            lieferantEmailResolver.neuLadenNachCommit();
            eventPublisher.publishEvent(event);
        } catch (Exception ignored) {
            // Die Zuordnung holt der nächste Lauf nach.
        }
    }

    private Kostenstelle resolveKostenstelle(Long id) {
        if (id == null) {
            return null;
        }
        return kostenstelleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Kostenstelle mit ID " + id + " nicht gefunden."));
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static Date toDate(LocalDate value) {
        if (value == null) {
            return null;
        }
        return Date.from(value.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private static List<String> normalizeEmails(List<String> emails) {
        if (emails == null) {
            return List.of();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String email : emails) {
            if (StringUtils.hasText(email)) {
                normalized.add(email.trim().toLowerCase(Locale.ROOT));
            }
        }
        return new ArrayList<>(normalized);
    }
}
