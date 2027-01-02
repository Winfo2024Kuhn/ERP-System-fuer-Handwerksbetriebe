package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.util.Comparator;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.DokumentBetragsvorzeichen;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Derselbe Beleg liegt zweimal vor (PDF und XML) oder wird erneut ausgelesen: findet den Partner und
 * entscheidet, welche Werte gelten.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BelegPartnerAbgleich {

    private final LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    private final LieferantDokumentPositionService positionService;

    /**
     * Geschäftsdaten eines ANDEREN Dokuments desselben Lieferanten mit gleicher Belegnummer
     * und passendem Belegtyp (z. B. die XML zur PDF derselben Rechnung), sonst {@code null}.
     */
    public LieferantGeschaeftsdokument findePartnerMitGleicherNummer(LieferantDokument dokument,
            LieferantGeschaeftsdokument neu) {
        String nummer = neu.getDokumentNummer();
        if (nummer == null || nummer.isBlank()) {
            return null;
        }
        // Im KI-Zweig steht der Dokumenttyp hier oft noch nicht fest – dann zählt der erkannte.
        LieferantDokumentTyp eigenerTyp = BelegArt.istOffen(dokument.getTyp()) ? neu.getDetectedTyp() : dokument.getTyp();
        return lieferantGeschaeftsdokumentRepository
                .findByLieferantIdAndDokumentNummer(dokument.getLieferant().getId(), nummer).stream()
                .filter(gd -> !dokument.getId().equals(gd.getId()))
                // Nur denselben Beleg abgleichen: ein Werkstoffzeugnis, dessen Nummer
                // zufällig einem Lieferschein gleicht, darf dessen Daten nicht überschreiben.
                .filter(gd -> gleicherBelegTyp(eigenerTyp, gd))
                // Eine geänderte AB mit gleicher Nummer ist ein eigener Beleg: Sie darf den alten nicht überschreiben.
                .filter(gd -> !FassungsVergleich.istAndereFassung(FassungsVergleich.Stand.von(eigenerTyp, neu, null),
                        FassungsVergleich.Stand.von(gd.getDokument() == null ? null : gd.getDokument().getTyp(), gd,
                                null)))
                // Bei mehreren Treffern immer derselbe (der älteste)
                .min(Comparator.comparing(LieferantGeschaeftsdokument::getId))
                .orElse(null);
    }

    /** Überträgt die gesetzten Kopfdaten (Datum, Beträge, Zahlungsziel, Nummern) von {@code quelle} auf {@code ziel}. */
    public static void uebernimmKopfdaten(LieferantGeschaeftsdokument quelle, LieferantGeschaeftsdokument ziel) {
        Feldwerte.uebernimmWennGesetzt(quelle.getDokumentDatum(), ziel::setDokumentDatum);
        Feldwerte.uebernimmWennGesetzt(quelle.getBetragNetto(), ziel::setBetragNetto);
        Feldwerte.uebernimmWennGesetzt(quelle.getBetragBrutto(), ziel::setBetragBrutto);
        Feldwerte.uebernimmWennGesetzt(quelle.getZahlungsziel(), ziel::setZahlungsziel);
        Feldwerte.uebernimmWennGesetzt(quelle.getBestellnummer(), ziel::setBestellnummer);
        Feldwerte.uebernimmWennGesetzt(quelle.getReferenzNummer(), ziel::setReferenzNummer);
    }

    /**
     * Darf ein Dokument vom Typ {@code eigenerTyp} seine Daten mit {@code bestehendes}
     * (gleiche Nummer) abgleichen? Ja, solange der Typ noch offen ist (PDF+XML-Paar
     * derselben Rechnung, Typ wird erst erkannt) oder beide Dokumente denselben Typ haben.
     */
    static boolean gleicherBelegTyp(LieferantDokumentTyp eigenerTyp, LieferantGeschaeftsdokument bestehendes) {
        if (BelegArt.istOffen(eigenerTyp)) {
            return true;
        }
        LieferantDokument anderes = bestehendes.getDokument();
        return anderes == null || anderes.getTyp() == null || anderes.getTyp() == eigenerTyp;
    }

    /**
     * Hängt ein frisches, loses Ergebnis (KI oder E-Rechnung) an sein Dokument. Hat das Dokument schon
     * Geschäftsdaten (erneute Analyse), werden diese aktualisiert statt ein zweites
     * Objekt mit derselben ID anzulegen:
     * <ul>
     * <li>Datenfelder, die die KI diesmal nicht liefert, behalten ihren alten Wert.</li>
     * <li>Zahlungs- und Freigabestand bleibt unverändert – auch wenn die KI diesmal
     * „bereits gezahlt“ erkennt (ein von Hand entfernter Haken bleibt draußen).
     * {@code verifiziert} bleibt (die KI verifiziert nie).</li>
     * <li>Die Prüfmarke folgt dem neuen Ergebnis: vollständig erkannt → keine Prüfung.</li>
     * <li>Ein fehlgeschlagener KI-Aufruf und Daten aus ZUGFeRD/XML lassen den Bestand
     * samt Positionen unverändert.</li>
     * <li>Eine E-Rechnung ersetzt Nummer, Datum und Brutto immer, den Rest nur mit Wert ({@link #uebernimmERechnung}).</li>
     * <li>Von Hand geprüfte Angaben bleiben ganz stehen, auch leere ({@link #bindeAnGeprueftes}).</li>
     * </ul>
     */
    public static LieferantGeschaeftsdokument bindeAnDokument(LieferantDokument dokument, LieferantGeschaeftsdokument neu) {
        LieferantGeschaeftsdokument bestehendes = dokument.getGeschaeftsdaten();
        if (bestehendes == null) {
            neu.setDokument(dokument);
            return neu;
        }
        if (bestehendes.istVonHandGeprueft()) {
            return bindeAnGeprueftes(bestehendes, neu);
        }
        if (neu.stammtAusERechnung()) {
            return uebernimmERechnung(bestehendes, neu);
        }
        if (istKiFehlschlag(neu) || bestehendes.stammtAusERechnung()) {
            // Der erkannte Typ hilft trotzdem bei einem noch offenen Dokumenttyp.
            bestehendes.setDetectedTyp(neu.getDetectedTyp());
            bestehendes.setAusgelesenePositionen(null);
            return bestehendes;
        }
        Feldwerte.uebernimmWennGesetzt(neu.getDokumentNummer(), bestehendes::setDokumentNummer);
        Feldwerte.uebernimmWennGesetzt(neu.getDokumentDatum(), bestehendes::setDokumentDatum);
        Feldwerte.uebernimmWennGesetzt(neu.getBetragNetto(), bestehendes::setBetragNetto);
        Feldwerte.uebernimmWennGesetzt(neu.getBetragBrutto(), bestehendes::setBetragBrutto);
        Feldwerte.uebernimmWennGesetzt(neu.getMwstSatz(), bestehendes::setMwstSatz);
        Feldwerte.uebernimmWennGesetzt(neu.getLiefertermin(), bestehendes::setLiefertermin);
        Feldwerte.uebernimmWennGesetzt(neu.getBestellnummer(), bestehendes::setBestellnummer);
        Feldwerte.uebernimmWennGesetzt(neu.getReferenzNummer(), bestehendes::setReferenzNummer);
        Feldwerte.uebernimmWennGesetzt(neu.getZahlungsziel(), bestehendes::setZahlungsziel);
        Feldwerte.uebernimmWennGesetzt(neu.getZahlungsart(), bestehendes::setZahlungsart);
        Feldwerte.uebernimmWennGesetzt(neu.getSkontoTage(), bestehendes::setSkontoTage);
        Feldwerte.uebernimmWennGesetzt(neu.getSkontoProzent(), bestehendes::setSkontoProzent);
        Feldwerte.uebernimmWennGesetzt(neu.getNettoTage(), bestehendes::setNettoTage);
        Feldwerte.uebernimmWennGesetzt(neu.getAiRawJson(), bestehendes::setAiRawJson);
        Feldwerte.uebernimmWennGesetzt(neu.getAiConfidence(), bestehendes::setAiConfidence);
        Feldwerte.uebernimmWennGesetzt(neu.getAnalysiertAm(), bestehendes::setAnalysiertAm);
        Feldwerte.uebernimmWennGesetzt(neu.getDatenquelle(), bestehendes::setDatenquelle);
        Feldwerte.uebernimmWennGesetzt(neu.getManuellePruefungErforderlich(), bestehendes::setManuellePruefungErforderlich);
        bestehendes.setDetectedTyp(neu.getDetectedTyp());
        bestehendes.setAusgelesenePositionen(neu.getAusgelesenePositionen());
        return bestehendes;
    }

    /** ZUGFeRD ohne Datum oder Brutto leert diese Felder, eine reine XML nicht. Zahlungsstand und Prüfmarke bleiben. */
    private static LieferantGeschaeftsdokument uebernimmERechnung(LieferantGeschaeftsdokument bestehendes,
            LieferantGeschaeftsdokument neu) {
        bestehendes.setDokumentNummer(neu.getDokumentNummer());
        if ("ZUGFERD".equals(neu.getDatenquelle())) {
            bestehendes.setDokumentDatum(null);
            bestehendes.setBetragBrutto(null);
        }
        uebernimmKopfdaten(neu, bestehendes);
        Feldwerte.uebernimmWennGesetzt(neu.getMwstSatz(), bestehendes::setMwstSatz);
        Feldwerte.uebernimmWennGesetzt(neu.getSkontoTage(), bestehendes::setSkontoTage);
        Feldwerte.uebernimmWennGesetzt(neu.getSkontoProzent(), bestehendes::setSkontoProzent);
        Feldwerte.uebernimmWennGesetzt(neu.getNettoTage(), bestehendes::setNettoTage);
        bestehendes.setAiConfidence(neu.getAiConfidence());
        bestehendes.setAnalysiertAm(neu.getAnalysiertAm());
        bestehendes.setDatenquelle(neu.getDatenquelle());
        bestehendes.setVerifiziert(neu.getVerifiziert());
        bestehendes.setDetectedTyp(neu.getDetectedTyp());
        bestehendes.setAusgelesenePositionen(neu.getAusgelesenePositionen());
        return bestehendes;
    }

    /** Nur die Positionen und die rohe KI-Antwort (Kommission, weitere Nummern) kommen dazu, sonst bleibt alles. */
    private static LieferantGeschaeftsdokument bindeAnGeprueftes(LieferantGeschaeftsdokument geprueft,
            LieferantGeschaeftsdokument neu) {
        boolean positionenBleiben = istKiFehlschlag(neu)
                || geprueft.stammtAusERechnung() && !neu.stammtAusERechnung();
        geprueft.setAusgelesenePositionen(positionenBleiben ? null : neu.getAusgelesenePositionen());
        if (!positionenBleiben) {
            Feldwerte.uebernimmWennGesetzt(neu.getAiRawJson(), geprueft::setAiRawJson);
            Feldwerte.uebernimmWennGesetzt(neu.getAnalysiertAm(), geprueft::setAnalysiertAm);
        }
        return geprueft;
    }

    private static boolean istKiFehlschlag(LieferantGeschaeftsdokument gd) {
        String quelle = gd.getDatenquelle();
        return "AI_FAILED".equals(quelle) || "AI_PARSE_FAILED".equals(quelle) || "AI_ERROR".equals(quelle);
    }

    /**
     * Speichert den Partner, der eben die verlässlicheren ZUGFeRD/XML-Kopfdaten bekommen hat.
     * Die Beträge einer Gutschrift werden dabei wie beim eigenen Dokument zur Minderung.
     * Seine KI-Positionen werden nur ersetzt, solange noch keine davon einem Projekt oder
     * einer Kostenstelle zugeordnet ist – eine Aufteilung von Hand geht nie verloren.
     */
    public void speichereVerbessertenPartner(LieferantGeschaeftsdokument partner, LieferantDokumentTyp eigenerTyp,
            List<AusgelesenePosition> positionen) {
        LieferantDokumentTyp partnerTyp = partner.getDokument() != null ? partner.getDokument().getTyp() : null;
        LieferantDokumentTyp belegTyp = BelegArt.istOffen(partnerTyp) ? eigenerTyp : partnerTyp;
        DokumentBetragsvorzeichen.normalisiereGutschrift(partner, belegTyp);
        lieferantGeschaeftsdokumentRepository.saveAndFlush(partner);
        positionService.pruefeAufteilung(partner);
        if (positionen == null || !LieferantDokumentPositionService.hatPositionen(partnerTyp)) {
            return;
        }
        boolean aufgeteilt = positionService.findePositionen(partner.getId()).stream()
                .anyMatch(p -> p.istZugeordnet());
        if (aufgeteilt) {
            log.info("Positionen von Dokument {} sind schon aufgeteilt und bleiben unverändert.", partner.getId());
        } else {
            positionService.ersetzePositionen(partner, partnerTyp, positionen);
        }
    }
}
