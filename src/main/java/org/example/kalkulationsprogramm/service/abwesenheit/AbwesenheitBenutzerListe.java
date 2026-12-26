package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitBenutzerDto;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository.Zeitraum;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/** Übersicht für Admins: alle aktiven Benutzer mit Postfach und ihrer laufenden oder nächsten Abwesenheit. */
@Service
@RequiredArgsConstructor
public class AbwesenheitBenutzerListe {

    private final FrontendUserProfileRepository profile;
    private final OutOfOfficeScheduleRepository notizen;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Seite<AbwesenheitBenutzerDto> seite(int seite, int groesse, String suche) {
        Pageable anfrage = SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, Sort.unsorted());
        Page<Long> ids = StringUtils.hasText(suche)
                ? profile.findAktiveIdsNachNameUndSuche(LikeMuster.enthaelt(suche.strip()), anfrage)
                : profile.findAktiveIdsNachName(anfrage);
        LocalDate heute = AbwesenheitAnzeige.heute(clock);
        Map<Long, FrontendUserProfile> benutzer = ids.isEmpty() ? Map.of()
                : profile.findAktiveFuerSignatur(ids.getContent()).stream()
                        .collect(Collectors.toMap(FrontendUserProfile::getId, Function.identity()));
        List<Zeitraum> zeitraeume = ids.isEmpty() ? List.of() : notizen.findAktiveZeitraeume(ids.getContent(), heute);
        // Nach Beginn sortiert und ohne Überschneidung: Die erste ist die laufende, sonst die nächste.
        Map<Long, Zeitraum> naechste = zeitraeume.stream()
                .collect(Collectors.toMap(Zeitraum::benutzerId, Function.identity(), (erste, spaetere) -> erste));
        return Seite.aus(ids, id -> zeile(benutzer.get(id), naechste.get(id), heute));
    }

    private static AbwesenheitBenutzerDto zeile(FrontendUserProfile benutzer, Zeitraum naechste, LocalDate heute) {
        EmailAbsender postfach = benutzer.getEmailAbsender();
        return new AbwesenheitBenutzerDto(benutzer.getId(), benutzer.getDisplayName(),
                postfach == null ? null : postfach.getEmailAdresse(), AbwesenheitPostfach.hinweis(postfach),
                naechste == null ? null : AbwesenheitAnzeige.zeitraum(naechste.von(), naechste.bis(), heute));
    }
}
