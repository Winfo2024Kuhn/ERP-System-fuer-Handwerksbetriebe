package org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument;

/**
 * Wunsch, ein Ausgangsdokument auf eine andere Umsatzsteuer umzustellen.
 *
 * @param steuerart Name der {@link org.example.kalkulationsprogramm.domain.Steuerart}. Bewusst als
 *                  Text: Ein unbekannter Wert bekommt so eine verständliche Meldung.
 */
public record SteuerartUmstellenDto(String steuerart) {
}
