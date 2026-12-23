package org.example.kalkulationsprogramm.service.steuer;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.util.kunde.DokumentKunde;
import org.example.kalkulationsprogramm.util.kunde.KundenSteuerAngaben;

/**
 * Was der Kunde für eine Bauleistung nach § 13b UStG mitbringen muss (rein, ohne Spring): Er ist als
 * Firma angelegt und hat eine gültige USt-IdNr. Ohne sie wäre die E-Rechnung ungültig (BR-AE-02).
 * Ob er selbst Bauleistungen erbringt (Bescheinigung USt 1 TG), kann nur der Betrieb wissen.
 */
public final class Bauleistung13b {

    public static final String KEIN_KUNDE = "Wähl zuerst einen Kunden aus.";
    public static final String KEINE_FIRMA = "Geht nur bei Kunden, die als Firma angelegt sind.";
    public static final String KEINE_UST_ID_NR = "Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.";

    private Bauleistung13b() {
    }

    /** Was am Kunden des Dokuments für § 13b fehlt; {@code null}, wenn alles passt. */
    public static String kundenSperrgrund(AusgangsGeschaeftsDokument dokument) {
        Kunde kunde = DokumentKunde.von(dokument);
        if (kunde == null) {
            return KEIN_KUNDE;
        }
        if (kunde.getKundenart() != KundenArt.FIRMA) {
            return KEINE_FIRMA;
        }
        String ustIdNr = KundenSteuerAngaben.normalisiereUstIdNr(kunde.getUstIdNr());
        return KundenSteuerAngaben.istGueltigeUstIdNr(ustIdNr) ? null : KEINE_UST_ID_NR;
    }
}
