package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Woran man erkennt, dass zwei Papiere eines Lieferanten dasselbe sind. Kassen vergeben Bonnummern immer wieder neu,
 * deshalb reicht die Nummer allein nicht. Lieferant und Nummer sucht {@link DoppelSuche} in der Datenbank, der Rest
 * wird hier verglichen.
 *
 * <p>„Belegkosten zuordnen“ und der Nachlauf brauchen dieselbe Regel als Abfrage: {@code BelegRepository.DOPPEL}.
 * Wer hier etwas ändert, ändert es auch dort; {@code BelegKettenDoppelTest} prüft beide mit denselben Fällen.
 *
 * @param typ        ohne erkannte Art gilt das Papier als Rechnung ({@link KettenStand#art})
 * @param brutto     gebuchter Betrag, beim Mischbon nur der Firmenanteil
 * @param bruttoVoll Betrag des ganzen Papiers; {@code null} bei einem Dokument, das nur einen Betrag kennt
 */
record DokumentMerkmale(Long lieferantId, LieferantDokumentTyp typ, String nummer, LocalDate datum,
                        BigDecimal brutto, BigDecimal bruttoVoll) {

    static DokumentMerkmale von(KettenStand stand) {
        return new DokumentMerkmale(stand.lieferant().getId(), stand.typ(), stand.nummer(), stand.datum(),
                stand.brutto(), stand.bruttoVoll());
    }

    static DokumentMerkmale von(LieferantDokument dokument) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        return new DokumentMerkmale(dokument.getLieferant() == null ? null : dokument.getLieferant().getId(),
                KettenStand.art(dokument.getTyp()), daten == null ? null : daten.getDokumentNummer(),
                daten == null ? null : daten.getDokumentDatum(), daten == null ? null : daten.getBetragBrutto(),
                null);
    }

    /**
     * Gleiche Art und gleicher Bruttobetrag, ohne auf das Vorzeichen zu achten. Fehlt auf einer Seite der Betrag
     * (typisch beim Lieferschein), entscheidet das gleiche Datum. Beim Mischbon genügt der Firmenanteil oder der volle
     * Betrag: Per E-Mail kommt die ganze Rechnung, am Scan steht nur der Teil für die Firma.
     *
     * @param dokument das vorhandene Dokument, verglichen wird mit seinem {@link #brutto}
     */
    boolean gleichesPapier(DokumentMerkmale dokument) {
        if (typ != dokument.typ) {
            return false;
        }
        if (brutto != null && dokument.brutto != null) {
            return gleicherBetrag(brutto, dokument.brutto) || gleicherBetrag(bruttoVoll, dokument.brutto);
        }
        return datum != null && datum.equals(dokument.datum);
    }

    /** Ohne auf das Vorzeichen zu achten; fehlt ein Betrag, sind sie nicht gleich. */
    static boolean gleicherBetrag(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.abs().compareTo(b.abs()) == 0;
    }
}
