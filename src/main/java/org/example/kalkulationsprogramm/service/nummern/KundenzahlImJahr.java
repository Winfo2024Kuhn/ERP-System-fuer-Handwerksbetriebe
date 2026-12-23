package org.example.kalkulationsprogramm.service.nummern;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernKundenzahl;
import org.example.kalkulationsprogramm.repository.NummernKundenzahlRepository;
import org.example.kalkulationsprogramm.repository.NummernRegelRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * „Kunde im Jahr“ ({KJ}): Der erste Kunde des Jahres ist 1, der nächste neue 2 …, und jeder behält seine
 * Zahl. Bei Aufträgen gilt mit, was schon in vorhandenen Auftragsnummern des Jahres steht – so behält beim
 * Umstellen mitten im Jahr jeder Kunde seine Zahl. Kein eigenes {@code @Transactional}: läuft in der
 * Transaktion, die den Auftrag bzw. das Dokument speichert.
 */
@Component
@RequiredArgsConstructor
class KundenzahlImJahr {

    private final NummernKundenzahlRepository kundenzahlRepository;
    private final NummernRegelRepository regelRepository;
    private final AuftragsnummernBestand bestand;

    /** Feste Zahl des Kunden; ein neuer Kunde bekommt die nächste freie und behält sie. */
    long vergib(NummernBereich bereich, int jahr, long kundeId) {
        Optional<Long> vorhanden = kundenzahlRepository.findeZahl(bereich, jahr, kundeId);
        if (vorhanden.isPresent()) {
            return vorhanden.get();
        }
        // Ab hier einer nach dem anderen: Wer gewartet hat, sieht danach die Zahl des anderen.
        regelRepository.sperre(bereich);
        return kundenzahlRepository.findeZahl(bereich, jahr, kundeId).orElseGet(() -> {
            NummernKundenzahl neu = new NummernKundenzahl();
            neu.setBereich(bereich);
            neu.setJahr(jahr);
            neu.setKundeId(kundeId);
            neu.setZahl(ermittle(bereich, jahr, kundeId));
            return kundenzahlRepository.saveAndFlush(neu).getZahl();
        });
    }

    /** Dieselbe Zahl, ohne sie festzuhalten. */
    long voraussichtlich(NummernBereich bereich, int jahr, long kundeId) {
        return kundenzahlRepository.findeZahl(bereich, jahr, kundeId).orElseGet(() -> ermittle(bereich, jahr, kundeId));
    }

    /** Nächste freie Zahl für einen Kunden, der dieses Jahr noch keine hat. */
    long naechsteFreie(NummernBereich bereich, int jahr) {
        long hoechste = kundenzahlRepository.findeHoechste(bereich, jahr).orElse(0L);
        return Math.max(hoechste, bereich == NummernBereich.AUFTRAG ? bestand.hoechsteKundenzahl(jahr) : 0) + 1;
    }

    private long ermittle(NummernBereich bereich, int jahr, long kundeId) {
        if (bereich == NummernBereich.AUFTRAG) {
            Optional<AuftragsnummernBestand.Stand> stand =
                    AuftragsnummernBestand.stand(bestand.nummernDesKunden(kundeId, jahr));
            if (stand.isPresent()) {
                return stand.get().kundenzahl();
            }
        }
        return naechsteFreie(bereich, jahr);
    }
}
