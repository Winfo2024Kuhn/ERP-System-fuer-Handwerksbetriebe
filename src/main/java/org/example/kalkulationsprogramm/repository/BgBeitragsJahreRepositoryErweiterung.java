package org.example.kalkulationsprogramm.repository;

import java.util.List;

/**
 * Jahre der Übersicht „Unfallversicherung“: Jahre mit Lohnabrechnungen mit Bruttolohn über 0, Jahre mit
 * Bescheid, Vorjahr und laufendes Jahr – vereinigt, sortiert und geschnitten in der Datenbank (natives SQL,
 * weil JPQL keine {@code UNION} über mehrere Tabellen kennt).
 */
public interface BgBeitragsJahreRepositoryErweiterung {

    /** Eine Seite Jahre, neueste zuerst. */
    List<Integer> jahreSeite(int vorjahr, int laufendesJahr, int anzahl, int ab);

    /** Anzahl aller Jahre (gleiche Vereinigung wie {@link #jahreSeite}). */
    long anzahlJahre(int vorjahr, int laufendesJahr);
}
