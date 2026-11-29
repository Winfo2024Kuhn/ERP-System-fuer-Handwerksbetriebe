package org.example.kalkulationsprogramm.domain;

/**
 * Woher die Zeilen einer BWA stammen: lokal auf dem eigenen Server gelesen, von einer KI
 * gelesen (nur mit ausdrücklicher Zustimmung) oder von Hand eingetragen.
 */
public enum BwaLeseQuelle {
    LOKAL,
    KI,
    HAND
}
