package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammAenderungen;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammAenderungen.Unbesetzt;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammService;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammService.SeitDemSpeichern;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Glocke der Admins „Organigramm prüfen“: was sich in den Stammdaten seit dem letzten Speichern des Organigramms getan
 * hat. Die Einträge entstehen bei jedem Abruf neu und verschwinden mit dem nächsten Speichern von selbst.
 *
 * <p>Die Version steht im Schlüssel: Was nach dem nächsten Speichern auffällt, meldet sich sofort, auch wenn eine
 * ältere Meldung weggeklickt war (die erinnert sonst nach 7 Tagen wieder). Bei Ausgeschiedenen steht zusätzlich der
 * Zeitpunkt darin: Kommt jemand zurück und geht wieder, ist das eine neue Meldung.
 */
@Component
@RequiredArgsConstructor
public class OrganigrammBenachrichtigungen {

    static final String TYP = "ORGANIGRAMM";
    private static final String LINK = "/organigramm-editor";
    private static final int ANZEIGE_LIMIT = 5;

    private final OrganigrammService organigramm;

    BenachrichtigungService.Quelle<BenachrichtigungEintragDto> organigramm() {
        List<BenachrichtigungEintragDto> eintraege = organigramm.seitDemSpeichern()
                .map(OrganigrammBenachrichtigungen::eintraege).orElse(List.of());
        return BenachrichtigungService.Quelle.von(TYP, "Organigramm prüfen", "Network", LINK, eintraege,
                BenachrichtigungEintragDto::id, e -> e, ANZEIGE_LIMIT);
    }

    private static List<BenachrichtigungEintragDto> eintraege(SeitDemSpeichern stand) {
        OrganigrammAenderungen a = stand.aenderungen();
        List<BenachrichtigungEintragDto> eintraege = new ArrayList<>();
        Map<Long, Integer> stellen = new HashMap<>();
        for (Unbesetzt u : a.unbesetzt()) {
            // Je Person gezählt: Scheidet noch jemand aus, ändern sich die Schlüssel der anderen nicht
            int stelle = stellen.merge(u.mitarbeiterId(), 1, Integer::sum);
            eintraege.add(eintrag(stand, "P-" + u.mitarbeiterId() + "-" + zeitpunkt(u) + "-" + stelle,
                    (u.rolle() == null ? "Eine Stelle" : u.rolle()) + " ist jetzt unbesetzt",
                    "Auf der Karte steht jetzt „Position offen“", u.seit() == null ? "" : u.seit().toString()));
        }
        a.neueMitarbeiter().forEach(m -> eintraege.add(eintrag(stand, "M-" + m.id(), "Neuer Mitarbeiter: " + m.name(),
                "Steht noch nicht im Organigramm", "")));
        a.neueAbteilungen().forEach(b -> eintraege.add(eintrag(stand, "A-" + b.id(), "Neue Abteilung: " + b.name(),
                "Steht noch nicht im Organigramm", "")));
        a.entfalleneAbteilungen().forEach(b -> eintraege.add(eintrag(stand, "W-" + b.id(),
                "Abteilung im Organigramm gibt es nicht mehr: " + b.name(), "Die Karte steht noch auf dem Blatt", "")));
        return eintraege;
    }

    private static String zeitpunkt(Unbesetzt u) {
        return u.seit() == null ? "weg" : Long.toString(u.seit().toInstant(ZoneOffset.UTC).toEpochMilli());
    }

    private static BenachrichtigungEintragDto eintrag(SeitDemSpeichern stand, String was, String titel, String text,
            String zeitpunkt) {
        return new BenachrichtigungEintragDto(TYP + ":" + stand.version() + "-" + was, TYP, titel, text, zeitpunkt, LINK);
    }
}
