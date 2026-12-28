package org.example.kalkulationsprogramm.dto.Anfrage;

import java.time.LocalDate;
import java.util.List;

/**
 * Stand der Freigabe zu einer Anfrage (z. B. „Demo frei bis 27.01.“), siehe {@code docs/ANFRAGE_ZUGANG.md}.
 *
 * @param sichtbar       {@code false}: nicht eingerichtet oder Titel ohne Stichwort
 * @param bezeichnung    Wort für den Knopf („Demo“ → „Demo freigeben“)
 * @param stoerung       Satz für den Nutzer, wenn der Stand gerade nicht abrufbar ist, sonst {@code null}
 * @param zugaenge       je E-Mail-Adresse der Anfrage ein Eintrag
 * @param mailVerschickt nur nach dem Freigeben: ob die Mail rausging; {@code null}, wenn keine zu verschicken war
 */
public record AnfrageZugangDto(boolean sichtbar, String bezeichnung, String stoerung, List<Zugang> zugaenge,
        Boolean mailVerschickt) {

    /** @param gueltigBis letzter Tag der Freigabe, {@code null}, wenn nicht frei */
    public record Zugang(String email, boolean frei, LocalDate gueltigBis) {
    }

    public static AnfrageZugangDto unsichtbar() {
        return new AnfrageZugangDto(false, null, null, List.of(), null);
    }
}
