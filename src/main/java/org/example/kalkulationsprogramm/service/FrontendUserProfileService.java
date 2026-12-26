package org.example.kalkulationsprogramm.service;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.event.SignaturAngabenGeaendert;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailGelesenRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.signatur.SignaturAbgleich;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FrontendUserProfileService {

    private final FrontendUserProfileRepository repository;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final EmailAbsenderRepository emailAbsenderRepository;
    private final EmailGelesenRepository emailGelesenRepository;
    private final PasswordEncoder passwordEncoder;
    private final SignaturAbgleich signaturAbgleich;
    private final ApplicationEventPublisher ereignisse;

    @Transactional(readOnly = true)
    public List<FrontendUserProfile> list() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<FrontendUserProfile> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return repository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<FrontendUserProfile> findByDisplayName(String displayName) {
        if (displayName == null) {
            return Optional.empty();
        }
        String normalized = displayName.trim();
        if (normalized.isEmpty()) {
            return Optional.empty();
        }
        return repository.findByDisplayNameIgnoreCase(normalized);
    }

    @Transactional(readOnly = true)
    public Optional<FrontendUserProfile> findByUsername(String username) {
        String normalized = normalizeUsername(username);
        if (normalized == null) {
            return Optional.empty();
        }
        return repository.findByUsernameIgnoreCase(normalized);
    }

    /**
     * Legt einen Benutzer an oder ändert ihn. Seine E-Mail-Signatur entsteht nach dem Speichern
     * automatisch aus dem Firmenstandard und dem zugewiesenen Mitarbeiter.
     */
    @Transactional
    public FrontendUserProfile saveOrUpdate(
            FrontendUserProfile profile,
            Long mitarbeiterId,
            String username,
            String rawPassword,
            Set<FrontendUserRole> roles,
            Boolean active,
            Long emailAbsenderId
    ) {
        Mitarbeiter mitarbeiter = null;
        if (mitarbeiterId != null) {
            mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId).orElse(null);
        }
        EmailAbsender emailAbsender = null;
        if (emailAbsenderId != null) {
            emailAbsender = emailAbsenderRepository.findById(emailAbsenderId).orElseThrow(
                    () -> new IllegalArgumentException("E-Mail-Absender nicht gefunden: " + emailAbsenderId));
        }

        boolean usernameProvided = username != null && !username.isBlank();
        String normalizedUsername = usernameProvided ? normalizeUsername(username) : null;

        FrontendUserProfile target;
        boolean creating = profile.getId() == null;
        if (profile.getId() != null) {
            target = repository.findById(profile.getId()).orElseThrow();
            target.setDisplayName(profile.getDisplayName());
            target.setShortCode(profile.getShortCode());
        } else {
            target = profile;
        }

        if (creating || usernameProvided) {
            ensureUsernameAvailable(normalizedUsername, target.getId());
        }

        Set<FrontendUserRole> normalizedRoles = normalizeRoleSet(roles, creating ? null : target.getRoleSet());
        boolean targetActive = active != null ? active : (creating || target.isActive());

        ensureAdminSafetyOnUpdate(target, normalizedRoles, targetActive);

        if (creating || usernameProvided) {
            target.setUsername(normalizedUsername);
        }
        if (rawPassword != null && !rawPassword.isBlank()) {
            validatePassword(rawPassword);
            target.setPasswordHash(passwordEncoder.encode(rawPassword));
        }
        target.setRoleSet(normalizedRoles);
        target.setActive(targetActive);

        if (creating && (target.getPasswordHash() == null || target.getPasswordHash().isBlank()) && normalizedUsername != null) {
            throw new IllegalArgumentException("Für neue Benutzer mit Login ist ein Passwort erforderlich.");
        }

        target.setMitarbeiter(mitarbeiter);
        target.setEmailAbsender(emailAbsender);

        if (target.getShortCode() == null || target.getShortCode().isBlank()) {
            target.setShortCode(generateShortCode(target.getDisplayName()));
        }

        FrontendUserProfile gespeichert = repository.save(target);
        if (creating) {
            bisherigeMailsAlsGelesen(gespeichert);
        }
        ereignisse.publishEvent(SignaturAngabenGeaendert.benutzer(gespeichert.getId()));
        return gespeichert;
    }

    /**
     * „Gelesen“ gilt pro Person: Ein neuer Benutzer startet mit allen schon vorhandenen Mails als
     * gelesen – sonst stünde er am ersten Tag vor Tausenden „neuen“ Mails und Glocken-Hinweisen.
     */
    private void bisherigeMailsAlsGelesen(FrontendUserProfile benutzer) {
        emailGelesenRepository.alleMailsAlsGelesen(benutzer.getId(), EmailDirection.IN, LocalDateTime.now());
    }

    @Transactional
    public FrontendUserProfile register(String displayName, String username, String rawPassword) {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Anzeigename ist erforderlich.");
        }

        String normalizedUsername = normalizeUsername(username);
        if (normalizedUsername == null) {
            throw new IllegalArgumentException("Benutzername ist erforderlich.");
        }

        validatePassword(rawPassword);
        ensureUsernameAvailable(normalizedUsername, null);

        // Einrichtungsphase (Neuinstallation): Der erste Nutzer, der sich
        // registriert, wird automatisch Admin — es gibt keinen vorab
        // angelegten Bootstrap-Admin mehr.
        boolean ersterNutzer = repository.countByUsernameIsNotNull() == 0;

        FrontendUserProfile profile = new FrontendUserProfile();
        profile.setDisplayName(displayName.trim());
        profile.setShortCode(generateShortCode(displayName));
        profile.setUsername(normalizedUsername);
        profile.setPasswordHash(passwordEncoder.encode(rawPassword));
        profile.setActive(true);
        profile.setRoleSet(ersterNutzer
                ? new LinkedHashSet<>(Set.of(FrontendUserRole.ADMIN, FrontendUserRole.USER))
                : new LinkedHashSet<>(Set.of(FrontendUserRole.USER)));
        FrontendUserProfile gespeichert = repository.save(profile);
        bisherigeMailsAlsGelesen(gespeichert);
        ereignisse.publishEvent(SignaturAngabenGeaendert.benutzer(gespeichert.getId()));
        return gespeichert;
    }

    @Transactional
    public FrontendUserProfile updateCredentials(Long profileId, String username, String rawPassword) {
        FrontendUserProfile profile = repository.findById(profileId).orElseThrow();

        String normalizedUsername = normalizeUsername(username);
        if (normalizedUsername != null && !normalizedUsername.equalsIgnoreCase(profile.getUsername())) {
            ensureUsernameAvailable(normalizedUsername, profileId);
            profile.setUsername(normalizedUsername);
        }

        if (rawPassword != null && !rawPassword.isBlank()) {
            validatePassword(rawPassword);
            profile.setPasswordHash(passwordEncoder.encode(rawPassword));
        }

        return repository.save(profile);
    }

    @Transactional
    public void delete(Long id) {
        FrontendUserProfile profile = repository.findById(id).orElseThrow();
        if (profile.isActive() && profile.hasRole(FrontendUserRole.ADMIN) && countOtherActiveAdmins(id) == 0) {
            throw new IllegalStateException("Mindestens ein aktiver Admin muss bestehen bleiben.");
        }
        signaturAbgleich.entferneFuer(id);
        repository.deleteById(id);
    }

    private void ensureAdminSafetyOnUpdate(FrontendUserProfile existingProfile,
                                           Set<FrontendUserRole> newRoles,
                                           boolean newActiveState) {
        if (existingProfile.getId() == null) {
            return;
        }

        boolean currentlyActiveAdmin = existingProfile.isActive() && existingProfile.hasRole(FrontendUserRole.ADMIN);
        boolean remainsActiveAdmin = newActiveState && newRoles.contains(FrontendUserRole.ADMIN);

        if (currentlyActiveAdmin && !remainsActiveAdmin && countOtherActiveAdmins(existingProfile.getId()) == 0) {
            throw new IllegalStateException("Mindestens ein aktiver Admin muss bestehen bleiben.");
        }
    }

    private long countOtherActiveAdmins(Long excludedProfileId) {
        return repository.countActiveByRoleExcludingId(FrontendUserRole.ADMIN, excludedProfileId);
    }

    private Set<FrontendUserRole> normalizeRoleSet(Set<FrontendUserRole> requestedRoles, Set<FrontendUserRole> fallback) {
        LinkedHashSet<FrontendUserRole> normalized = new LinkedHashSet<>();

        if (requestedRoles != null) {
            normalized.addAll(requestedRoles);
        }

        if (normalized.isEmpty() && fallback != null) {
            normalized.addAll(fallback);
        }

        if (normalized.isEmpty()) {
            normalized.add(FrontendUserRole.USER);
        }

        return normalized;
    }

    private void ensureUsernameAvailable(String normalizedUsername, Long currentProfileId) {
        if (normalizedUsername == null) {
            return;
        }

        Optional<FrontendUserProfile> existing = repository.findByUsernameIgnoreCase(normalizedUsername);
        if (existing.isPresent() && (currentProfileId == null || !existing.get().getId().equals(currentProfileId))) {
            throw new IllegalArgumentException("Benutzername ist bereits vergeben.");
        }
    }

    private String normalizeUsername(String username) {
        if (username == null) {
            return null;
        }
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        if (normalized.isBlank()) {
            return null;
        }
        return normalized;
    }

    private void validatePassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Passwort ist erforderlich.");
        }
        if (rawPassword.length() < 8) {
            throw new IllegalArgumentException("Passwort muss mindestens 8 Zeichen lang sein.");
        }
    }

    private String generateShortCode(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return null;
        }
        String[] parts = displayName.trim().split("\\s+");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (!part.isBlank()) {
                builder.append(Character.toUpperCase(part.charAt(0)));
            }
            if (builder.length() >= 4) {
                break;
            }
        }
        if (builder.length() == 0) {
            return null;
        }
        return builder.toString();
    }
}
