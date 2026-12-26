package org.example.kalkulationsprogramm.service.signatur;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.dto.signatur.AutomatischeMailSignaturDto;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.EmailSignatureRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Signatur unter E-Mails, die das Programm selbst verschickt. Eigenständig: Ein neuer Firmenstandard ändert sie nicht,
 * er dient nur als Vorschlag. Gespeichert ist sie als {@code is_system_default}-Zeile in {@code email_signature}.
 */
@Service
@RequiredArgsConstructor
public class AutomatischeMailSignaturService {

    static final String NAME = "Automatische E-Mails";

    private final EmailSignatureRepository repository;
    private final FrontendUserProfileRepository profilRepository;
    private final FirmenstandardService standardService;
    private final EmailSignatureService signaturService;

    @Transactional(readOnly = true)
    public AutomatischeMailSignaturDto laden() {
        return zuDto(repository.findFirstByIsSystemDefaultTrue().filter(s -> !EmailSignatureService.isPlatzhalter(s)));
    }

    @Transactional
    public AutomatischeMailSignaturDto speichern(SignaturDaten eingabe) {
        SignaturDaten daten = SignaturDatenPruefung.zumSpeichern(eingabe);
        String html = SignaturHtmlErzeuger.fertig(daten);
        if (!SignaturHtmlErzeuger.hatInhalt(html)) {
            throw new UngueltigeEingabeException("Die Signatur ist leer. Bitte trag mindestens den Firmennamen ein.");
        }
        EmailSignature zeile = repository.findFirstByIsSystemDefaultTrue().filter(this::gehoertNiemandem)
                .orElseGet(EmailSignature::new);
        zeile.setName(NAME);
        zeile.setHtml(html);
        zeile.setVorlageDaten(SignaturDatenJson.schreibe(daten));
        zeile.setSystemDefault(true);
        zeile = repository.save(zeile);
        repository.clearSystemDefaultExcept(zeile.getId());
        return zuDto(Optional.of(zeile));
    }

    /**
     * Früher konnte die persönliche Signatur eines Benutzers zugleich unter den automatischen Mails stehen. Sie bleibt
     * dann unangetastet, die Signatur für automatische E-Mails bekommt eine eigene Zeile.
     */
    private boolean gehoertNiemandem(EmailSignature s) {
        return s.getBesitzer() == null && !s.isFirmenVorlage() && !profilRepository.existsByDefaultSignatureId(s.getId());
    }

    private AutomatischeMailSignaturDto zuDto(Optional<EmailSignature> signatur) {
        Optional<SignaturDaten> formular = signatur.map(EmailSignature::getVorlageDaten).flatMap(SignaturDatenJson::lese)
                .map(SignaturVorbelegung::nurErlaubteBilder);
        return new AutomatischeMailSignaturDto(signatur.isPresent(), formular.isPresent(),
                formular.orElseGet(() -> standardService.aktuellerOderVorschlag().daten()),
                signatur.map(s -> signaturService.renderSignatureHtmlForPreview(s, null)).orElse(null));
    }
}
