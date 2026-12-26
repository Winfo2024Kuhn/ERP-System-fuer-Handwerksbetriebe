package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.dto.Postfach.PostfachRefDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitZeitraumDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.PersonAbwesenheitDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Persönliche Abwesenheit: jeder Benutzer für sich, der Admin für jeden aktiven Benutzer. Sie gilt für das Postfach, das
 * dem Benutzer gerade zugeordnet ist. Welcher Benutzer gemeint ist, entscheidet der Controller aus der Anmeldung.
 */
@Service
@RequiredArgsConstructor
public class PersoenlicheAbwesenheitService {

    /** Interner Titel: bewusst neutral, damit nirgends ein Grund steht. */
    private static final String TITEL = "Abwesenheit";
    private static final int HOECHSTENS = 20;
    private static final Long KEINE_ID = -1L;

    private final FrontendUserProfileRepository profile;
    private final OutOfOfficeScheduleRepository notizen;
    private final AbwesenheitSpeicherung speicherung;
    private final AbwesenheitSignatur signatur;
    private final ApplicationEventPublisher ereignisse;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PersonAbwesenheitDto laden(Long profilId) {
        FrontendUserProfile profil = profil(profilId);
        LocalDate heute = AbwesenheitAnzeige.heute(clock);
        List<AbwesenheitDto> eintraege = notizen.findLaufendeUndKuenftige(profilId, heute, Limit.of(HOECHSTENS)).stream()
                .map(n -> AbwesenheitAnzeige.dto(n, heute)).toList();
        AbwesenheitZeitraumDto firmenurlaub = notizen.findFirmenurlaub(heute, Limit.of(1)).stream().findFirst()
                .map(n -> AbwesenheitAnzeige.zeitraum(n.getStartAt(), n.getEndAt(), heute)).orElse(null);
        return new PersonAbwesenheitDto(profilId, profil.getDisplayName(), PostfachRefDto.von(profil.getEmailAbsender()),
                AbwesenheitPostfach.hinweis(profil.getEmailAbsender()), mitbenutzer(profil), eintraege,
                notizen.countByBenutzerIdAndEndAtBefore(profilId, heute), signatur.vorschauPersoenlich(profilId),
                AbwesenheitText.VORSCHLAG_PERSOENLICH, firmenurlaub);
    }

    @Transactional(readOnly = true)
    public Seite<AbwesenheitDto> vergangene(Long profilId, int seite, int groesse) {
        profil(profilId);
        LocalDate heute = AbwesenheitAnzeige.heute(clock);
        return Seite.aus(notizen.findVergangene(profilId, heute,
                SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted())), n -> AbwesenheitAnzeige.dto(n, heute));
    }

    /**
     * Legt eine Abwesenheit an oder ändert sie.
     *
     * @param selbst der Benutzer speichert für sich selbst; {@code false} = ein Admin für ihn
     */
    @Transactional
    public AbwesenheitDto speichern(Long profilId, AbwesenheitSpeichern eingabe, boolean selbst) {
        LocalDate heute = AbwesenheitAnzeige.heute(clock);
        AbwesenheitPruefung.pruefe(eingabe, heute);
        // Sperre: Ein Doppelklick legt sonst zwei gleiche Notizen an, bevor die Prüfung die erste sieht.
        FrontendUserProfile profil = Optional.ofNullable(profilId).flatMap(profile::findAktivenZumSperren)
                .orElseThrow(PersoenlicheAbwesenheitService::keinBenutzer);
        OutOfOfficeSchedule notiz = eingabe.id() == null ? neue(profil) : eigene(profilId, eingabe.id());
        pruefePostfach(profil.getEmailAbsender(), eingabe.aktiv(), selbst);
        if (eingabe.aktiv()) {
            pruefeUeberschneidung(profilId, eingabe);
        }
        AbwesenheitDto gespeichert = AbwesenheitAnzeige.dto(speicherung.speichern(notiz, eingabe, TITEL), heute);
        if (selbst) {
            ereignisse.publishEvent(new EigeneAbwesenheitGespeichert(profilId, eingabe.von(), eingabe.bis()));
        }
        return gespeichert;
    }

    @Transactional
    public void loeschen(Long profilId, Long id) {
        profil(profilId);
        speicherung.loeschen(eigene(profilId, id));
    }

    private static OutOfOfficeSchedule neue(FrontendUserProfile profil) {
        OutOfOfficeSchedule notiz = new OutOfOfficeSchedule();
        notiz.setBenutzer(profil);
        return notiz;
    }

    /** Fremde Notizen gelten als „gibt es nicht“: So erfährt niemand, dass ein Kollege abwesend ist. */
    private OutOfOfficeSchedule eigene(Long profilId, Long id) {
        return notizen.findByIdAndBenutzerId(id, profilId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Diese Abwesenheit gibt es nicht mehr."));
    }

    private static void pruefePostfach(EmailAbsender postfach, boolean aktiv, boolean selbst) {
        if (postfach == null) {
            throw new UngueltigeEingabeException(selbst
                    ? "Dir ist noch kein Postfach zugeordnet. Das macht ein Admin in der Benutzerverwaltung."
                    : "Diesem Benutzer ist noch kein Postfach zugeordnet.");
        }
        if (aktiv && !AbwesenheitPostfach.antwortetAutomatisch(postfach)) {
            throw new UngueltigeEingabeException("Dieses Postfach verschickt keine automatischen Antworten.");
        }
    }

    private void pruefeUeberschneidung(Long profilId, AbwesenheitSpeichern eingabe) {
        Long ausser = eingabe.id() == null ? KEINE_ID : eingabe.id();
        notizen.findAktiveUeberschneidende(profilId, eingabe.von(), eingabe.bis(), ausser, Limit.of(1)).stream().findFirst()
                .ifPresent(n -> {
                    throw new UngueltigeEingabeException("In diesem Zeitraum gibt es schon eine Abwesenheit ("
                            + AbwesenheitText.datum(n.getStartAt()) + " bis " + AbwesenheitText.datum(n.getEndAt())
                            + "). Bitte ändere diese oder wähl andere Tage.");
                });
    }

    private List<String> mitbenutzer(FrontendUserProfile profil) {
        if (profil.getEmailAbsender() == null) {
            return List.of();
        }
        return profile.findByEmailAbsenderId(profil.getEmailAbsender().getId()).stream()
                .filter(p -> p.isActive() && !p.getId().equals(profil.getId()))
                .map(FrontendUserProfile::getDisplayName).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private FrontendUserProfile profil(Long id) {
        return Optional.ofNullable(id).flatMap(profile::findById).filter(FrontendUserProfile::isActive)
                .orElseThrow(PersoenlicheAbwesenheitService::keinBenutzer);
    }

    private static ResponseStatusException keinBenutzer() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Diesen Benutzer gibt es nicht oder er ist ausgeschaltet.");
    }
}
