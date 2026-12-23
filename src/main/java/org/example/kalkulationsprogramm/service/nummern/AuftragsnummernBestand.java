package org.example.kalkulationsprogramm.service.nummern;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Liest aus vorhandenen Auftragsnummern im mitgelieferten Schema {@code JJJJ/MM/NNNCC}, welche Zahl ein
 * Kunde im Jahr hat (NNN) und wie weit seine Aufträge gezählt sind (CC). Quelle für die mitgelieferte
 * Vergabe und für den Wechsel auf ein eigenes Muster mit {KJ} mitten im Jahr.
 */
@Component
@RequiredArgsConstructor
class AuftragsnummernBestand {

    /** @param kundenzahl NNN aus der höchsten Nummer des Kunden, {@code hoechsterAuftrag} höchstes CC */
    record Stand(int kundenzahl, int hoechsterAuftrag) {
    }

    private final ProjektRepository projektRepository;

    /** Hat der Kunde in diesem Jahr überhaupt eine Auftragsnummer, egal in welchem Format? */
    List<String> nummernDesKunden(long kundeId, int jahr) {
        return projektRepository.findAuftragsnummernByKundeAndYearPrefix(kundeId, jahr + "/");
    }

    /**
     * Die Kundenzahl stammt aus der höchsten Nummer des Kunden (Liste kommt absteigend sortiert). Weichen
     * mehrere Nummern eines Kunden darin voneinander ab – etwa weil eine Nummer von Hand vergeben wurde –
     * gewinnt so immer dieselbe. Das höchste CC wird über alle Nummern gesucht, damit auch dann keine
     * Nummer doppelt vergeben wird.
     */
    static Optional<Stand> stand(List<String> nummernDesKunden) {
        Integer kundenzahl = null;
        int hoechster = -1;
        for (String nummer : nummernDesKunden) {
            int[] teile = zerlege(nummer);
            if (teile == null) {
                continue;
            }
            if (kundenzahl == null) {
                kundenzahl = teile[0];
            }
            hoechster = Math.max(hoechster, teile[1]);
        }
        return kundenzahl == null ? Optional.empty() : Optional.of(new Stand(kundenzahl, hoechster));
    }

    /**
     * Höchste Kundenzahl des Jahres, 0 ohne Aufträge. Nummern aus der alten, rein fortlaufenden Logik
     * („2026/01/00007“) zählen als Kunde 000, Auftrag 07. Das ist bewusst akzeptiert: Neue Kunden beginnen
     * trotzdem bei 001, und alte Nummern werden nie umgeschrieben (GoBD).
     */
    int hoechsteKundenzahl(int jahr) {
        int hoechste = 0;
        for (String nummer : projektRepository.findAuftragsnummernByYearPrefix(jahr + "/")) {
            int[] teile = zerlege(nummer);
            if (teile != null) {
                hoechste = Math.max(hoechste, teile[0]);
            }
        }
        return hoechste;
    }

    /** {@code {NNN, CC}} oder {@code null}, wenn hinter „JJJJ/…/“ keine fünf Ziffern stehen. */
    private static int[] zerlege(String nummer) {
        if (nummer == null) {
            return null;
        }
        int erster = nummer.indexOf('/');
        int zweiter = nummer.indexOf('/', erster + 1);
        if (erster < 0 || zweiter < 0) {
            return null;
        }
        String zahl = nummer.substring(zweiter + 1);
        if (zahl.length() != 5 || !zahl.chars().allMatch(z -> z >= '0' && z <= '9')) {
            return null;
        }
        int wert = Integer.parseInt(zahl);
        return new int[] { wert / 100, wert % 100 };
    }
}
