package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.util.function.UnaryOperator;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;

/** Fachliche Vorzeichen unabhängig von der Darstellung auf dem eingelesenen Beleg. */
public final class DokumentBetragsvorzeichen {

    private DokumentBetragsvorzeichen() {
    }

    public static BigDecimal alsMinderung(BigDecimal betrag) {
        return betrag == null ? null : betrag.abs().negate();
    }

    /**
     * Dreht nach einem Wechsel der Belegart die Beträge des Dokuments und seiner Kostenanteile: Eine Gutschrift steht
     * mit Minus, wird sie wieder zu einer anderen Art, mit Plus. Ohne Gutschrift auf einer der beiden Seiten bleibt
     * alles stehen, denn auch eine Rechnung kann einen Minusbetrag haben. Der neue Typ steht schon am Dokument.
     */
    public static void nachArtwechsel(LieferantDokument dokument, LieferantDokumentTyp vorher) {
        boolean jetztGutschrift = dokument.getTyp() == LieferantDokumentTyp.GUTSCHRIFT;
        if (jetztGutschrift == (vorher == LieferantDokumentTyp.GUTSCHRIFT)) {
            return;
        }
        UnaryOperator<BigDecimal> drehe = jetztGutschrift ? DokumentBetragsvorzeichen::alsMinderung
                : DokumentBetragsvorzeichen::ohneMinus;
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        if (daten != null) {
            daten.setBetragNetto(drehe.apply(daten.getBetragNetto()));
            daten.setBetragBrutto(drehe.apply(daten.getBetragBrutto()));
            if (jetztGutschrift) {
                daten.verwirfGezahltenBetrag();
            }
        }
        for (LieferantDokumentProjektAnteil anteil : dokument.getProjektAnteile()) {
            anteil.setAbsoluterBetrag(drehe.apply(anteil.getAbsoluterBetrag()));
            anteil.setBerechneterBetrag(drehe.apply(anteil.getBerechneterBetrag()));
        }
    }

    private static BigDecimal ohneMinus(BigDecimal betrag) {
        return betrag == null ? null : betrag.abs();
    }

    /**
     * Gutschrift: Beträge als Minderung. Ein beim automatischen Bezahlt-Setzen schon eingetragener
     * gezahlter Betrag fällt weg – bei Gutschriften wird keiner erfasst (Issue #545).
     */
    public static void normalisiereGutschrift(LieferantGeschaeftsdokument daten, LieferantDokumentTyp typ) {
        if (daten != null && typ == LieferantDokumentTyp.GUTSCHRIFT) {
            daten.setBetragNetto(alsMinderung(daten.getBetragNetto()));
            daten.setBetragBrutto(alsMinderung(daten.getBetragBrutto()));
            daten.verwirfGezahltenBetrag();
        }
    }
}
