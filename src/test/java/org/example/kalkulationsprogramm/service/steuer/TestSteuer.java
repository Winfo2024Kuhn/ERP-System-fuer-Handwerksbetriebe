package org.example.kalkulationsprogramm.service.steuer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AusgangsDokumentStandRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;

/** Echte Steuer-Bausteine über nachgebauten Tabellen, für Tests, die sie nur mitbenutzen. */
public final class TestSteuer {

    private TestSteuer() {
    }

    /** Firmeneinstellung {@code art}, keine gespeicherten Dokumente. */
    public static SteuerartErmittlung ermittlung(Steuerart art) {
        return ermittlung(art, mock(AusgangsGeschaeftsDokumentRepository.class));
    }

    public static SteuerartErmittlung ermittlung(Steuerart art, AusgangsGeschaeftsDokumentRepository dokumente) {
        Firmeninformation firma = new Firmeninformation();
        firma.setKleinunternehmer(art == Steuerart.KLEINUNTERNEHMER);
        FirmeninformationRepository firmen = mock(FirmeninformationRepository.class);
        lenient().when(firmen.findFirmeninformation()).thenReturn(Optional.of(firma));
        return new SteuerartErmittlung(firmen, dokumente, mock(AusgangsDokumentStandRepository.class));
    }

    /** Nettopreise ohne Dokumente: Es gilt der Satz der Firmeneinstellung {@code art}. */
    public static Nettopreise nettopreise(Steuerart art) {
        AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
        lenient().when(dokumente.findePreisDokumenteJeProjekt(any())).thenReturn(List.of());
        lenient().when(dokumente.findePreisDokumenteJeAnfrage(any())).thenReturn(List.of());
        return new Nettopreise(dokumente, ermittlung(art, dokumente));
    }
}
