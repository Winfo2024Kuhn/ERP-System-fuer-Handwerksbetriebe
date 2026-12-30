package org.example.kalkulationsprogramm.service.bestelluebersicht;

import static org.mockito.Mockito.mock;

import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.example.kalkulationsprogramm.service.fassung.FassungsKennzeichen;
import org.example.kalkulationsprogramm.service.fassung.FassungsVorschlagService;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftVorschlagService;

/** Für Tests der Bestellübersicht: Fassungen werden echt eingetragen, Fragen und Vorschläge kommen keine. */
public final class KettenHinweiseOhneVorschlag {

    private KettenHinweiseOhneVorschlag() {
    }

    public static KettenHinweise hinweise() {
        return new KettenHinweise(new FassungsKennzeichen(mock(LieferantDokumentErsetzungRepository.class)),
                mock(FassungsVorschlagService.class), mock(GutschriftVorschlagService.class));
    }
}
