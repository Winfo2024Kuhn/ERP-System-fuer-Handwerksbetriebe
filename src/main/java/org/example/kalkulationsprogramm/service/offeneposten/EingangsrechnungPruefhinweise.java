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

    private EingangsrechnungPruefhinweise() {
    }

    /** Die Hinweise zu einer Rechnung; nie {@code null}, leer = alles da. */
    public static List<String> fuer(LieferantGeschaeftsdokument gd) {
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
        return hinweise;
    }

    private static boolean istGutschrift(LieferantGeschaeftsdokument gd) {
        return gd.getDokument() != null && gd.getDokument().getTyp() == LieferantDokumentTyp.GUTSCHRIFT;
    }
}
