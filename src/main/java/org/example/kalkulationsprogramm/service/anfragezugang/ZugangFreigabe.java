package org.example.kalkulationsprogramm.service.anfragezugang;

import java.time.LocalDate;

/**
 * Antwort des Dienstes auf eine Freigabe.
 *
 * @param mail Text für den Interessenten, {@code null}, wenn der Dienst keine Mail vorgibt
 */
record ZugangFreigabe(LocalDate gueltigBis, Mail mail) {

    /**
     * Fremder Text, so wie er vom Dienst kam: vor dem Verschicken bereinigen.
     *
     * @param verzoegerungMinuten so lange nach der Freigabe warten, 0 = sofort verschicken
     */
    record Mail(String betreff, String html, int verzoegerungMinuten) {
    }
}
