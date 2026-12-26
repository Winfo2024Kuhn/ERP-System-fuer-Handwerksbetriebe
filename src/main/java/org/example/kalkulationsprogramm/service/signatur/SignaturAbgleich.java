package org.example.kalkulationsprogramm.service.signatur;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.SignaturFirmenstandard;
import org.example.kalkulationsprogramm.domain.SignaturPersonAngaben;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.repository.EmailSignatureRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository;
import org.example.kalkulationsprogramm.repository.SignaturFirmenstandardRepository;
import org.example.kalkulationsprogramm.repository.SignaturPersonAngabenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Hält die Signatur jedes aktiven Benutzers auf dem Stand des Firmenstandards: je Benutzer genau eine erzeugte Zeile in
 * {@code email_signature} ({@code aus_firmenstandard}), eingetragen als seine Standard-Signatur. Ohne Firmenstandard
 * passiert nichts.
 *
 * <p>Bekommt ein Benutzer zum ersten Mal eine erzeugte Signatur, übernimmt der Abgleich Foto, Position und Kontaktdaten
 * aus seiner früher selbst gestalteten ({@link SignaturUebernahme}) und stellt geplante Abwesenheitsnotizen um. Die alte
 * Signatur bleibt in der Datenbank, wird aber nicht mehr benutzt.</p>
 */
@Service
@RequiredArgsConstructor
public class SignaturAbgleich {

    private static final int MAX_NAME = 200;

    private final SignaturFirmenstandardRepository standardRepository;
    private final FrontendUserProfileRepository profilRepository;
    private final SignaturPersonAngabenRepository personRepository;
    private final EmailSignatureRepository signaturRepository;
    private final OutOfOfficeScheduleRepository abwesenheitRepository;
    private final FirmeninformationRepository firmaRepository;
    private final Clock clock;

    /** Alle aktiven Benutzer; liefert, wie viele jetzt eine Signatur aus dem Firmenstandard haben. */
    @Transactional
    public int alle() {
        return standard().map(s -> gleicheAb(s, profilRepository.findAktiveFuerSignatur())).orElse(0);
    }

    /** Nur diese Benutzer; ausgeschaltete werden übersprungen. */
    @Transactional
    public int benutzer(Collection<Long> profilIds) {
        if (profilIds.isEmpty()) {
            return 0;
        }
        return standard().map(s -> gleicheAb(s, profilRepository.findAktiveFuerSignatur(profilIds))).orElse(0);
    }

    /**
     * Vor dem Löschen eines Benutzers: Seine erzeugte Signatur enthält Name, Nummern und Foto und verschwindet mit ihm.
     */
    @Transactional
    public void entferneFuer(Long profilId) {
        // Erst sperren: Ein Abgleich im selben Moment legt sonst gleich wieder eine an.
        standard();
        for (EmailSignature signatur : signaturRepository.findByBesitzerIdInAndAusFirmenstandardTrue(List.of(profilId))) {
            Long id = signatur.getId();
            profilRepository.findById(profilId).ifPresent(p -> p.setDefaultSignature(null));
            // Schreibt das Leeren von oben und löst die Abwesenheitsnotizen, erst dann ist die Zeile frei.
            abwesenheitRepository.entferneSignatur(id);
            signaturRepository.deleteById(id);
        }
    }

    private Optional<Firmenstandard> standard() {
        return standardRepository.findeGesperrt(SignaturFirmenstandard.EINZIGE_ID).map(Firmenstandard::aus);
    }

    private int gleicheAb(Firmenstandard standard, List<FrontendUserProfile> profile) {
        List<Long> ids = profile.stream().map(FrontendUserProfile::getId).toList();
        Map<Long, SignaturPersonAngaben> angaben = personRepository.findByProfilIdIn(ids).stream()
                .collect(Collectors.toMap(a -> a.getProfil().getId(), Function.identity()));
        Map<Long, EmailSignature> erzeugte = signaturRepository.findByBesitzerIdInAndAusFirmenstandardTrue(ids).stream()
                .collect(Collectors.toMap(s -> s.getBesitzer().getId(), Function.identity()));
        for (FrontendUserProfile profil : profile) {
            EmailSignature signatur = erzeugte.get(profil.getId());
            SignaturPerson eigene = PersonWerte.eigene(angaben.get(profil.getId()));
            SignaturPerson vorgabe = PersonWerte.vorgabe(profil, standard);
            if (signatur == null && !angaben.containsKey(profil.getId())) {
                eigene = uebernimmAlte(profil, vorgabe, standard);
            }
            SignaturDaten daten = PersonWerte.einsetzen(standard.daten(), PersonWerte.wirksam(eigene, vorgabe));
            schreibe(profil, signatur, SignaturHtmlErzeuger.fertig(daten));
        }
        return profile.size();
    }

    private void schreibe(FrontendUserProfile profil, EmailSignature vorhandene, String html) {
        EmailSignature signatur = vorhandene == null ? new EmailSignature() : vorhandene;
        String name = "Firmenstandard: " + profil.getDisplayName();
        signatur.setName(name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name);
        signatur.setHtml(html);
        if (vorhandene == null) {
            signatur.setBesitzer(profil);
            signatur.setAusFirmenstandard(true);
            signatur = signaturRepository.save(signatur);
            abwesenheitRepository.stelleSignaturUm(profil.getId(), signatur, LocalDate.now(clock));
        }
        profil.setDefaultSignature(signatur);
    }

    /** Zuerst die bisher benutzte Signatur, sonst die zuletzt geänderte – aber nur, wenn sie dem Benutzer selbst gehört. */
    private SignaturPerson uebernimmAlte(FrontendUserProfile profil, SignaturPerson vorgabe, Firmenstandard standard) {
        Long bisherige = profil.getDefaultSignature() == null ? null : profil.getDefaultSignature().getId();
        List<EmailSignature> alte = signaturRepository
                .findByBesitzerIdAndAusFirmenstandardFalseAndVorlageDatenIsNotNullOrderByUpdatedAtDescIdDesc(profil.getId());
        Optional<SignaturDaten> daten = Stream.concat(alte.stream().filter(s -> s.getId().equals(bisherige)), alte.stream())
                .map(EmailSignature::getVorlageDaten).map(SignaturDatenJson::lese).flatMap(Optional::stream).findFirst();
        if (daten.isEmpty()) {
            return SignaturPerson.AUTOMATISCH;
        }
        Firmeninformation firma = firmaRepository.findFirmeninformation().orElseGet(Firmeninformation::new);
        SignaturPerson uebernommen = SignaturUebernahme.aus(daten.get(), vorgabe,
                vorhandene(standard.daten().telefon(), firma.getTelefon()), vorhandene(standard.daten().email(), firma.getEmail()));
        if (uebernommen.angepasst()) {
            SignaturPersonAngaben zeile = new SignaturPersonAngaben();
            zeile.setProfil(profil);
            zeile.setGeaendertAm(LocalDateTime.now(clock));
            PersonWerte.uebertrage(uebernommen, zeile);
            personRepository.save(zeile);
        }
        return uebernommen;
    }

    private static List<String> vorhandene(String... werte) {
        return Stream.of(werte).filter(w -> w != null && !w.isBlank()).map(String::strip).toList();
    }
}
