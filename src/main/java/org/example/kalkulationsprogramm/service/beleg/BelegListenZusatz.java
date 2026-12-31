package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;

import java.util.Map;

/**
 * Was die Umwandlung ins DTO ({@code BelegMapper}) außer dem Beleg braucht, für eine ganze Seite auf einmal geladen
 * ({@link BelegZusatzLader}) – keine Abfrage je Zeile. Alle Karten außer {@code sachkonten} haben die Beleg-ID als
 * Schlüssel.
 *
 * @param eingangsrechnungen eigene Eingangsrechnung des Belegs
 * @param sachkonten         Bezeichnung je Sachkonto-ID der KI-Vorschläge
 * @param plaetze            wohin der Beleg gehört
 * @param vorhandene         schon vorhandenes Dokument, das der Beleg nur wiederholt; nur die Einzelsicht zeigt es
 * @param zahlstandVorschlaege Vorbelegung für ungeprüfte Rechnungen; fehlt, wenn es keine gibt
 * @param zuordnungen        Projekt oder Kostenstelle; nicht zugeordnete fehlen
 */
public record BelegListenZusatz(
        Map<Long, LieferantGeschaeftsdokument> eingangsrechnungen,
        Map<Long, String> sachkonten,
        Map<Long, BelegPlatz> plaetze,
        Map<Long, BelegDto.VorhandenesDokument> vorhandene,
        Map<Long, BelegDto.ZahlstandVorschlag> zahlstandVorschlaege,
        Map<Long, BelegDto.Zuordnung> zuordnungen) {

    public BelegListenZusatz {
        eingangsrechnungen = Map.copyOf(eingangsrechnungen);
        sachkonten = Map.copyOf(sachkonten);
        plaetze = Map.copyOf(plaetze);
        vorhandene = Map.copyOf(vorhandene);
        zahlstandVorschlaege = Map.copyOf(zahlstandVorschlaege);
        zuordnungen = Map.copyOf(zuordnungen);
    }
}
