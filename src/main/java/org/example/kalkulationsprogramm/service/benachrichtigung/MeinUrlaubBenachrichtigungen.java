package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.RueckzugErgebnis;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.example.kalkulationsprogramm.service.AngemeldetesProfil;
import org.example.kalkulationsprogramm.service.UrlaubsantragTexte;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitVorschlag;
import org.example.kalkulationsprogramm.service.abwesenheit.EigeneAbwesenheitGespeichert;
import org.springframework.data.domain.Limit;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * Glocke „Meine Anträge“: Was aus den eigenen Anträgen geworden ist. Zu genehmigtem Urlaub schlägt sie die Abwesenheit fürs
 * Postfach vor ({@link AbwesenheitVorschlag}); gespeichert wird nur vom Benutzer selbst.
 *
 * <p>Je Antrag kommt nur eine Meldung: der Vorschlag oder die Entscheidung; eine Ablehnung des Zurückziehens geht dem Vorschlag vor. Hat der Benutzer den Vorschlag weggeklickt oder
 * die Abwesenheit eingestellt, weiß er von der Genehmigung schon. Das Gelesen-Merkmal der Handy-App bleibt unberührt.</p>
 */
@Component
@RequiredArgsConstructor
public class MeinUrlaubBenachrichtigungen {

    static final String TYP = "MEIN_URLAUB";
    static final String VORSCHLAG = "ABWESENHEIT_VORSCHLAG";
    private static final String ENTSCHEIDUNG = "MEIN_URLAUB_ENTSCHEIDUNG";
    private static final String LINK = "/urlaubsantraege?ansicht=meine";
    private static final String LINK_ABWESENHEIT = "/email-einstellungen?reiter=abwesenheit";
    private static final int ENTSCHEIDUNG_TAGE = 30;
    private static final int ANZEIGE_LIMIT = 5;
    private static final int HOECHSTENS = 100;

    private final AngemeldetesProfil angemeldet;
    private final FrontendUserProfileRepository profile;
    private final UrlaubsantragRepository antraege;
    private final AbwesenheitVorschlag vorschlag;
    private final BenachrichtigungErledigtService erledigtService;
    private final Clock clock;

    /** @return {@code null}, wenn dem Angemeldeten kein Mitarbeiter zugeordnet ist */
    BenachrichtigungService.Quelle<BenachrichtigungEintragDto> meinUrlaub(Authentication authentication) {
        FrontendUserProfile ich = angemeldet.finde(authentication).orElse(null);
        if (ich == null || ich.getMitarbeiter() == null) {
            return null;
        }
        LocalDate heute = LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE));
        LocalDateTime grenze = heute.minusDays(ENTSCHEIDUNG_TAGE).atStartOfDay();
        List<Urlaubsantrag> gefunden = antraege.findFuerGlocke(ich.getMitarbeiter().getId(), heute, grenze, Limit.of(HOECHSTENS));
        Set<Long> vorgeschlagen = vorschlag.antragIds(ich, gefunden);
        Set<String> erledigt = gefunden.isEmpty() ? Set.of() : erledigtService.erledigteSchluessel(ich.getId());
        Set<Long> notizAn = vorschlag.mitEingeschalteterNotiz(ich,
                gefunden.stream().filter(a -> a.getRueckzugErgebnis() == RueckzugErgebnis.GENEHMIGT).toList());
        List<BenachrichtigungEintragDto> eintraege = gefunden.stream()
                .map(a -> {
                    BenachrichtigungEintragDto entscheidung = entscheidung(a, grenze, erledigt, notizAn.contains(a.getId()));
                    boolean rueckzugAbgelehnt = entscheidung != null && a.getRueckzugErgebnis() == RueckzugErgebnis.ABGELEHNT
                            && !erledigt.contains(entscheidung.id());
                    return vorgeschlagen.contains(a.getId()) && !rueckzugAbgelehnt ? vorschlag(a) : entscheidung;
                })
                .filter(Objects::nonNull).toList();
        return BenachrichtigungService.Quelle.von(TYP, "Meine Anträge", "Plane", LINK, eintraege,
                BenachrichtigungEintragDto::id, e -> e, ANZEIGE_LIMIT);
    }

    /**
     * Hat der Benutzer seine Abwesenheit gerade selbst eingestellt, verschwindet der Vorschlag von allein. Ohne das hier käme
     * dafür die Entscheidung „ist genehmigt“ als scheinbar neue Meldung nach.
     */
    @TransactionalEventListener
    void abwesenheitGespeichert(EigeneAbwesenheitGespeichert ereignis) {
        Long mitarbeiterId = profile.findById(ereignis.profilId()).map(FrontendUserProfile::getMitarbeiter)
                .map(m -> m.getId()).orElse(null);
        if (mitarbeiterId == null) {
            return;
        }
        erledigtService.merken(ereignis.profilId(), antraege.findOverlapping(mitarbeiterId, ereignis.von(), ereignis.bis()).stream()
                .filter(a -> a.getTyp() == Urlaubsantrag.Typ.URLAUB && a.getStatus() == Urlaubsantrag.Status.GENEHMIGT)
                .map(a -> schluessel(a, a.getStatus().name())).toList());
    }

    private static BenachrichtigungEintragDto vorschlag(Urlaubsantrag a) {
        return new BenachrichtigungEintragDto(VORSCHLAG + ":" + a.getId(), VORSCHLAG, "Dein Urlaub ist genehmigt",
                UrlaubsantragTexte.zeitraum(a) + ". Abwesenheit einstellen?", zeitpunkt(a),
                LINK_ABWESENHEIT + "&von=" + a.getVonDatum() + "&bis=" + a.getBisDatum());
    }

    /**
     * Leer ohne Entscheidungsdatum (Geschäftsführer, selbst zurückgezogen), nach 30 Tagen, nach einem weggeklickten Vorschlag
     * und solange das Zurückziehen beantragt ist.
     */
    private static BenachrichtigungEintragDto entscheidung(Urlaubsantrag a, LocalDateTime grenze, Set<String> erledigt, boolean notizAn) {
        if (a.getEntschiedenAm() == null || a.getEntschiedenAm().isBefore(grenze) || a.getRueckzugBeantragtAm() != null) {
            return null;
        }
        String antrag = UrlaubsantragTexte.antragMitArtikel(a.getTyp());
        if (a.getRueckzugErgebnis() == RueckzugErgebnis.ABGELEHNT) {
            // Mit Zeitpunkt: Eine zweite Ablehnung ist eine neue Meldung.
            return meldung(schluessel(a, "RUECKZUG_ABGELEHNT:" + a.getEntschiedenAm()), a,
                    "Zurückziehen abgelehnt, " + StringUtils.uncapitalize(antrag) + " bleibt bestehen");
        }
        if (a.getRueckzugErgebnis() == RueckzugErgebnis.GENEHMIGT) {
            String schluessel = schluessel(a, "ZURUECKGEZOGEN");
            String titel = antrag + " wurde zurückgezogen";
            return notizAn ? new BenachrichtigungEintragDto(schluessel, ENTSCHEIDUNG, titel,
                    "Deine Abwesenheitsnotiz ist noch eingeschaltet. Bitte prüfen.", zeitpunkt(a), LINK_ABWESENHEIT)
                    : meldung(schluessel, a, titel);
        }
        boolean schonBekannt = a.getStatus() == Urlaubsantrag.Status.GENEHMIGT && erledigt.contains(VORSCHLAG + ":" + a.getId());
        String ergebnis = switch (a.getStatus()) {
            case GENEHMIGT -> " ist genehmigt";
            case ABGELEHNT -> " wurde abgelehnt";
            case STORNIERT -> " wurde vom Büro storniert";
            case OFFEN -> null;
        };
        return ergebnis == null || schonBekannt ? null : meldung(schluessel(a, a.getStatus().name()), a, antrag + ergebnis);
    }

    private static BenachrichtigungEintragDto meldung(String schluessel, Urlaubsantrag a, String titel) {
        return new BenachrichtigungEintragDto(schluessel, ENTSCHEIDUNG, titel, UrlaubsantragTexte.zeitraum(a), zeitpunkt(a), LINK);
    }

    private static String schluessel(Urlaubsantrag a, String entscheidung) {
        return ENTSCHEIDUNG + ":" + a.getId() + ":" + entscheidung;
    }

    private static String zeitpunkt(Urlaubsantrag a) {
        return a.getEntschiedenAm() == null ? "" : a.getEntschiedenAm().toString();
    }
}
