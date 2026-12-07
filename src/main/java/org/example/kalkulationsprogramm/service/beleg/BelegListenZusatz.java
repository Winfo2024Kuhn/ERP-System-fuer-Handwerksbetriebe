package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

import java.util.Map;

/**
 * Was die Umwandlung einer Listenzeile ({@code BelegService.toListenDto}) außer dem Beleg braucht,
 * für eine ganze Seite auf einmal geladen ({@link BelegListe}) – keine Abfrage je Zeile.
 *
 * @param eingangsrechnungen verknüpfte Eingangsrechnung je Beleg-ID
 * @param kostenstellen      Bezeichnung je Kostenstellen-ID der KI-Vorschläge
 * @param sachkonten         Bezeichnung je Sachkonto-ID der KI-Vorschläge
 */
public record BelegListenZusatz(
        Map<Long, LieferantGeschaeftsdokument> eingangsrechnungen,
        Map<Long, String> kostenstellen,
        Map<Long, String> sachkonten) {

    public BelegListenZusatz {
        eingangsrechnungen = Map.copyOf(eingangsrechnungen);
        kostenstellen = Map.copyOf(kostenstellen);
        sachkonten = Map.copyOf(sachkonten);
    }
}
