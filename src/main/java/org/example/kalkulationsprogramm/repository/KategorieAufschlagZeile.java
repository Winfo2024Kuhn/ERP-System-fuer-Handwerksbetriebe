package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

/** Nur das, was das Fenster „Aufschläge“ von einer Kategorie braucht; {@code oberkategorieId} leer = Hauptordner, {@code prozent} leer = kein eigener Aufschlag. */
public record KategorieAufschlagZeile(Integer id, Integer oberkategorieId, String beschreibung, BigDecimal prozent) {
}
