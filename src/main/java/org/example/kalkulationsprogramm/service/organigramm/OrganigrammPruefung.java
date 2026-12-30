package org.example.kalkulationsprogramm.service.organigramm;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBekannt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Art;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Stil;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Punkt;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Prüft ein Blatt aus dem Browser gegen alle Grenzen aus {@code docs/organigramm-api.md} und gibt es bereinigt zurück:
 * leere Texte als {@code null}, Maße auf zwei Nachkommastellen, fehlende Schalter ergänzt, IDs entfernt, die nicht zur
 * Art der Karte gehören. Ob es Personen, Abteilungen und Positionen gibt, prüft {@link OrganigrammStammdaten}. Rein.
 */
public final class OrganigrammPruefung {

    static final int MAX_KARTEN = 500;
    static final int MAX_LINIEN = 1000;
    static final int MAX_TEXT = 100;
    static final int MAX_BEKANNT = 5000;
    private static final int MIN_PUNKTE = 2;
    private static final int MAX_PUNKTE = 40;
    private static final double MIN_SCHRIFT = 4;
    private static final double MAX_SCHRIFT = 60;
    /** Rundung aus dem Browser darf eine Karte am Blattrand nicht ungültig machen. */
    private static final double TOLERANZ_MM = 0.05;
    /** Linien dürfen um Karten am Rand herumlaufen und dabei etwas über das Blatt hinausgehen. */
    private static final double LINIE_UEBER_RAND_MM = 100;
    private static final String STANDARD_TITEL = "Organigramm";
    private static final Pattern KENNUNG = Pattern.compile("[A-Za-z0-9_-]{1,64}+");

    private OrganigrammPruefung() {
    }

    /** Nur die Länge zählt; unbekannte IDs darin sind erlaubt und fallen beim Merken weg. */
    static void pruefeBekannt(OrganigrammBekannt bekannt) {
        wenn(bekannt != null && (zuLang(bekannt.mitarbeiterIds()) || zuLang(bekannt.abteilungIds())),
                "Die Angaben sind ungültig. Bitte lade die Seite neu.");
    }

    private static boolean zuLang(List<Long> ids) {
        return ids != null && ids.size() > MAX_BEKANNT;
    }

    /** @throws UngueltigeEingabeException mit einem Satz für den Nutzer, wenn etwas nicht passt */
    public static OrganigrammInhalt pruefe(OrganigrammInhalt roh) {
        wenn(roh == null, "Das Blatt fehlt. Lade die Seite bitte neu.");
        wenn(roh.format() == null, "Bitte wähle eine Blattgröße von A4 bis A1.");
        wenn(roh.ausrichtung() == null, "Bitte wähle, ob das Blatt quer oder hoch liegt.");
        wenn(!zwischen(roh.schriftPt(), MIN_SCHRIFT, MAX_SCHRIFT), "Die Schrift muss zwischen 4 und 60 Punkt groß sein.");
        wenn(roh.karten() == null, "Die Karten fehlen. Lade die Seite bitte neu.");
        wenn(roh.verbindungen() == null, "Die Linien fehlen. Lade die Seite bitte neu.");
        wenn(roh.karten().size() > MAX_KARTEN, "Auf ein Blatt passen höchstens " + MAX_KARTEN + " Karten.");
        wenn(roh.verbindungen().size() > MAX_LINIEN, "Auf ein Blatt passen höchstens " + MAX_LINIEN + " Linien.");
        String titel = text(roh.titel(), "Der Titel");
        Set<String> kartenIds = new HashSet<>();
        List<OrganigrammKarte> karten = new ArrayList<>(roh.karten().size());
        for (OrganigrammKarte karte : roh.karten()) {
            karten.add(karte(karte, roh.format(), roh.ausrichtung(), kartenIds));
        }
        Set<String> linienIds = new HashSet<>();
        List<OrganigrammVerbindung> linien = new ArrayList<>(roh.verbindungen().size());
        for (OrganigrammVerbindung linie : roh.verbindungen()) {
            linien.add(linie(linie, roh.format(), roh.ausrichtung(), kartenIds, linienIds));
        }
        return new OrganigrammInhalt(roh.format(), roh.ausrichtung(), titel == null ? STANDARD_TITEL : titel,
                gerundet(roh.schriftPt()), karten, linien);
    }

    private static OrganigrammKarte karte(OrganigrammKarte k, OrganigrammFormat format, OrganigrammAusrichtung lage,
            Set<String> ids) {
        wenn(k == null, "Eine Karte ist leer. Lade die Seite bitte neu.");
        kennung(k.id(), ids);
        String titel = text(k.titel(), "Der Name auf einer Karte");
        String rolle = text(k.rolle(), "Die Position auf einer Karte");
        pflichtangaben(k, titel, rolle);
        wenn(!zwischen(k.breite(), 5, 400) || !zwischen(k.hoehe(), 3, 200),
                "Eine Karte ist zu klein oder zu groß. Erlaubt sind 5 bis 400 mm in der Breite und 3 bis 200 mm in der Höhe.");
        wenn(!zwischen(k.x(), -TOLERANZ_MM, format.breite(lage) - k.breite() + TOLERANZ_MM)
                || !zwischen(k.y(), -TOLERANZ_MM, format.hoehe(lage) - k.hoehe() + TOLERANZ_MM),
                "Eine Karte liegt nicht ganz auf dem Blatt. Schieb sie bitte zurück aufs Blatt.");
        boolean person = k.art() == Art.MITARBEITER;
        return new OrganigrammKarte(k.id(), k.art(), person ? k.mitarbeiterId() : null,
                k.art() == Art.ABTEILUNG ? k.abteilungId() : null,
                person || k.art() == Art.POSITION ? k.positionId() : null, titel, rolle, gerundet(k.x()), gerundet(k.y()),
                gerundet(k.breite()), gerundet(k.hoehe()), Boolean.TRUE.equals(k.gesperrt()),
                k.stil() == null ? Stil.SCHLICHT : k.stil());
    }

    private static void pflichtangaben(OrganigrammKarte k, String titel, String rolle) {
        wenn(k.art() == null, "Bei einer Karte fehlt die Art. Lade die Seite bitte neu.");
        switch (k.art()) {
            case MITARBEITER -> wenn(k.mitarbeiterId() == null, "Bei einer Karte fehlt der Mitarbeiter.");
            case ABTEILUNG -> wenn(k.abteilungId() == null, "Bei einer Karte fehlt die Abteilung.");
            case POSITION -> wenn(k.positionId() == null && rolle == null, "Bei einer offenen Stelle fehlt die Position.");
            case FREI -> wenn(titel == null, "Eine freie Karte braucht einen Text.");
        }
    }

    private static OrganigrammVerbindung linie(OrganigrammVerbindung v, OrganigrammFormat format,
            OrganigrammAusrichtung lage, Set<String> kartenIds, Set<String> ids) {
        wenn(v == null, "Eine Linie ist leer. Lade die Seite bitte neu.");
        kennung(v.id(), ids);
        wenn(v.von() == null || v.nach() == null || !kartenIds.contains(v.von()) || !kartenIds.contains(v.nach()),
                "Eine Linie hängt an einer Karte, die es nicht mehr gibt.");
        wenn(v.von().equals(v.nach()), "Eine Linie kann eine Karte nicht mit sich selbst verbinden.");
        wenn(v.vonSeite() == null || v.nachSeite() == null || v.linie() == null || v.punkte() == null
                || v.punkte().size() < MIN_PUNKTE || v.punkte().size() > MAX_PUNKTE,
                "Eine Linie ist unvollständig. Zieh sie bitte neu.");
        List<Punkt> punkte = new ArrayList<>(v.punkte().size());
        for (Punkt p : v.punkte()) {
            wenn(p == null || !aufDemBlatt(p.x(), format.breite(lage)) || !aufDemBlatt(p.y(), format.hoehe(lage)),
                    "Eine Linie läuft zu weit über das Blatt hinaus. Zieh sie bitte neu.");
            punkte.add(new Punkt(gerundet(p.x()), gerundet(p.y())));
        }
        return new OrganigrammVerbindung(v.id(), v.von(), v.nach(), v.vonSeite(), v.nachSeite(), v.linie(), punkte);
    }

    private static void kennung(String id, Set<String> vergeben) {
        wenn(id == null || !KENNUNG.matcher(id).matches(),
                "Eine Karte oder Linie hat eine ungültige Kennung. Lade die Seite bitte neu.");
        wenn(!vergeben.add(id), "Eine Karte oder Linie ist doppelt vorhanden. Lade die Seite bitte neu.");
    }

    private static String text(String wert, String was) {
        if (wert == null || wert.isBlank()) {
            return null;
        }
        String sauber = wert.strip();
        wenn(sauber.length() > MAX_TEXT, was + " ist zu lang, höchstens " + MAX_TEXT + " Zeichen.");
        return sauber;
    }

    private static boolean aufDemBlatt(Double wert, int laenge) {
        return zwischen(wert, -LINIE_UEBER_RAND_MM, laenge + LINIE_UEBER_RAND_MM);
    }

    /** {@code false} auch bei {@code null}, NaN und Unendlich. */
    private static boolean zwischen(Double wert, double von, double bis) {
        return wert != null && wert >= von && wert <= bis;
    }

    private static double gerundet(double wert) {
        // + 0.0 macht aus -0.0 eine normale 0
        return Math.round(wert * 100) / 100d + 0.0;
    }

    private static void wenn(boolean falsch, String meldung) {
        if (falsch) {
            throw new UngueltigeEingabeException(meldung);
        }
    }
}
