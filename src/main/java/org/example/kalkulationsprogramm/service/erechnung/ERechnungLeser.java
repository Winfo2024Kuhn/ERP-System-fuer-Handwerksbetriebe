package org.example.kalkulationsprogramm.service.erechnung;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Angabe;
import org.w3c.dom.Element;

/**
 * Liest aus einer schon sicher geparsten E-Rechnung, was die Lesefassung zeigt. Kennt beide
 * Schreibweisen der Norm EN 16931: CII ({@link ERechnungLeserCii}) und UBL
 * ({@link ERechnungLeserUbl}). Rein, ohne Spring; liest nur, rechnet nichts nach.
 */
final class ERechnungLeser {

    static final String CII = "urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100#CrossIndustryInvoice";
    static final String UBL_RECHNUNG = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2#Invoice";
    static final String UBL_GUTSCHRIFT = "urn:oasis:names:specification:ubl:schema:xsd:CreditNote-2#CreditNote";

    private ERechnungLeser() {
    }

    /** Namensraum und Name des Wurzelelements, z. B. {@code urn:…:Invoice-2#Invoice}. */
    static String wurzelKennung(Element wurzel) {
        return wurzel == null ? null : wurzel.getNamespaceURI() + "#" + wurzel.getLocalName();
    }

    /** @return der Inhalt, oder {@code null}, wenn das Wurzelelement keine E-Rechnung ist */
    static ERechnungInhalt lies(Element wurzel) {
        String kennung = wurzelKennung(wurzel);
        if (CII.equals(kennung)) {
            return ERechnungLeserCii.lies(XmlKnoten.von(wurzel));
        }
        if (UBL_RECHNUNG.equals(kennung) || UBL_GUTSCHRIFT.equals(kennung)) {
            return ERechnungLeserUbl.lies(XmlKnoten.von(wurzel), UBL_GUTSCHRIFT.equals(kennung));
        }
        return null;
    }

    // ---- gemeinsame Helfer der beiden Leser -------------------------------------------------

    static void angabe(List<Angabe> ziel, String name, String wert) {
        if (wert != null && !wert.isBlank()) {
            ziel.add(new Angabe(name, ERechnungTexte.einzeilig(wert)));
        }
    }

    /** Hängt {@code "Name: Wert"} an, wenn es einen Wert gibt. */
    static void detail(List<String> ziel, String name, String wert) {
        if (wert != null && !wert.isBlank()) {
            ziel.add(name + ": " + ERechnungTexte.einzeilig(wert));
        }
    }

    static void zeile(List<String> ziel, String wert) {
        if (wert != null && !wert.isBlank()) {
            ziel.add(ERechnungTexte.einzeilig(wert));
        }
    }

    /** „97070 Würzburg“, Land nur, wenn es nicht Deutschland ist. */
    static void ortszeile(List<String> ziel, String plz, String ort, String land) {
        String zeile = ((plz == null ? "" : plz) + " " + (ort == null ? "" : ort)).strip();
        if (land != null && !land.isBlank() && !"DE".equalsIgnoreCase(land.strip())) {
            zeile = (zeile + " (" + land.strip().toUpperCase(java.util.Locale.ROOT) + ")").strip();
        }
        zeile(ziel, zeile);
    }

    static List<String> bemerkungen(List<XmlKnoten> knoten, String pfad) {
        List<String> bemerkungen = new ArrayList<>();
        for (XmlKnoten eintrag : knoten) {
            String text = ERechnungTexte.bemerkung(pfad == null ? eintrag.text() : eintrag.text(pfad));
            if (text != null) {
                bemerkungen.add(text);
            }
        }
        return bemerkungen;
    }

    /** Text eines Zu-/Abschlags auf einer Position: „Rabatt 5 %: -12,90“. */
    static String positionsNachlass(boolean zuschlag, String grund, BigDecimal prozent, BigDecimal betrag) {
        String name = grund != null && !grund.isBlank() ? ERechnungTexte.einzeilig(grund)
                : zuschlag ? "Zuschlag" : "Rabatt";
        String satz = prozent == null ? "" : " " + ERechnungTexte.prozent(prozent);
        String wert = betrag == null ? "" : ": " + (zuschlag ? "" : "-") + ERechnungTexte.betrag(betrag.abs());
        return name + satz + wert;
    }

    static boolean wahr(String text) {
        return text != null && "true".equalsIgnoreCase(text.strip());
    }

    static String ersterText(String... kandidaten) {
        for (String kandidat : kandidaten) {
            if (kandidat != null && !kandidat.isBlank()) {
                return kandidat;
            }
        }
        return null;
    }
}
