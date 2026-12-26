package org.example.kalkulationsprogramm.service;

import java.util.Objects;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.dto.Email.EmailSignaturDto;
import org.example.kalkulationsprogramm.repository.EmailSignatureRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Wer sieht welche gespeicherte E-Mail-Signatur. Angelegt und geändert werden Signaturen in {@code service/signatur/}
 * (Firmenstandard, persönliche Angaben, automatische E-Mails).
 *
 * <p>Benutzer sehen ihre eigenen und ihre aktuelle Standard-Signatur (auch wenn sie ihnen nicht gehört), Admins alle.
 * Fremde Signaturen gelten als nicht vorhanden. Der Benutzer kommt ausschließlich aus der Anmeldung.</p>
 */
@Service
@RequiredArgsConstructor
public class EmailSignaturVerwaltungService {

    private final EmailSignatureRepository signaturRepository;
    private final FrontendUserProfileRepository profilRepository;
    private final EmailSignatureService signaturService;

    /** Angemeldeter Benutzer; {@code profilId == null}, wenn kein Benutzerprofil dahintersteht. */
    public record Benutzer(Long profilId, boolean admin) {
        public static final Benutzer KEINER = new Benutzer(null, false);
    }

    /** Ermittelt den Benutzer aus der Anmeldung – nie aus Angaben des Clients. */
    @Transactional(readOnly = true)
    public Benutzer benutzer(Authentication authentication) {
        return new Benutzer(signaturService.angemeldeteProfilId(authentication).orElse(null),
                EmailSignatureService.istAdmin(authentication));
    }

    /** Signatur, wenn der Benutzer sie sehen darf – sonst leer (auch wenn es sie gibt). */
    @Transactional(readOnly = true)
    public Optional<EmailSignature> sichtbare(Long id, Benutzer benutzer) {
        if (id == null) {
            return Optional.empty();
        }
        Long standardId = standardId(benutzer);
        return signaturRepository.findById(id).filter(s -> darfSehen(s, benutzer, standardId));
    }

    /**
     * Standard-Signatur zum Vorbelegen einer neuen Mail. Benutzer bekommen immer ihre eigene,
     * egal was der Client mitschickt; nur Admins dürfen nach der eines anderen Benutzers fragen.
     */
    @Transactional(readOnly = true)
    public Optional<EmailSignaturDto> standardSignatur(Benutzer benutzer, Long frontendUserId, String frontendUserName) {
        boolean fremdeAbfrage = benutzer.admin() && (frontendUserId != null || frontendUserName != null);
        Long profilId = fremdeAbfrage ? frontendUserId : benutzer.profilId();
        String profilName = fremdeAbfrage ? frontendUserName : null;
        if (profilId == null && profilName == null) {
            return Optional.empty();
        }
        return signaturService.getDefaultForFrontendUser(profilId, profilName)
                .map(s -> new EmailSignaturDto(s.getId(), s.getName(), s.getHtml()));
    }

    private Long standardId(Benutzer benutzer) {
        if (benutzer.profilId() == null) {
            return null;
        }
        return profilRepository.findById(benutzer.profilId())
                .map(FrontendUserProfile::getDefaultSignature)
                .map(EmailSignature::getId)
                .orElse(null);
    }

    private static boolean darfSehen(EmailSignature signatur, Benutzer benutzer, Long standardId) {
        if (benutzer.admin()) {
            return true;
        }
        if (benutzer.profilId() == null) {
            return false;
        }
        boolean eigene = signatur.getBesitzer() != null && Objects.equals(signatur.getBesitzer().getId(), benutzer.profilId());
        return eigene || (signatur.getId() != null && signatur.getId().equals(standardId));
    }
}
