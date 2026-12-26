package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.example.kalkulationsprogramm.service.UrlaubsantragTexte;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Glocke der Admins: worüber sie entscheiden müssen – Anfragen zum Zurückziehen (zuerst) und offene Anträge. Beide kommen
 * aus dem Stand der Datenbank und verschwinden deshalb bei allen Admins, sobald einer entschieden hat.
 */
@Component
@RequiredArgsConstructor
public class UrlaubsantraegeBenachrichtigungen {

    static final String TYP = "URLAUBSANTRAEGE";
    static final String OFFEN = "URLAUBSANTRAG";
    static final String RUECKZUG = "URLAUBSANTRAG_RUECKZUG";
    private static final int ANZEIGE_LIMIT = 5;
    private static final int HOECHSTENS = 100;

    private final UrlaubsantragRepository antraege;

    BenachrichtigungService.Quelle<Urlaubsantrag> urlaubsantraege() {
        Page<Urlaubsantrag> rueckzuege = antraege.findRueckzuege(PageRequest.of(0, HOECHSTENS));
        Page<Urlaubsantrag> offene = antraege.findByStatus(Urlaubsantrag.Status.OFFEN,
                PageRequest.of(0, HOECHSTENS, Sort.by("vonDatum", "id")));
        List<Urlaubsantrag> zuEntscheiden = Stream.concat(rueckzuege.stream(), offene.stream()).toList();
        return BenachrichtigungService.Quelle.von(TYP, "Offene Anträge", "Plane", "/urlaubsantraege", zuEntscheiden,
                UrlaubsantraegeBenachrichtigungen::schluessel,
                a -> a.getRueckzugBeantragtAm() != null ? rueckzug(a) : offen(a), ANZEIGE_LIMIT)
                .mitNichtGeladenen(rueckzuege.getTotalElements() + offene.getTotalElements() - zuEntscheiden.size());
    }

    /** Mit Zeitpunkt: Fragt jemand nach einer Ablehnung erneut an, ist das eine neue Meldung. */
    private static String schluessel(Urlaubsantrag a) {
        return a.getRueckzugBeantragtAm() != null ? RUECKZUG + ":" + a.getId() + ":" + a.getRueckzugBeantragtAm() : OFFEN + ":" + a.getId();
    }

    private static BenachrichtigungEintragDto rueckzug(Urlaubsantrag a) {
        return new BenachrichtigungEintragDto(schluessel(a), RUECKZUG,
                name(a) + " möchte " + UrlaubsantragTexte.was(a.getTyp()) + " zurückziehen", UrlaubsantragTexte.zeitraum(a),
                a.getRueckzugBeantragtAm().toString(), "/urlaubsantraege?ansicht=genehmigen&antragId=" + a.getId());
    }

    private static BenachrichtigungEintragDto offen(Urlaubsantrag a) {
        return new BenachrichtigungEintragDto(schluessel(a), OFFEN, name(a) + " " + UrlaubsantragTexte.beantragt(a.getTyp()),
                UrlaubsantragTexte.zeitraum(a), a.getVonDatum().toString(), "/urlaubsantraege?status=OFFEN&antragId=" + a.getId());
    }

    private static String name(Urlaubsantrag a) {
        return a.getMitarbeiter() == null ? "Unbekannt" : a.getMitarbeiter().getVorname() + " " + a.getMitarbeiter().getNachname();
    }
}
