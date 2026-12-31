package org.example.kalkulationsprogramm.service;

import static org.mockito.Mockito.mock;

import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.fassung.NummernPruefung;

/** Echte Doppelprüfung auf gemockten Tabellen für die Tests des E-Mail-Eingangs. */
final class EmailTestBausteine {

    private EmailTestBausteine() {
    }

    static EmailBelegDoppel doppel(LieferantGeschaeftsdokumentRepository geschaeftsdokumente,
            ERechnungBelegDateien belegDateien, LieferantDokumentRepository dokumente, BelegZuordnungService zuordnung) {
        return new EmailBelegDoppel(new NummernPruefung(geschaeftsdokumente,
                mock(LieferantDokumentPositionRepository.class), mock(org.example.kalkulationsprogramm.service.beleg.DoppelSuche.class)), belegDateien, dokumente, zuordnung);
    }
}
