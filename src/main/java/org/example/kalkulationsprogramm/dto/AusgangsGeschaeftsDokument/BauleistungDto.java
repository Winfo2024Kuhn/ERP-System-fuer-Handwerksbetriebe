package org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument;

/**
 * Schalter „Bauleistung an Baubetrieb (§ 13b)“ eines noch änderbaren Dokuments; beim
 * Kleinunternehmer gibt es ihn nie.
 *
 * @param aktiv      das Dokument ist eine Bauleistung nach § 13b UStG (ohne Umsatzsteuer)
 * @param sperrgrund warum sich der Schalter gerade nicht umlegen lässt; {@code null}, wenn es geht
 */
public record BauleistungDto(boolean aktiv, String sperrgrund) {
}
