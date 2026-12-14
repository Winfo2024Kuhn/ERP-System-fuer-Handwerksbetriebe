package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ein Abwesenheitstag im Team-Kalender ({@code GET /api/abwesenheit/team}).
 *
 * <p>Eine Zeile je Tag und Person wie bisher; dazu der zusammenhängende Block, zu dem
 * der Tag gehört ({@code zeitraumVon}–{@code zeitraumBis}, {@code tageImBlock}
 * Abwesenheitstage), damit der Kalender einen durchgehenden Balken zeichnen und das
 * Seitenpanel „22.12.–02.01., 7 Tage“ zeigen kann.
 *
 * @param mitarbeiterId    {@code 0}, wenn kein Mitarbeiter hängt
 * @param typ              Enum-Name des Typs oder {@code ABWESEND}, wenn der Betrachter
 *                         „Krankheit“ nicht sehen darf
 * @param urlaubsantragId  Antrag, aus dem der Tag stammt, sonst {@code null}; bei {@code ABWESEND} immer {@code null}
 * @param antragStatus     Enum-Name des Antrags-Status, sonst {@code null}; bei {@code ABWESEND} immer {@code null}
 * @param notiz            nur bei sichtbarem Typ; bei {@code ABWESEND} und leerer Notiz {@code null}
 */
public record TeamAbwesenheitDto(
        Long id,
        LocalDate datum,
        String typ,
        BigDecimal stunden,
        long mitarbeiterId,
        String mitarbeiterName,
        LocalDate zeitraumVon,
        LocalDate zeitraumBis,
        int tageImBlock,
        Long urlaubsantragId,
        String antragStatus,
        String notiz) {
}
