package org.example.kalkulationsprogramm.dto.festekosten;

import java.math.BigDecimal;

/**
 * Eingabe „feste Kosten“ (anlegen und ändern). Alles kommt als Text, damit eine falsche Auswahl
 * eine verständliche Meldung bekommt statt eines Lesefehlers; geprüft wird in
 * {@code service.festekosten.FesteKostenEingabePruefung}.
 *
 * @param rhythmus      {@code MONATLICH}, {@code VIERTELJAEHRLICH} oder {@code JAEHRLICH}
 * @param kostengruppe  Name einer {@code BwaKostengruppe}
 * @param abMonat       „YYYY-MM“
 * @param bisMonat      „YYYY-MM“ oder leer = läuft weiter
 * @param version       Pflicht beim Ändern (Schutz vor gleichzeitigem Speichern)
 */
public record FesteKostenEingabe(String bezeichnung, BigDecimal betrag, String rhythmus, String kostengruppe,
        String abMonat, String bisMonat, String bwaKontonummer, Long version) {
}
