package org.example.kalkulationsprogramm.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Standard-Antwort für jede seitenweise Liste im ERP. Neue Listen-Endpunkte
 * liefern nur diesen Typ (nie Springs rohes {@link Page}-JSON und keine eigene
 * *SeiteDto) und nehmen die Parameter {@code seite} (ab 0) und {@code groesse}
 * entgegen, begrenzt über {@link org.example.kalkulationsprogramm.util.SeitenAnfrage}.
 *
 * @param eintraege     Einträge dieser Seite
 * @param gesamt        Anzahl aller Treffer über alle Seiten
 * @param seite         Nummer dieser Seite, ab 0
 * @param seitenGroesse tatsächlich verwendete Seitengröße (nach der Obergrenze)
 */
public record Seite<T>(List<T> eintraege, long gesamt, int seite, int seitenGroesse) {

    /** Wandelt eine Spring-{@link Page} um; {@code umwandeln} macht aus jeder Zeile das Antwort-DTO. */
    public static <E, T> Seite<T> aus(Page<E> page, Function<? super E, ? extends T> umwandeln) {
        List<T> eintraege = page.getContent().stream().<T>map(umwandeln).toList();
        return new Seite<>(eintraege, page.getTotalElements(), page.getNumber(), page.getSize());
    }
}
