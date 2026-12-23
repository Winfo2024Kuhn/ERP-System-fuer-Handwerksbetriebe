package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;

/**
 * Ein Ausgangsdokument, so weit es für den Preis seines Projekts bzw. seiner Anfrage zählt.
 *
 * @param bezugId        ID des Projekts bzw. der Anfrage
 * @param positionenJson nur gefüllt, wenn der Bruttobetrag fehlt
 */
public record PreisDokumentZeile(Long bezugId, Long id, AusgangsGeschaeftsDokumentTyp typ, Long vorgaengerId,
                                 AusgangsGeschaeftsDokumentTyp vorgaengerTyp, boolean storniert, boolean gebucht,
                                 LocalDate versandDatum, BigDecimal betragNetto, BigDecimal betragBrutto,
                                 Steuerart steuerart, BigDecimal mwstSatz, String positionenJson) {
}
