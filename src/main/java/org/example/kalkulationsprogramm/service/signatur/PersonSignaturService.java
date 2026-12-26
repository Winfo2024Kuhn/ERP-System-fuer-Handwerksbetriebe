package org.example.kalkulationsprogramm.service.signatur;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.SignaturPersonAngaben;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.signatur.PersonSignatur;
import org.example.kalkulationsprogramm.dto.signatur.SignaturBenutzerDto;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.SignaturPersonAngabenRepository;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Persönliche Angaben in der Signatur: Jeder Benutzer für sich, der Admin für jeden aktiven Benutzer. Die Gestaltung
 * kommt immer aus dem Firmenstandard. Welcher Benutzer gemeint ist, entscheidet der Controller aus der Anmeldung.
 */
@Service
@RequiredArgsConstructor
public class PersonSignaturService {

    private final FrontendUserProfileRepository profilRepository;
    private final SignaturPersonAngabenRepository personRepository;
    private final FirmenstandardService standardService;
    private final SignaturAbgleich abgleich;
    private final EmailSignatureService signaturService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PersonSignatur laden(Long profilId) {
        FrontendUserProfile profil = profil(profilId);
        Optional<Firmenstandard> gespeichert = standardService.aktueller();
        Firmenstandard standard = gespeichert.orElseGet(standardService::aktuellerOderVorschlag);
        SignaturPerson eigene = PersonWerte.eigene(personRepository.findByProfilId(profilId).orElse(null));
        SignaturPerson vorgabe = PersonWerte.vorgabe(profil, standard);
        String html = profil.getDefaultSignature() == null ? null
                : signaturService.renderSignatureHtmlForPreview(profil.getDefaultSignature(), null);
        if (gespeichert.isPresent() && (html == null || !profil.getDefaultSignature().isAusFirmenstandard())) {
            // Der Abgleich steht noch aus – so sieht die Signatur gleich aus.
            html = erzeuge(standard, eigene, vorgabe);
        }
        return new PersonSignatur(profilId, gespeichert.isPresent(), profil.getMitarbeiter() != null, standard.zeigtFoto(),
                vorgabe, eigene, html);
    }

    @Transactional
    public PersonSignatur speichern(Long profilId, SignaturPerson eingabe) {
        SignaturPerson person = SignaturDatenPruefung.person(eingabe);
        boolean ohneStandard = standardService.gesperrt().isEmpty();
        FrontendUserProfile profil = profil(profilId);
        if (ohneStandard) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Es gibt noch keinen Firmenstandard. Erst wenn der Admin ihn festgelegt hat, kannst du deine Angaben anpassen.");
        }
        SignaturPersonAngaben zeile = personRepository.findByProfilId(profilId).orElseGet(SignaturPersonAngaben::new);
        zeile.setProfil(profil);
        zeile.setGeaendertAm(LocalDateTime.now(clock));
        PersonWerte.uebertrage(person, zeile);
        personRepository.saveAndFlush(zeile);
        abgleich.benutzer(List.of(profilId));
        return laden(profilId);
    }

    /** So sähe die Signatur mit diesen Angaben aus; speichert nichts. */
    @Transactional(readOnly = true)
    public String vorschau(Long profilId, SignaturPerson eingabe) {
        FrontendUserProfile profil = profil(profilId);
        Firmenstandard standard = standardService.aktuellerOderVorschlag();
        return erzeuge(standard, SignaturDatenPruefung.person(eingabe), PersonWerte.vorgabe(profil, standard));
    }

    /** Aktive Benutzer nach Name, mit dem, was in ihrer Signatur steht. */
    @Transactional(readOnly = true)
    public Seite<SignaturBenutzerDto> benutzer(int seite, int groesse) {
        Page<Long> ids = profilRepository.findAktiveIdsNachName(
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted()));
        Map<Long, FrontendUserProfile> profile = profilRepository.findAktiveFuerSignatur(ids.getContent()).stream()
                .collect(Collectors.toMap(FrontendUserProfile::getId, Function.identity()));
        Map<Long, SignaturPerson> angaben = personRepository.findOhneFoto(ids.getContent()).stream()
                .collect(Collectors.toMap(SignaturPersonAngabenRepository.OhneFoto::profilId, SignaturPersonAngabenRepository.OhneFoto::person));
        Firmenstandard standard = standardService.aktuellerOderVorschlag();
        return Seite.aus(ids, id -> zeile(profile.get(id), angaben.getOrDefault(id, SignaturPerson.AUTOMATISCH), standard));
    }

    private static SignaturBenutzerDto zeile(FrontendUserProfile profil, SignaturPerson eigene, Firmenstandard standard) {
        SignaturPerson wirksam = PersonWerte.wirksam(eigene, PersonWerte.vorgabe(profil, standard));
        return new SignaturBenutzerDto(profil.getId(), profil.getDisplayName(), profil.getMitarbeiter() != null,
                !wirksam.position().isBlank(), !wirksam.fotoUrl().isBlank(), eigene.angepasst(), wirksam.email());
    }

    private static String erzeuge(Firmenstandard standard, SignaturPerson eigene, SignaturPerson vorgabe) {
        return SignaturHtmlErzeuger.fertig(PersonWerte.einsetzen(standard.daten(), PersonWerte.wirksam(eigene, vorgabe)));
    }

    private FrontendUserProfile profil(Long id) {
        return Optional.ofNullable(id).flatMap(profilRepository::findById).filter(FrontendUserProfile::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Diesen Benutzer gibt es nicht oder er ist ausgeschaltet."));
    }
}
