package org.example.kalkulationsprogramm.service.abwesenheit;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AngemeldetesProfil;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeit;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Für welche Postfächer jemand eine Abwesenheit des Betriebs einstellen darf: allgemeine (kein eigenes eines Benutzers,
 * z. B. info@), die automatisch antworten und die er im E-Mail-Center sieht. Admins sehen alle.
 */
@Component
@RequiredArgsConstructor
class BetriebsPostfaecher {

    private final EmailAbsenderRepository postfaecher;
    private final FrontendUserProfileRepository profile;
    private final PostfachSichtbarkeitService sichtbarkeitService;
    private final AngemeldetesProfil angemeldet;

    /**
     * @param allgemeine zur Auswahl
     * @param vergeben   antworten auch, gehören aber einem Benutzer; dessen Abwesenheit steht bei ihm
     * @param verborgen  allgemeine, die der Angemeldete nicht sieht
     */
    record Auswahl(List<EmailAbsender> allgemeine, List<EmailAbsender> vergeben, List<EmailAbsender> verborgen) {
    }

    Auswahl auswahl(Authentication authentication) {
        List<EmailAbsender> antwortende = postfaecher.findByAktivTrueOrderBySortierungAscIdAsc().stream()
                .filter(AbwesenheitPostfach::antwortetAutomatisch).toList();
        Set<Long> mitBesitzer = Set.copyOf(profile.findEmailAbsenderIdsMitBesitzer());
        PostfachSichtbarkeit sichtbarkeit = PostfachSichtbarkeitService.istAdmin(authentication) ? PostfachSichtbarkeit.ALLES
                : sichtbarkeitService.fuer(authentication);
        List<EmailAbsender> allgemeine = antwortende.stream().filter(p -> !mitBesitzer.contains(p.getId())).toList();
        return new Auswahl(allgemeine.stream().filter(sichtbarkeit::siehtPostfach).toList(),
                antwortende.stream().filter(p -> mitBesitzer.contains(p.getId())).toList(),
                allgemeine.stream().filter(p -> !sichtbarkeit.siehtPostfach(p)).toList());
    }

    /**
     * Postfächer, deren Notizen ein Benutzer ohne Admin-Recht bearbeiten darf: die zur Auswahl und sein eigenes. Das
     * eigene kommt nur noch in alten gemischten Notizen vor (max@ + info@).
     */
    Set<Long> bearbeitbar(Authentication authentication) {
        Set<Long> ids = new HashSet<>();
        auswahl(authentication).allgemeine().forEach(p -> ids.add(p.getId()));
        angemeldet.finde(authentication).map(FrontendUserProfile::getEmailAbsender)
                .filter(AbwesenheitPostfach::antwortetAutomatisch).ifPresent(p -> ids.add(p.getId()));
        return ids;
    }
}
