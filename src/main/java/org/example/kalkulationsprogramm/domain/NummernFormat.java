package org.example.kalkulationsprogramm.domain;

/** Woher die Nummer kommt: {@code STANDARD} = mitgeliefertes Verhalten (Aufträge JJJJ/MM/NNNCC, Anfragen ohne eigene Nummer), {@code MUSTER} = eigenes Muster. */
public enum NummernFormat {
    STANDARD, MUSTER
}
