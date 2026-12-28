package org.example.kalkulationsprogramm.service.offeneposten;

import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

/**
 * „Bitte prüfen“ in Offene Posten → Eingangsrechnungen: welche wichtigen Angaben einer
 * Lieferanten-Rechnung fehlen oder nicht zusammenpassen. Rein, ohne Spring; nichts davon wird
 * gespeichert – stimmen die Werte, ist die Liste von selbst leer.
 *
 * <p>Texte und Reihenfolge sind Teil der API ({@code EingangsrechnungDto.fehlendeAngaben}).
 * Bezahlte Rechnungen haben nie Hinweise, bei Gutschriften entfallen die Zahlungsziel-Punkte.
 * Zeigt die Rechnung auf eine neue, unbestätigte Bankverbindung (Issue #546), kommt
 * „Neue Bankverbindung – bitte beim Lieferanten telefonisch prüfen“ als letzter Punkt dazu, nennt sie
 * eine deaktivierte, „Rechnung nennt eine deaktivierte Bankverbindung – bitte beim Lieferanten prüfen“.
 *
 * <p>„Zahlungsziel liegt nicht nach dem Rechnungsdatum“ kommt nur, wenn das Zahlungsziel
 * <em>vor</em> dem Rechnungsdatum liegt. Am Rechnungsdatum selbst ist es in Ordnung („sofort
 * netto“). Der Text bleibt so, weil er Teil der API ist.
 */
public final class EingangsrechnungPruefhinweise {

    static final String NUMMER_FEHLT = "Rechnungsnummer fehlt";
    static final String DATUM_FEHLT = "Rechnungsdatum fehlt";
    static final String BETRAG_FEHLT = "Betrag fehlt";
    static final String ZAHLUNGSZIEL_FEHLT = "Zahlungsziel fehlt";
    static final String ZAHLUNGSZIEL_NICHT_NACH_DATUM = "Zahlungsziel liegt nicht nach dem Rechnungsdatum";
    static final String WERTE_UNSICHER = "Automatisch gelesene Werte unsicher";
    // react-pc-frontend/src/features/offenePosten/bankWeg.ts vergleicht die folgenden zwei Texte wörtlich – nur zusammen ändern.
    static final String NEUE_BANKVERBINDUNG = "Neue Bankverbindung – bitte beim Lieferanten telefonisch prüfen";
    static final String DEAKTIVIERTE_BANKVERBINDUNG =
            "Rechnung nennt eine deaktivierte Bankverbindung – bitte beim Lieferanten prüfen";

    /** Was die Bankverbindung auf der Rechnung für die Hinweise bedeutet. */
    public enum Bankverbindung {
        /** keine oder eine bestätigte, aktive */
        OK,
        /** aktiv, aber noch nicht bestätigt */
        NEU,
        /** deaktiviert */
        DEAKTIVIERT
    }

    private EingangsrechnungPruefhinweise() {
    }

    /** Die Hinweise zu einer Rechnung ohne Blick auf die Bankverbindung; nie {@code null}. */
    public static List<String> fuer(LieferantGeschaeftsdokument gd) {
        return fuer(gd, Bankverbindung.OK);
    }

    /**
     * Die Hinweise zu einer Rechnung; nie {@code null}, leer = alles da.
     *
     * @param bankverbindung was die Bankverbindung auf der Rechnung bedeutet (der Aufrufer weiß das aus
     *        den gesammelt geladenen Verbindungen)
     */
    public static List<String> fuer(LieferantGeschaeftsdokument gd, Bankverbindung bankverbindung) {
        List<String> hinweise = new ArrayList<>();
        if (Boolean.TRUE.equals(gd.getBezahlt()) || Boolean.TRUE.equals(gd.getBereitsGezahlt())) {
            return hinweise;
        }
        if (gd.getDokumentNummer() == null || gd.getDokumentNummer().isBlank()) {
            hinweise.add(NUMMER_FEHLT);
        }
        if (gd.getDokumentDatum() == null) {
            hinweise.add(DATUM_FEHLT);
        }
        if (gd.getBetragBrutto() == null || gd.getBetragBrutto().signum() == 0) {
            hinweise.add(BETRAG_FEHLT);
        }
        if (!istGutschrift(gd)) {
            if (gd.getZahlungsziel() == null) {
                hinweise.add(ZAHLUNGSZIEL_FEHLT);
            } else if (gd.getDokumentDatum() != null && gd.getZahlungsziel().isBefore(gd.getDokumentDatum())) {
                hinweise.add(ZAHLUNGSZIEL_NICHT_NACH_DATUM);
            }
        }
        if (Boolean.TRUE.equals(gd.getManuellePruefungErforderlich())) {
            hinweise.add(WERTE_UNSICHER);
        }
        if (bankverbindung == Bankverbindung.NEU) {
            hinweise.add(NEUE_BANKVERBINDUNG);
        } else if (bankverbindung == Bankverbindung.DEAKTIVIERT) {
            hinweise.add(DEAKTIVIERTE_BANKVERBINDUNG);
        }
        return hinweise;
    }

    private static boolean istGutschrift(LieferantGeschaeftsdokument gd) {
        return gd.getDokument() != null && gd.getDokument().getTyp() == LieferantDokumentTyp.GUTSCHRIFT;
    }
}
