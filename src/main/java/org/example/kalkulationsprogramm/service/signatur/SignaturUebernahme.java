package org.example.kalkulationsprogramm.service.signatur;

import java.util.Collection;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;

/**
 * Holt beim Umstieg auf den Firmenstandard die persönlichen Angaben aus der früher selbst gestalteten Signatur.
 * Übernommen wird nur, was von der Vorgabe abweicht – alles andere bleibt automatisch und damit aktuell.
 */
final class SignaturUebernahme {

    private SignaturUebernahme() {
    }

    /**
     * @param firmennummern  Telefonnummern des Betriebs; sie sind keine eigene Nummer des Benutzers
     * @param firmenadressen E-Mail-Adressen des Betriebs, ebenso
     */
    static SignaturPerson aus(SignaturDaten alt, SignaturPerson vorgabe, Collection<String> firmennummern,
            Collection<String> firmenadressen) {
        String telefon = eigen(alt.telefon(), vorgabe.telefon());
        if (telefon != null && gleicheNummer(telefon, vorgabe.telefon(), firmennummern)) {
            telefon = null;
        }
        String email = eigen(alt.email(), vorgabe.email());
        if (email != null && (email.equalsIgnoreCase(vorgabe.email())
                || firmenadressen.stream().anyMatch(email::equalsIgnoreCase))) {
            email = null;
        }
        String foto = SignaturSicherheit.bild(alt.fotoUrl());
        return new SignaturPerson(eigen(alt.name(), vorgabe.name()), eigen(alt.position(), vorgabe.position()),
                eigen(alt.abteilung(), vorgabe.abteilung()), telefon, eigen(alt.mobil(), vorgabe.mobil()), email,
                foto.isEmpty() ? null : foto);
    }

    private static boolean gleicheNummer(String telefon, String vorgabe, Collection<String> firmennummern) {
        String ziffern = SignaturSicherheit.ziffern(telefon);
        return ziffern.equals(SignaturSicherheit.ziffern(vorgabe))
                || firmennummern.stream().map(SignaturSicherheit::ziffern).anyMatch(ziffern::equals);
    }

    private static String eigen(String alt, String vorgabe) {
        String wert = alt.strip();
        return wert.isEmpty() || wert.equals(vorgabe) || wert.length() > SignaturDatenPruefung.MAX_TEXT ? null : wert;
    }
}
