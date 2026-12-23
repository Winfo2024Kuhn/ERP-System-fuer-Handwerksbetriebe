package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernZaehler;

/** Anlegen und Sperren eines Zählers in einem Schritt (natives SQL, siehe Impl). */
public interface NummernZaehlerErweiterung {

    /**
     * Liefert den gesperrten Zähler mit dem aktuellen Stand der Datenbank und legt ihn vorher an, falls es
     * ihn für diesen Zeitraum oder Kunden noch nicht gibt. Wer als Zweiter kommt, wartet, bis die
     * Transaktion des Ersten fertig ist. Braucht eine offene Transaktion.
     */
    NummernZaehler sperreOderLegeAn(NummernBereich bereich, String zeitraum, long kundeId, long ersteZahl);
}
