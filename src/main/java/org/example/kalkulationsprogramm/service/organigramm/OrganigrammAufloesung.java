package org.example.kalkulationsprogramm.service.organigramm;

import java.util.Map;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarteAnzeige;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammStammdaten.Person;

/**
 * Setzt die heutigen Namen auf die Karten. Ausgeschiedene und gelöschte Personen werden zur offenen Stelle, ihre Rolle
 * bleibt. Gelöschte Abteilungen und Positionen behalten den zuletzt gespeicherten Namen. Rein.
 */
final class OrganigrammAufloesung {

    private OrganigrammAufloesung() {
    }

    static OrganigrammAnzeige loese(OrganigrammInhalt blatt, OrganigrammStammdaten heute, OrganigrammMerker merker) {
        return new OrganigrammAnzeige(blatt.format(), blatt.ausrichtung(), blatt.titel(), blatt.schriftPt(),
                blatt.karten().stream().map(k -> karte(k, heute, merker)).toList(), blatt.verbindungen());
    }

    private static OrganigrammKarteAnzeige karte(OrganigrammKarte k, OrganigrammStammdaten heute, OrganigrammMerker merker) {
        return switch (k.art()) {
            case MITARBEITER -> person(k, heute, merker);
            case ABTEILUNG -> OrganigrammKarteAnzeige.aus(k,
                    name(k.abteilungId(), heute.abteilungen(), merker.abteilungNamen()), null, null, false,
                    !heute.abteilungen().containsKey(k.abteilungId()));
            case POSITION -> OrganigrammKarteAnzeige.aus(k, null, position(k, heute, merker), null, true,
                    positionFehlt(k, heute));
            case FREI -> OrganigrammKarteAnzeige.aus(k, null, null, null, false, false);
        };
    }

    private static OrganigrammKarteAnzeige person(OrganigrammKarte k, OrganigrammStammdaten heute, OrganigrammMerker merker) {
        Person p = heute.personen().get(k.mitarbeiterId());
        String rolle;
        if (k.positionId() != null) {
            rolle = position(k, heute, merker);
        } else {
            rolle = p != null ? p.positionName() : merker.rollen().get(k.mitarbeiterId());
        }
        boolean offen = p == null || !p.aktiv();
        String abteilungen = p == null || p.abteilungen().isEmpty() ? null
                : p.abteilungen().stream().map(IdName::name).collect(Collectors.joining(", "));
        return OrganigrammKarteAnzeige.aus(k, offen ? null : p.name(), rolle, abteilungen, offen, positionFehlt(k, heute));
    }

    private static String position(OrganigrammKarte k, OrganigrammStammdaten heute, OrganigrammMerker merker) {
        return k.positionId() == null ? null : name(k.positionId(), heute.positionen(), merker.positionNamen());
    }

    private static boolean positionFehlt(OrganigrammKarte k, OrganigrammStammdaten heute) {
        return k.positionId() != null && !heute.positionen().containsKey(k.positionId());
    }

    private static String name(Long id, Map<Long, String> heute, Map<Long, String> gemerkt) {
        String name = heute.get(id);
        return name != null ? name : gemerkt.get(id);
    }
}
