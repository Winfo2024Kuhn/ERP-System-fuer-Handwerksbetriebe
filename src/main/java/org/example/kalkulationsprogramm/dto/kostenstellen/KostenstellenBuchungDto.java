package org.example.kalkulationsprogramm.dto.kostenstellen;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine Buchung auf der Detailseite einer Kostenstelle.
 *
 * @param schluessel         eindeutig über alle Quellen, z. B. {@code LIEFERANT_DOKUMENT-812}
 * @param quelle             {@code LIEFERANT_DOKUMENT}, {@code BELEG_SPLIT} oder {@code BELEG_DIREKT}
 * @param betrag             ganzer dieser Kostenstelle zugeordneter Nettobetrag
 * @param betragImZeitraum   Jahresanteil, wenn ein Jahr gewählt ist, sonst der ganze Betrag
 * @param prozent            {@code null} = fester Betrag
 * @param streckungJahre     nur gesetzt, wenn die Kosten über mehrere Jahre verteilt sind
 * @param streckungStartJahr erstes Jahr der Verteilung, nur zusammen mit {@code streckungJahre}
 * @param dokumentTyp        Art des Lieferanten-Dokuments, bei Belegen {@code null}
 * @param dateiUrl           Adresse der Datei oder {@code null}, wenn keine abgelegt ist
 */
public record KostenstellenBuchungDto(String schluessel, String quelle, LocalDate datum, Long lieferantId,
        String lieferantName, String nummer, String beschreibung, BigDecimal betrag, BigDecimal betragImZeitraum,
        Double prozent, Integer streckungJahre, Integer streckungStartJahr, String dokumentTyp, Long dokumentId,
        Long belegId, String dateiUrl, String dateiName, String mimeType) {
}
