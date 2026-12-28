package org.example.kalkulationsprogramm.dto.Anfrage;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Stand der Freigabe zu einer Anfrage (z. B. „Demo frei bis 27.01.“), siehe {@code docs/ANFRAGE_ZUGANG.md}.
 *
 * @param sichtbar       {@code false}: nicht eingerichtet oder Titel ohne Stichwort
 * @param bezeichnung    Wort für den Knopf („Demo“ → „Demo freigeben“)
 * @param stoerung       Satz für den Nutzer, wenn der Stand gerade nicht abrufbar ist, sonst {@code null}
 * @param zugaenge       je E-Mail-Adresse der Anfrage ein Eintrag
 * @param mailVerschickt nur nach dem Freigeben: ob die Mail rausging bzw. sich vormerken ließ; {@code null}, wenn
 *                       sofort keine zu verschicken war
 */
public record AnfrageZugangDto(boolean sichtbar, String bezeichnung, String stoerung, List<Zugang> zugaenge,
        Boolean mailVerschickt) {

    /**
     * @param gueltigBis    letzter Tag der Freigabe, {@code null}, wenn nicht frei
     * @param mailGeplantUm wann die wartende Mail rausgeht, {@code null}, wenn keine wartet
     */
    public record Zugang(String email, boolean frei, LocalDate gueltigBis, Instant mailGeplantUm) {
    }

    public static AnfrageZugangDto unsichtbar() {
        return new AnfrageZugangDto(false, null, null, List.of(), null);
    }
}
