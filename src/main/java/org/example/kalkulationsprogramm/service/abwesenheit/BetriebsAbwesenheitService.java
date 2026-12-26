package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.dto.Postfach.PostfachRefDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebVorgabenDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebsAbwesenheitDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Abwesenheit des Betriebs: Firmenurlaub für alle Postfächer (nur Admins) oder für gewählte allgemeine.
 *
 * <p>Wer kein Admin ist, sieht und bearbeitet nur Notizen, deren Postfächer er alle nutzen darf
 * ({@link BetriebsPostfaecher}). Alles andere gilt für ihn als „gibt es nicht“. Persönliche Notizen erreicht man hier nie.</p>
 */
@Service
@RequiredArgsConstructor
public class BetriebsAbwesenheitService {

    private final OutOfOfficeScheduleRepository notizen;
    private final BetriebsPostfaecher postfaecher;
    private final AbwesenheitSpeicherung speicherung;
    private final AbwesenheitSignatur signatur;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Seite<BetriebsAbwesenheitDto> liste(int seite, int groesse, Authentication authentication) {
        Pageable anfrage = SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted());
        LocalDate heute = AbwesenheitAnzeige.heute(clock);
        return Seite.aus(sichtbare(anfrage, authentication), n -> AbwesenheitAnzeige.betrieb(n, heute));
    }

    private Page<OutOfOfficeSchedule> sichtbare(Pageable anfrage, Authentication authentication) {
        if (PostfachSichtbarkeitService.istAdmin(authentication)) {
            return notizen.findBetrieb(anfrage);
        }
        Set<Long> erlaubt = postfaecher.bearbeitbar(authentication);
        return erlaubt.isEmpty() ? Page.empty(anfrage) : notizen.findBetriebNurMit(erlaubt, anfrage);
    }

    @Transactional(readOnly = true)
    public BetriebVorgabenDto vorgaben(Authentication authentication) {
        return new BetriebVorgabenDto(PostfachSichtbarkeitService.istAdmin(authentication),
                postfaecher.auswahl(authentication).allgemeine().stream().map(PostfachRefDto::von).toList(),
                signatur.vorschauBetrieb(), AbwesenheitText.VORSCHLAG_BETRIEB);
    }

    @Transactional
    public BetriebsAbwesenheitDto speichern(BetriebSpeichern eingabe, Authentication authentication) {
        LocalDate heute = AbwesenheitAnzeige.heute(clock);
        AbwesenheitPruefung.pruefe(eingabe == null ? null : eingabe.angaben(), heute);
        String titel = AbwesenheitPruefung.titel(eingabe.titel(), eingabe.allePostfaecher() ? "Firmenurlaub" : "Abwesenheit");
        if (eingabe.allePostfaecher() && !PostfachSichtbarkeitService.istAdmin(authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Firmenurlaub für alle Postfächer stellt ein Admin ein.");
        }
        OutOfOfficeSchedule notiz = eingabe.id() == null ? new OutOfOfficeSchedule() : bearbeitbare(eingabe.id(), authentication);
        List<EmailAbsender> gewaehlt = eingabe.allePostfaecher() ? List.of()
                : gewaehlte(eingabe.postfachIds(), notiz, authentication);
        notiz.setAllePostfaecher(eingabe.allePostfaecher());
        notiz.getPostfaecher().clear();
        notiz.getPostfaecher().addAll(gewaehlt);
        return AbwesenheitAnzeige.betrieb(speicherung.speichern(notiz, eingabe.angaben(), titel), heute);
    }

    @Transactional
    public void loeschen(Long id, Authentication authentication) {
        speicherung.loeschen(bearbeitbare(id, authentication));
    }

    private OutOfOfficeSchedule bearbeitbare(Long id, Authentication authentication) {
        return notizen.findByIdAndBenutzerIsNull(id)
                .filter(n -> PostfachSichtbarkeitService.istAdmin(authentication) || darfBearbeiten(n, authentication))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Abwesenheit gibt es nicht mehr."));
    }

    private boolean darfBearbeiten(OutOfOfficeSchedule notiz, Authentication authentication) {
        if (notiz.isAllePostfaecher() || notiz.getPostfaecher().isEmpty()) {
            return false;
        }
        Set<Long> erlaubt = postfaecher.bearbeitbar(authentication);
        return notiz.getPostfaecher().stream().map(EmailAbsender::getId).allMatch(erlaubt::contains);
    }

    /** Alte Notiz fürs Standard-Konto; an sie kommen nur Admins ({@link #darfBearbeiten}). */
    private static boolean istAltbestandOhnePostfach(OutOfOfficeSchedule notiz) {
        return notiz.getId() != null && !notiz.isAllePostfaecher() && notiz.getPostfaecher().isEmpty();
    }

    /**
     * Neu wählbar sind nur allgemeine Postfächer; was schon an der Notiz hängt, darf bleiben. Ohne Postfach geht es nur bei
     * einer Notiz, die schon ohne gespeichert ist.
     */
    private List<EmailAbsender> gewaehlte(List<Long> ids, OutOfOfficeSchedule notiz, Authentication authentication) {
        Set<Long> gewaehlt = ids == null ? Set.of()
                : ids.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        if (gewaehlt.isEmpty()) {
            if (istAltbestandOhnePostfach(notiz)) {
                return List.of();
            }
            throw new UngueltigeEingabeException("Bitte wähl mindestens ein Postfach aus.");
        }
        Map<Long, EmailAbsender> schonDran = nachId(notiz.getPostfaecher());
        BetriebsPostfaecher.Auswahl auswahl = postfaecher.auswahl(authentication);
        Map<Long, EmailAbsender> allgemeine = nachId(auswahl.allgemeine());
        return gewaehlt.stream().map(id -> {
            EmailAbsender postfach = schonDran.getOrDefault(id, allgemeine.get(id));
            if (postfach == null) {
                throw nichtWaehlbar(id, auswahl, authentication);
            }
            return postfach;
        }).toList();
    }

    private static RuntimeException nichtWaehlbar(Long id, BetriebsPostfaecher.Auswahl auswahl, Authentication authentication) {
        EmailAbsender vergeben = nachId(auswahl.vergeben()).get(id);
        if (vergeben != null && PostfachSichtbarkeitService.istAdmin(authentication)) {
            return new UngueltigeEingabeException("Das Postfach " + vergeben.getEmailAdresse()
                    + " gehört einem Benutzer. Stell die Abwesenheit bitte bei ihm ein.");
        }
        if (vergeben != null || nachId(auswahl.verborgen()).containsKey(id)) {
            return new ResponseStatusException(HttpStatus.FORBIDDEN, "Dieses Postfach darfst du nicht auswählen.");
        }
        return new UngueltigeEingabeException("Ein gewähltes Postfach gibt es nicht mehr oder es verschickt keine "
                + "automatischen Antworten. Bitte wähl neu aus.");
    }

    private static Map<Long, EmailAbsender> nachId(Collection<EmailAbsender> postfaecher) {
        return postfaecher.stream().collect(Collectors.toMap(EmailAbsender::getId, Function.identity()));
    }
}
