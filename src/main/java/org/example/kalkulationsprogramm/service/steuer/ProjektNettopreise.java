package org.example.kalkulationsprogramm.service.steuer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.service.projektpreis.NettoAusDokumenten;

/**
 * Rechnet die Bruttopreise vieler Projekte auf netto um, ohne weitere Abfrage. Gebaut von
 * {@link Nettopreise#fuerProjekte}.
 *
 * @param dokumente  Dokumente je Projekt-ID, nur für die Preisrechnung gefüllt
 * @param firmensatz Satz der Firmeneinstellung für Projekte ohne Dokument
 */
public record ProjektNettopreise(Map<Long, List<AusgangsGeschaeftsDokument>> dokumente, BigDecimal firmensatz) {

    /** Netto zum Bruttopreis; {@code null} ohne Preis. Ohne ID gilt die Firmeneinstellung. */
    public BigDecimal fuer(Long projektId, BigDecimal brutto) {
        List<AusgangsGeschaeftsDokument> eigene = projektId == null ? List.of()
                : dokumente.getOrDefault(projektId, List.of());
        return NettoAusDokumenten.projekt(brutto, eigene, firmensatz);
    }
}
