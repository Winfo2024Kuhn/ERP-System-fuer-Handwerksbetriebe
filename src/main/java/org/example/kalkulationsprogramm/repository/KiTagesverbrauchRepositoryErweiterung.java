package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;

/** Atomares Hochzählen des KI-Tageszählers (natives SQL, siehe Impl). */
public interface KiTagesverbrauchRepositoryErweiterung {

    /**
     * Zählt den Aufruf, solange der Stand des Tages unter der Grenze liegt.
     *
     * @return {@code true}, wenn der Aufruf gezählt wurde und die KI gefragt werden darf
     */
    boolean reserviere(String funktion, LocalDate tag, int grenze);
}
