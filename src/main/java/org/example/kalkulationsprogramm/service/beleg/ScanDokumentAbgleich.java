package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.DokumentBetragsvorzeichen;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Überträgt Korrekturen vom Beleg an sein Lieferanten-Dokument. Übertragen wird nur, was sich zwischen den beiden
 * Ständen geändert hat: Was jemand am Lieferanten-Dokument selbst korrigiert hat, bleibt stehen. Reine Regeln, ohne Datenbank.
 */
final class ScanDokumentAbgleich {

    private ScanDokumentAbgleich() {
    }

    /** Nummer, Datum, Betrag, MwSt oder Zahlungsart hat sich am Beleg geändert und steht am Dokument noch anders. */
    static boolean werteWeichenAb(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        return nummerWeichtAb(dokument, vorher, jetzt)
                || daten != null && (weichtAb(KettenStand::datum, vorher, jetzt, daten.getDokumentDatum())
                || weichtAb(KettenStand::netto, vorher, jetzt, daten.getBetragNetto())
                || weichtAb(KettenStand::brutto, vorher, jetzt, daten.getBetragBrutto())
                || weichtAb(KettenStand::mwstAnteil, vorher, jetzt, daten.getMwstSatz())
                || weichtAb(KettenStand::zahlungsart, vorher, jetzt, daten.getZahlungsart()));
    }

    static boolean artWeichtAb(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt) {
        return weichtAb(KettenStand::typ, vorher, jetzt, dokument.getTyp());
    }

    static boolean lieferantWeichtAb(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt) {
        return weichtAb(s -> s.lieferant() == null ? null : s.lieferant().getId(), vorher, jetzt,
                dokument.getLieferant() == null ? null : dokument.getLieferant().getId());
    }

    static boolean nummerWeichtAb(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt) {
        return dokument.getGeschaeftsdaten() != null
                && weichtAb(KettenStand::nummer, vorher, jetzt, dokument.getGeschaeftsdaten().getDokumentNummer());
    }

    /** Woran das Dokument nach dem Übertragen zu erkennen ist, für die Suche nach Doppeln. */
    static DokumentMerkmale merkmaleDanach(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt,
                                           boolean werteGesperrt) {
        DokumentMerkmale dort = DokumentMerkmale.von(dokument);
        return new DokumentMerkmale(
                lieferantWeichtAb(dokument, vorher, jetzt) ? jetzt.lieferant().getId() : dort.lieferantId(),
                artWeichtAb(dokument, vorher, jetzt) ? jetzt.typ() : dort.typ(),
                danach(KettenStand::nummer, vorher, jetzt, dort.nummer(), werteGesperrt),
                danach(KettenStand::datum, vorher, jetzt, dort.datum(), werteGesperrt),
                danach(KettenStand::brutto, vorher, jetzt, dort.brutto(), werteGesperrt), jetzt.bruttoVoll());
    }

    /**
     * Ändert dieses Speichern etwas, woran man das Papier erkennt? Nur dann wird erneut nach Doppeln gesucht. Beim
     * Mischbon zählt auch der volle Betrag, obwohl er nicht am Dokument steht.
     */
    static boolean merkmaleAendernSich(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt,
                                       boolean werteGesperrt) {
        return lieferantWeichtAb(dokument, vorher, jetzt) || artWeichtAb(dokument, vorher, jetzt)
                || !werteGesperrt && (nummerWeichtAb(dokument, vorher, jetzt)
                || dokument.getGeschaeftsdaten() != null
                && (weichtAb(KettenStand::datum, vorher, jetzt, dokument.getGeschaeftsdaten().getDokumentDatum())
                || weichtAb(KettenStand::brutto, vorher, jetzt, dokument.getGeschaeftsdaten().getBetragBrutto()))
                || geaendert(KettenStand::bruttoVoll, vorher, jetzt));
    }

    /**
     * Lieferant und Art, samt dem, was die neue Art für „bezahlt“ und das Vorzeichen bedeutet: Eine Gutschrift steht
     * mit Minus am Dokument, wird sie wieder zur Rechnung, mit Plus. Ein Konto des alten Lieferanten fällt weg.
     */
    static void uebertrageLieferantUndArt(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt) {
        if (lieferantWeichtAb(dokument, vorher, jetzt)) {
            dokument.setLieferant(jetzt.lieferant());
        }
        if (!artWeichtAb(dokument, vorher, jetzt)) {
            return;
        }
        boolean warGutschrift = dokument.getTyp() == LieferantDokumentTyp.GUTSCHRIFT;
        dokument.setTyp(jetzt.typ());
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        if (daten == null) {
            return;
        }
        if (jetzt.typ() == LieferantDokumentTyp.GUTSCHRIFT) {
            daten.setBetragNetto(DokumentBetragsvorzeichen.alsMinderung(daten.getBetragNetto()));
            daten.setBetragBrutto(DokumentBetragsvorzeichen.alsMinderung(daten.getBetragBrutto()));
        } else if (warGutschrift) {
            daten.setBetragNetto(ohneMinus(daten.getBetragNetto()));
            daten.setBetragBrutto(ohneMinus(daten.getBetragBrutto()));
        }
        if (!KettenStand.istZahlbar(jetzt.typ())) {
            daten.nimmBezahltZurueck();
        } else if (daten.istGutschrift()) {
            daten.verwirfGezahltenBetrag();
        } else if (Boolean.TRUE.equals(daten.getBezahlt()) && daten.getTatsaechlichGezahlt() == null) {
            daten.aendereGezahlt(daten.getBetragBrutto());
        }
    }

    static void uebertrageWerte(LieferantDokument dokument, KettenStand vorher, KettenStand jetzt) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        if (daten == null) {
            return;
        }
        BigDecimal alterBrutto = daten.getBetragBrutto();
        BigDecimal alterSkontobetrag = daten.betragMitSkonto();
        LocalDate altesDatum = daten.getDokumentDatum();
        setze(KettenStand::nummer, vorher, jetzt, daten::setDokumentNummer);
        setze(KettenStand::datum, vorher, jetzt, daten::setDokumentDatum);
        setze(KettenStand::netto, vorher, jetzt, daten::setBetragNetto);
        setze(KettenStand::brutto, vorher, jetzt, daten::setBetragBrutto);
        setze(KettenStand::mwstAnteil, vorher, jetzt, daten::setMwstSatz);
        setze(KettenStand::zahlungsart, vorher, jetzt, daten::setZahlungsart);
        ziehGezahltenBetragNach(dokument, alterBrutto, alterSkontobetrag);
        LocalDate neuesDatum = daten.getDokumentDatum();
        boolean datumNeu = altesDatum != null && neuesDatum != null && !altesDatum.equals(neuesDatum);
        if (datumNeu && altesDatum.equals(daten.getBezahltAm())) {
            // Am Tag des Belegs bezahlt: Das gilt auch für das korrigierte Datum.
            daten.setBezahltAm(neuesDatum);
        }
        for (LieferantDokumentProjektAnteil anteil : dokument.getProjektAnteile()) {
            berechneAnteil(anteil, daten);
            if (datumNeu && Objects.equals(altesDatum.getYear(), anteil.getStreckungStartJahr())) {
                anteil.setStreckungStartJahr(neuesDatum.getYear());
            }
        }
    }

    /**
     * Rechnet einen Kostenanteil am Dokument aus. Feste Beträge gibt man immer ohne Vorzeichen an; mindert das Dokument
     * die Kosten, tut es auch der Anteil.
     */
    static void berechneAnteil(LieferantDokumentProjektAnteil anteil, LieferantGeschaeftsdokument daten) {
        BigDecimal betrag = daten.getBetragNetto() != null ? daten.getBetragNetto() : daten.getBetragBrutto();
        if (betrag != null && betrag.signum() < 0) {
            anteil.setAbsoluterBetrag(DokumentBetragsvorzeichen.alsMinderung(anteil.getAbsoluterBetrag()));
        }
        anteil.berechneAnteil(daten.getBetragNetto(), daten.getBetragBrutto());
    }

    /** War genau der alte Betrag gezahlt (voll oder mit Skonto), gilt jetzt der neue; von Hand Eingetragenes bleibt. */
    private static void ziehGezahltenBetragNach(LieferantDokument dokument, BigDecimal alterBrutto,
                                                BigDecimal alterSkontobetrag) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        if (daten.istGutschrift()) {
            daten.verwirfGezahltenBetrag();
            return;
        }
        BigDecimal gezahlt = daten.getTatsaechlichGezahlt();
        if (gezahlt == null || daten.getBetragBrutto() == null) {
            return;
        }
        if (gleich(gezahlt, alterBrutto)) {
            daten.setTatsaechlichGezahlt(daten.getBetragBrutto());
        } else if (gleich(gezahlt, alterSkontobetrag) && daten.betragMitSkonto() != null) {
            daten.setTatsaechlichGezahlt(daten.betragMitSkonto());
        }
        daten.setMitSkonto(daten.getTatsaechlichGezahlt().compareTo(daten.getBetragBrutto()) < 0);
    }

    private static <W> boolean weichtAb(Function<KettenStand, W> feld, KettenStand vorher, KettenStand jetzt, W dort) {
        return geaendert(feld, vorher, jetzt) && !gleich(feld.apply(jetzt), dort);
    }

    private static <W> W danach(Function<KettenStand, W> feld, KettenStand vorher, KettenStand jetzt, W dort,
                                boolean gesperrt) {
        return !gesperrt && weichtAb(feld, vorher, jetzt, dort) ? feld.apply(jetzt) : dort;
    }

    private static BigDecimal ohneMinus(BigDecimal betrag) {
        return betrag == null ? null : betrag.abs();
    }

    private static <W> void setze(Function<KettenStand, W> feld, KettenStand vorher, KettenStand jetzt,
                                  Consumer<W> setzen) {
        if (geaendert(feld, vorher, jetzt)) {
            setzen.accept(feld.apply(jetzt));
        }
    }

    /**
     * Wechselt die Art zwischen Rechnung und Gutschrift, dreht sich am Beleg nur das Vorzeichen. Das ist kein neuer
     * Betrag, sonst ginge ein am Dokument von Hand korrigierter verloren. Dessen Vorzeichen dreht
     * {@link #uebertrageLieferantUndArt}.
     */
    private static <W> boolean geaendert(Function<KettenStand, W> feld, KettenStand vorher, KettenStand jetzt) {
        W alt = feld.apply(vorher);
        W neu = feld.apply(jetzt);
        boolean nurVorzeichen = vorher.typ() != jetzt.typ() && alt instanceof BigDecimal a
                && neu instanceof BigDecimal b && DokumentMerkmale.gleicherBetrag(a, b);
        return !nurVorzeichen && !gleich(alt, neu);
    }

    private static boolean gleich(Object a, Object b) {
        return a instanceof BigDecimal x && b instanceof BigDecimal y ? x.compareTo(y) == 0 : Objects.equals(a, b);
    }
}
