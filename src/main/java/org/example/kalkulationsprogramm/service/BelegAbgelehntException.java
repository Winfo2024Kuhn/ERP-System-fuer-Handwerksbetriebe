package org.example.kalkulationsprogramm.service;

/**
 * Fachliche Ablehnung beim Zuordnen oder Abhängen von Belegen
 * ("Das gewählte Dokument ist keine Rechnung."). Die Meldung ist für den Nutzer gedacht
 * und darf unverändert angezeigt werden – anders als technische Meldungen.
 */
public class BelegAbgelehntException extends IllegalArgumentException {

    public BelegAbgelehntException(String meldung) {
        super(meldung);
    }
}
