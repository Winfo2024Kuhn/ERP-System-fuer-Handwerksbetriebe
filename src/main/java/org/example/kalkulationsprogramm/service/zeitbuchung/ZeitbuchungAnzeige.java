package org.example.kalkulationsprogramm.service.zeitbuchung;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.util.ProjektKennzeichen;

/**
 * Eine Zeitbuchung so, wie sie die Zeitverwaltung im PC-Frontend anzeigt (Buchungsliste,
 * Kalender, Projekt-Auswertung): Projekt (Bauvorhaben, dazu Auftragsnummer und Kunde über
 * {@link ProjektKennzeichen}; ohne Projekt beide {@code null}), Arbeitsgang, Produktkategorie mit Pfad, Mitarbeiter,
 * Uhrzeiten (HH:mm und vollständig), Dauer und Typ. Rein, ohne Spring.
 * Gemeinsam genutzt von {@code ZeitbuchungController}, {@code ProjektZeitauswertungController}
 * und {@link org.example.kalkulationsprogramm.service.kalender.KalenderTage} (Issue #451).
 */
public final class ZeitbuchungAnzeige {

    private ZeitbuchungAnzeige() {
    }

    public static Map<String, Object> alsMap(Zeitbuchung b) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", b.getId());

        // Projekt kann für PAUSE-Buchungen null sein
        if (b.getProjekt() != null) {
            map.put("projektId", b.getProjekt().getId());
            map.put("projektName", b.getProjekt().getBauvorhaben());
        } else {
            map.put("projektId", null);
            map.put("projektName", b.getTyp() == BuchungsTyp.PAUSE ? "Pause" : null);
        }
        map.put("projektAuftragsnummer", ProjektKennzeichen.auftragsnummer(b.getProjekt()));
        map.put("projektKunde", ProjektKennzeichen.kunde(b.getProjekt()));

        boolean ueberStundensatz = b.getArbeitsgangStundensatz() != null
                && b.getArbeitsgangStundensatz().getArbeitsgang() != null;
        map.put("arbeitsgangId", ueberStundensatz
                ? b.getArbeitsgangStundensatz().getArbeitsgang().getId()
                : (b.getArbeitsgang() != null ? b.getArbeitsgang().getId() : null));
        map.put("arbeitsgangName", ueberStundensatz
                ? b.getArbeitsgangStundensatz().getArbeitsgang().getBeschreibung()
                : (b.getArbeitsgang() != null ? b.getArbeitsgang().getBeschreibung() : null));

        if (b.getProjektProduktkategorie() != null && b.getProjektProduktkategorie().getProduktkategorie() != null) {
            Produktkategorie kat = b.getProjektProduktkategorie().getProduktkategorie();
            map.put("produktkategorieId", kat.getId());
            map.put("produktkategorieName", kat.getBezeichnung());
            map.put("produktkategoriePfad", kategoriePfad(kat));
        } else {
            map.put("produktkategorieId", null);
            map.put("produktkategorieName", null);
            map.put("produktkategoriePfad", null);
        }

        if (b.getMitarbeiter() != null) {
            map.put("mitarbeiterName", b.getMitarbeiter().getVorname() + " " + b.getMitarbeiter().getNachname());
            map.put("qualifikationName", b.getMitarbeiter().getQualifikation() != null
                    ? b.getMitarbeiter().getQualifikation().getBezeichnung() : null);
        } else {
            map.put("mitarbeiterName", "Unbekannt");
            map.put("qualifikationName", null);
        }

        // Uhrzeit (HH:mm) für die time-Felder im Frontend, dazu der volle Zeitpunkt
        map.put("startZeit",
                b.getStartZeit() != null ? b.getStartZeit().toLocalTime().toString().substring(0, 5) : null);
        map.put("endeZeit", b.getEndeZeit() != null ? b.getEndeZeit().toLocalTime().toString().substring(0, 5) : null);
        map.put("startDateTime", b.getStartZeit() != null ? b.getStartZeit().toString() : null);
        map.put("endeDateTime", b.getEndeZeit() != null ? b.getEndeZeit().toString() : null);
        map.put("notiz", b.getNotiz());

        if (b.getStartZeit() != null && b.getEndeZeit() != null) {
            long minuten = Duration.between(b.getStartZeit(), b.getEndeZeit()).toMinutes();
            map.put("dauerMinuten", minuten);
            map.put("dauerFormatiert", "%d:%02d".formatted(minuten / 60, minuten % 60));
        } else {
            map.put("dauerMinuten", null);
            map.put("dauerFormatiert", null);
        }

        map.put("typ", b.getTyp() != null ? b.getTyp().name() : "ARBEIT");
        return map;
    }

    private static String kategoriePfad(Produktkategorie kategorie) {
        Deque<String> teile = new ArrayDeque<>();
        for (Produktkategorie aktuell = kategorie; aktuell != null; aktuell = aktuell.getUebergeordneteKategorie()) {
            teile.addFirst(aktuell.getBezeichnung());
        }
        return String.join("/", teile);
    }
}
