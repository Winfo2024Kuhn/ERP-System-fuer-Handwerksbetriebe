package org.example.kalkulationsprogramm.service.nummern;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernRegel;
import org.example.kalkulationsprogramm.repository.NummernRegelRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Liest die geltende Regel eines Nummernkreises; ohne gespeicherte Zeile gilt die ausgelieferte. */
@Component
@RequiredArgsConstructor
public class NummernRegeln {

    private final NummernRegelRepository regelRepository;

    public NummernRegelWerte geltende(NummernBereich bereich) {
        return regelRepository.findById(bereich).map(NummernRegeln::werte)
                .orElseGet(() -> NummernRegelWerte.auslieferung(bereich));
    }

    static NummernRegelWerte werte(NummernRegel regel) {
        Map<AusgangsGeschaeftsDokumentTyp, String> praefixe = new EnumMap<>(AusgangsGeschaeftsDokumentTyp.class);
        praefixe.putAll(regel.getDokumentPraefixe());
        return new NummernRegelWerte(regel.getBereich(), regel.getFormat(), regel.getMuster(), regel.getPraefix(),
                regel.getSuffix(), regel.getZaehltNeu(), regel.getZaehltJe(), regel.getErsteZahl(),
                regel.isFolgedokumenteUebernehmen(), Collections.unmodifiableMap(praefixe));
    }

    static void uebernimm(NummernRegel regel, NummernRegelWerte werte) {
        regel.setBereich(werte.bereich());
        regel.setFormat(werte.format());
        regel.setMuster(werte.muster());
        regel.setPraefix(werte.praefix());
        regel.setSuffix(werte.suffix());
        regel.setZaehltNeu(werte.zaehltNeu());
        regel.setZaehltJe(werte.zaehltJe());
        regel.setErsteZahl(werte.ersteZahl());
        regel.setFolgedokumenteUebernehmen(werte.folgedokumenteUebernehmen());
        regel.getDokumentPraefixe().putAll(werte.dokumentPraefixe());
    }
}
