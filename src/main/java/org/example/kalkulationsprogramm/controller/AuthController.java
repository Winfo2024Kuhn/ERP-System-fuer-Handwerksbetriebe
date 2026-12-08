package org.example.kalkulationsprogramm.controller;

import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiVerfuegbarkeit;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final FrontendUserProfileService profileService;
    private final FrontendUserProfileRepository profileRepository;
    private final SystemSettingsService settingsService;
    private final KiDienst kiDienst;

    @GetMapping("/bootstrap-status")
    public ResponseEntity<BootstrapStatusResponse> bootstrapStatus() {
        boolean hasLoginUsers = profileRepository.countByUsernameIsNotNull() > 0;
        return ResponseEntity.ok(new BootstrapStatusResponse(
                hasLoginUsers,
                settingsService.isInitialConfigurationRequired()
        ));
    }

    /**
     * Serialisiert Prüfung + Anlage der Erst-Registrierung: Ohne Lock könnten
     * zwei parallele Requests beide "0 Nutzer" lesen und beide als Admin
     * angelegt werden. Der Service committet seine Transaktion vor der
     * Rückkehr, daher sieht der zweite Request im Lock den ersten Nutzer.
     */
    private static final Object REGISTRIERUNGS_LOCK = new Object();

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest request) {
        synchronized (REGISTRIERUNGS_LOCK) {
            if (profileRepository.countByUsernameIsNotNull() > 0) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Registrierung ist nur während der Einrichtungsphase möglich."));
            }
            try {
                FrontendUserProfile created = profileService.register(request.displayName(), request.username(), request.password());
                return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                        "id", created.getId(),
                        "username", created.getUsername(),
                        "displayName", created.getDisplayName()
                ));
            } catch (IllegalArgumentException ex) {
                return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
            }
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication authentication) {
        FrontendUserPrincipal principal = extractPrincipal(authentication);
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        FrontendUserProfile profile = profileService.findById(principal.getId()).orElse(null);
        if (profile == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        boolean isAdmin = profile.hasRole(FrontendUserRole.ADMIN);
        boolean requiresInitialSetup = isAdmin && settingsService.isInitialConfigurationRequired();
        // Für alle Nutzer: ohne KI-Schlüssel blendet die Oberfläche KI-Knöpfe aus oder sperrt sie.
        // Je Funktion, ob sie gerade läuft: Knöpfe einer abgeschalteten Funktion (z. B. die
        // Programm-Hilfe, wenn nur Mistral eingerichtet ist) blendet die Oberfläche aus.
        // Ein Aufruf, der die Einstellungen nur einmal liest – /me läuft bei jedem Seitenaufruf.
        KiVerfuegbarkeit ki = kiDienst.verfuegbarkeit();
        boolean kiAktiv = ki.irgendeinAnbieterEingerichtet();
        List<String> kiFunktionen = ki.funktionen().stream()
                .map(Enum::name)
                .toList();

        MitarbeiterInfo mitarbeiter = null;
        if (profile.getMitarbeiter() != null) {
            mitarbeiter = new MitarbeiterInfo(profile.getMitarbeiter().getId());
        }

        return ResponseEntity.ok(new MeResponse(
                profile.getId(),
                profile.getDisplayName(),
                profile.getUsername(),
                profile.isActive(),
                profile.getRoles(),
                isAdmin,
                requiresInitialSetup,
                kiAktiv,
                kiFunktionen,
                mitarbeiter
        ));
    }

    @PutMapping("/me/credentials")
    public ResponseEntity<?> updateOwnCredentials(@RequestBody CredentialsUpdateRequest request, Authentication authentication) {
        FrontendUserPrincipal principal = extractPrincipal(authentication);
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if ((request.username() == null || request.username().isBlank())
                && (request.password() == null || request.password().isBlank())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Bitte Benutzername oder Passwort angeben."));
        }

        try {
            FrontendUserProfile updated = profileService.updateCredentials(principal.getId(), request.username(), request.password());
            return ResponseEntity.ok(Map.of(
                    "id", updated.getId(),
                    "username", updated.getUsername(),
                    "displayName", updated.getDisplayName()
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    private FrontendUserPrincipal extractPrincipal(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            return null;
        }
        if (authentication.getPrincipal() instanceof FrontendUserPrincipal principal) {
            return principal;
        }
        return null;
    }

    public record RegisterRequest(String displayName, String username, String password) {
    }

    public record CredentialsUpdateRequest(String username, String password) {
    }

    public record BootstrapStatusResponse(boolean hasLoginUsers, boolean setupRequired) {
    }

    /** Verknüpfter Mitarbeiter; bewusst ohne Anmelde-Code (das PC-Programm braucht ihn nicht). */
    public record MitarbeiterInfo(Long id) {
    }

    public record MeResponse(
            Long id,
            String displayName,
            String username,
            boolean active,
            List<String> roles,
            boolean admin,
            boolean requiresInitialSetup,
            boolean kiAktiv,
            List<String> kiFunktionen,
            MitarbeiterInfo mitarbeiter
    ) {
    }
}
