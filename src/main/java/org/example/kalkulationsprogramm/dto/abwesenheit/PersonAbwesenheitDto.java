package org.example.kalkulationsprogramm.dto.abwesenheit;

import java.util.List;

import org.example.kalkulationsprogramm.dto.Postfach.PostfachRefDto;

/**
 * Alles für „Meine Abwesenheit“ eines Benutzers.
 *
 * @param mitbenutzer      Namen anderer aktiver Benutzer mit demselben Postfach (meist leer)
 * @param eintraege        laufende und künftige, auch ausgeschaltete, nach Beginn
 * @param vergangeneAnzahl wie viele schon vorbei sind
 * @param signaturHtml     Vorschau der aktuellen Signatur, {@code null} ohne Signatur
 * @param firmenurlaub     laufende oder nächste eingeschaltete Abwesenheit des Betriebs für alle Postfächer
 */
public record PersonAbwesenheitDto(Long profilId, String name, PostfachRefDto postfach, PostfachHinweis postfachHinweis,
        List<String> mitbenutzer, List<AbwesenheitDto> eintraege, long vergangeneAnzahl, String signaturHtml,
        AbwesenheitTextDto vorschlag, AbwesenheitZeitraumDto firmenurlaub) {
}
