package org.example.kalkulationsprogramm.service.abwesenheit;

import java.io.File;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Welche Signatur unter einer automatischen Antwort steht: immer die beim Senden aktuelle – persönlich die
 * Standard-Signatur des Benutzers, sonst die für automatische E-Mails. Nur alte Notizen behalten ihre fest gewählte.
 */
@Component
@RequiredArgsConstructor
public class AbwesenheitSignatur {

    private final EmailSignatureService signaturen;

    /**
     * Was beim Senden unter den Text kommt.
     *
     * @param bilder Bilder der Signatur nach ihrer Content-ID
     */
    public record Anhang(String html, Map<String, File> bilder) {

        private static final Anhang LEER = new Anhang("", Map.of());
    }

    public Anhang zumSenden(OutOfOfficeSchedule notiz) {
        return signatur(notiz).map(s -> new Anhang(
                Objects.requireNonNullElse(signaturen.renderSignatureHtmlForEmail(s, null), ""),
                signaturen.buildInlineCidFileMap(s))).orElse(Anhang.LEER);
    }

    private Optional<EmailSignature> signatur(OutOfOfficeSchedule notiz) {
        if (notiz.getSignature() != null) {
            return Optional.of(notiz.getSignature());
        }
        if (!notiz.isSignaturAnhaengen()) {
            return Optional.empty();
        }
        return notiz.getBenutzer() == null ? signaturen.getSystemDefaultSignature()
                : signaturen.getDefaultForFrontendUser(notiz.getBenutzer().getId());
    }

    /** Vorschau der aktuellen Signatur eines Benutzers, {@code null} ohne Signatur. */
    String vorschauPersoenlich(Long profilId) {
        return vorschau(signaturen.getDefaultForFrontendUser(profilId));
    }

    /** Vorschau der Signatur für automatische E-Mails, {@code null} ohne Signatur. */
    String vorschauBetrieb() {
        return vorschau(signaturen.getSystemDefaultSignature());
    }

    private String vorschau(Optional<EmailSignature> signatur) {
        return signatur.map(s -> signaturen.renderSignatureHtmlForPreview(s, null)).orElse(null);
    }
}
