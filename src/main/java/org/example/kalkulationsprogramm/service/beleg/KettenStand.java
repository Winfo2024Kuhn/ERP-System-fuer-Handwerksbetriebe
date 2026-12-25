package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.service.DokumentBetragsvorzeichen;
import org.example.kalkulationsprogramm.util.MwstSatz;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Wie ein Beleg als Lieferanten-Dokument aussehen soll, zu einem Zeitpunkt festgehalten. Vor und nach dem Speichern
 * gebildet, zeigt der Vergleich, was sich durch genau dieses Speichern geändert hat. Beträge sind der Buchungsbetrag
 * (beim Mischbon nur der Firmenanteil), bei einer Gutschrift wie beim E-Mail-Weg immer mit Minus. Der MwSt-Satz ist
 * wie am Lieferanten-Dokument ein Anteil.
 *
 * @param gehoertInKette Beleg mit Lieferant, der Kosten trägt und weder verworfen noch Kasseneinnahme noch Storno ist
 * @param geprueft       der Beleg war zu diesem Zeitpunkt geprüft
 * @param bruttoVoll     Betrag des ganzen Papiers, auch wenn nur ein Teil davon auf die Firma geht
 */
record KettenStand(boolean gehoertInKette, boolean geprueft, LieferantDokumentTyp typ, Lieferanten lieferant,
                   String nummer, LocalDate datum, BigDecimal netto, BigDecimal brutto, BigDecimal bruttoVoll,
                   BigDecimal mwstAnteil, String zahlungsart) {

    /** Spaltenbreite von Nummern am Lieferanten-Dokument (am Beleg 100). */
    static final int MAX_NUMMER = 50;

    static KettenStand von(Beleg beleg) {
        // Nicht getBuchungsbetragNetto(): Das fällt auf brutto zurück, und brutto stünde dann als Netto an der Rechnung.
        BigDecimal netto = beleg.istTeilweiseFirma() ? beleg.getBetragFirmaNetto() : beleg.getBetragNetto();
        LieferantDokumentTyp typ = art(beleg.getDokumentTyp());
        return new KettenStand(gehoertInKette(beleg), beleg.getStatus() == BelegStatus.VALIDIERT,
                typ, beleg.getLieferant(), nummer(beleg.getBelegNummer()),
                beleg.getBelegDatum(), mitVorzeichen(netto, typ), mitVorzeichen(beleg.getBuchungsbetragBrutto(), typ),
                mitVorzeichen(beleg.getBetragBrutto(), typ), MwstSatz.alsAnteil(beleg.getMwstSatz()), beleg.getZahlungsart());
    }

    private static BigDecimal mitVorzeichen(BigDecimal betrag, LieferantDokumentTyp typ) {
        return typ == LieferantDokumentTyp.GUTSCHRIFT ? DokumentBetragsvorzeichen.alsMinderung(betrag) : betrag;
    }

    private static boolean gehoertInKette(Beleg beleg) {
        return beleg.getLieferant() != null
                && beleg.istKostenrelevant()
                && beleg.getStatus() != BelegStatus.VERWORFEN
                && beleg.getBelegKategorie() != BelegKategorie.KASSE_EINNAHME
                && !beleg.istStorniert()
                && beleg.getStornoFuerBelegId() == null;
    }

    /** Ohne erkannte Art gilt der Beleg als Rechnung: Ein Kassenbon ist eine Kleinbetragsrechnung. */
    static LieferantDokumentTyp art(LieferantDokumentTyp erkannt) {
        return erkannt == null || erkannt == LieferantDokumentTyp.SONSTIG || erkannt == LieferantDokumentTyp.BELEG
                ? LieferantDokumentTyp.RECHNUNG : erkannt;
    }

    /** Nur Rechnung und Gutschrift können bezahlt oder offen sein. */
    static boolean istZahlbar(LieferantDokumentTyp typ) {
        return typ == LieferantDokumentTyp.RECHNUNG || typ == LieferantDokumentTyp.GUTSCHRIFT;
    }

    /** Leer wird {@code null}, Überlanges gekürzt. */
    static String nummer(String wert) {
        if (wert == null || wert.isBlank()) {
            return null;
        }
        String nummer = wert.trim();
        return nummer.length() > MAX_NUMMER ? nummer.substring(0, MAX_NUMMER) : nummer;
    }
}
