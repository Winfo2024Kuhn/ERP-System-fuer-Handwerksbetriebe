package org.example.kalkulationsprogramm.service.sammelueberweisung;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.LieferantBankverbindungEingabe;
import org.example.kalkulationsprogramm.util.IbanPruefung;

/**
 * Das eigene Konto (Auftraggeber) einer Sammelüberweisung aus den Firmendaten. {@code fehler} ist der
 * Satz für die Oberfläche, wenn sich damit keine Datei erzeugen lässt, sonst {@code null}. Rein.
 */
record SepaAuftraggeber(String name, String iban, String bic, String fehler) {

    static final String IBAN_FEHLT = "In den Firmendaten fehlt die eigene IBAN.";
    static final String IBAN_UNGUELTIG = "Die eigene IBAN in den Firmendaten ist ungültig.";
    static final String NAME_FEHLT = "In den Firmendaten fehlt der Firmenname.";
    private static final int MAX_NAME = 70;

    static SepaAuftraggeber aus(Firmeninformation firma) {
        if (firma == null || IbanPruefung.normalisiere(firma.getIban()) == null) {
            return new SepaAuftraggeber(firma == null ? null : firma.getFirmenname(), null, null, IBAN_FEHLT);
        }
        String iban = IbanPruefung.gueltigOderNull(firma.getIban());
        String name = SepaText.bereinige(firma.getFirmenname(), MAX_NAME);
        String fehler = iban == null ? IBAN_UNGUELTIG : name == null ? NAME_FEHLT : null;
        return new SepaAuftraggeber(name, iban == null ? IbanPruefung.normalisiere(firma.getIban()) : iban,
                LieferantBankverbindungEingabe.bicOderNull(firma.getBic()), fehler);
    }
}
