package org.example.kalkulationsprogramm.service.organigramm;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;
import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Art;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Stil;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Linie;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Punkt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Seite;

/** Dummy-Betrieb für die Tests des Organigramms: Max Mustermann (Werkstattleiter, Werkstatt) und Erika Musterfrau. */
public final class OrganigrammTestdaten {

    public static final long MAX = 12;
    public static final long ERIKA = 13;
    public static final long WERKSTATT = 7;
    public static final long WERKSTATTLEITER = 3;
    public static final long BAULEITER = 4;

    private OrganigrammTestdaten() {
    }

    public static OrganigrammInhalt blatt(List<OrganigrammKarte> karten, List<OrganigrammVerbindung> linien) {
        return new OrganigrammInhalt(OrganigrammFormat.A3, OrganigrammAusrichtung.QUER, "Organigramm", 10d, karten,
                linien);
    }

    public static OrganigrammInhalt blatt(OrganigrammKarte... karten) {
        return blatt(List.of(karten), List.of());
    }

    public static OrganigrammKarte mitarbeiter(String id, long mitarbeiterId) {
        return karte(id, Art.MITARBEITER, mitarbeiterId, null, null, null, null);
    }

    public static OrganigrammKarte abteilung(String id, long abteilungId) {
        return karte(id, Art.ABTEILUNG, null, abteilungId, null, null, null);
    }

    public static OrganigrammKarte frei(String id, String titel) {
        return karte(id, Art.FREI, null, null, null, titel, null);
    }

    public static OrganigrammKarte karte(String id, Art art, Long mitarbeiterId, Long abteilungId, Long positionId,
            String titel, String rolle) {
        return new OrganigrammKarte(id, art, mitarbeiterId, abteilungId, positionId, titel, rolle, 100d, 60d, 52d, 20d,
                false, Stil.SCHLICHT);
    }

    public static OrganigrammKarte bei(OrganigrammKarte k, double x, double y, double breite, double hoehe) {
        return new OrganigrammKarte(k.id(), k.art(), k.mitarbeiterId(), k.abteilungId(), k.positionId(), k.titel(),
                k.rolle(), x, y, breite, hoehe, k.gesperrt(), k.stil());
    }

    public static OrganigrammKarte mitStil(OrganigrammKarte k, Stil stil) {
        return new OrganigrammKarte(k.id(), k.art(), k.mitarbeiterId(), k.abteilungId(), k.positionId(), k.titel(),
                k.rolle(), k.x(), k.y(), k.breite(), k.hoehe(), k.gesperrt(), stil);
    }

    public static OrganigrammVerbindung linie(String id, String von, String nach) {
        return linie(id, von, nach, List.of(new Punkt(126d, 80d), new Punkt(126d, 90d)));
    }

    public static OrganigrammVerbindung linie(String id, String von, String nach, List<Punkt> punkte) {
        return new OrganigrammVerbindung(id, von, nach, Seite.UNTEN, Seite.OBEN, Linie.DURCHGEZOGEN, punkte);
    }

    public static OrganigrammStammdaten.Person max(boolean aktiv) {
        return new OrganigrammStammdaten.Person(MAX, "Max Mustermann", aktiv,
                aktiv ? null : LocalDateTime.of(2026, 12, 30, 9, 0), WERKSTATTLEITER, "Werkstattleiter",
                List.of(new IdName(WERKSTATT, "Werkstatt")), false);
    }

    public static OrganigrammStammdaten.Person erika() {
        return new OrganigrammStammdaten.Person(ERIKA, "Erika Musterfrau", true, null, null, null, List.of(), true);
    }

    public static OrganigrammStammdaten betrieb() {
        return betrieb(max(true), erika());
    }

    public static OrganigrammStammdaten betrieb(OrganigrammStammdaten.Person... personen) {
        return new OrganigrammStammdaten(List.of(personen), List.of(new IdName(WERKSTATT, "Werkstatt")),
                List.of(new IdName(WERKSTATTLEITER, "Werkstattleiter"), new IdName(BAULEITER, "Bauleiter")));
    }

    public static OrganigrammMerker leer() {
        return new OrganigrammMerker(Set.of(), Set.of(), Map.of(), Map.of(), Map.of());
    }
}
