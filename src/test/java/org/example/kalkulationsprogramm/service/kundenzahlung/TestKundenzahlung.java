package org.example.kalkulationsprogramm.service.kundenzahlung;

import static org.mockito.Mockito.mock;

import java.time.Clock;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.mapper.ProjektDokumentMapper;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.KundenzahlungProtokollRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;

/** Echte Zahlungsdienste über nachgebauten Tabellen, für Tests, die sie nur mitbenutzen. */
public final class TestKundenzahlung {

    private TestKundenzahlung() {
    }

    public static KundenzahlungService service(ProjektDokumentRepository posten,
            KundenzahlungProtokollRepository protokoll) {
        AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
        return new KundenzahlungService(posten, mock(FrontendUserProfileRepository.class),
                new Postenstatus(posten, mock(ProjektpreisService.class)),
                new Nettoanteile(dokumente, TestSteuer.ermittlung(Steuerart.REGEL, dokumente)),
                new Zahlungsprotokoll(dokumente, mock(AusgangsGeschaeftsDokumentAuditService.class), protokoll),
                mock(ProjektDokumentMapper.class), Clock.system(TelefonKonfiguration.ZEITZONE));
    }

    public static Gutschriftverrechnung gutschriften(ProjektDokumentRepository posten,
            AusgangsGeschaeftsDokumentRepository dokumente, ProjektpreisService projektpreise) {
        return new Gutschriftverrechnung(posten, mock(FrontendUserProfileRepository.class),
                new Postenstatus(posten, projektpreise),
                new Nettoanteile(dokumente, TestSteuer.ermittlung(Steuerart.REGEL, dokumente)),
                new Zahlungsprotokoll(dokumente, mock(AusgangsGeschaeftsDokumentAuditService.class),
                        mock(KundenzahlungProtokollRepository.class)));
    }
}
