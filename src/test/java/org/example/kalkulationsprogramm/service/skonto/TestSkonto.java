package org.example.kalkulationsprogramm.service.skonto;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.SkontoModus;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;

/** Echte Skonto-Vorgaben über einer nachgebauten Firmeneinstellung. */
public final class TestSkonto {

    private TestSkonto() {
    }

    /** Auslieferungszustand: Skonto ist ausgeschaltet. */
    public static SkontoVorgaben aus() {
        return vorgaben(SkontoModus.AUS, null, null);
    }

    public static SkontoVorgaben vorgaben(SkontoModus modus, String prozent, Integer tage) {
        Firmeninformation firma = new Firmeninformation();
        firma.setSkontoModus(modus);
        firma.setSkontoProzent(prozent == null ? null : new BigDecimal(prozent));
        firma.setSkontoTage(tage);
        FirmeninformationRepository firmen = mock(FirmeninformationRepository.class);
        lenient().when(firmen.findFirmeninformation()).thenReturn(Optional.of(firma));
        return new SkontoVorgaben(firmen, zusagen(), mock(KundeRepository.class));
    }

    /** Ohne online angenommene Dokumente. */
    public static SkontoZusagen zusagen(DokumentFreigabe... freigaben) {
        DokumentFreigabeRepository repository = mock(DokumentFreigabeRepository.class);
        lenient().when(repository.findByQuelle(any(), any())).thenReturn(List.of(freigaben));
        return new SkontoZusagen(repository);
    }
}
