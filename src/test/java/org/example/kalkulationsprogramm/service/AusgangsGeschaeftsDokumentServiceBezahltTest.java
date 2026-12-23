package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LeistungRepository;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AusgangsGeschaeftsDokumentServiceBezahltTest {

    @Mock
    private AusgangsGeschaeftsDokumentRepository dokumentRepository;


    @Mock
    private ProjektRepository projektRepository;

    @Mock
    private AnfrageRepository anfrageRepository;

    @Mock
    private KundeRepository kundeRepository;

    @Mock
    private FrontendUserProfileRepository frontendUserProfileRepository;

    @Mock
    private LeistungRepository leistungRepository;

    @Mock
    private ProduktkategorieRepository produktkategorieRepository;

    @Mock
    private ProjektDokumentRepository projektDokumentRepository;

    @Mock
    private ZeitbuchungRepository zeitbuchungRepository;

    @Mock
    private AusgangsGeschaeftsDokumentAuditService auditService;

    private AusgangsGeschaeftsDokumentService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        service = new AusgangsGeschaeftsDokumentService(
                tempDir.toString(),
                dokumentRepository,
                TestNummern.dokumente(dokumentRepository),
                projektRepository,
                anfrageRepository,
                kundeRepository,
                frontendUserProfileRepository,
                leistungRepository,
                produktkategorieRepository,
                projektDokumentRepository,
                zeitbuchungRepository,
                auditService,
                new ProjektpreisService(dokumentRepository, projektRepository, anfrageRepository,
                        projektDokumentRepository),
                TestSteuer.ermittlung(Steuerart.REGEL, dokumentRepository));
    }

    /**
     * Gemeinsamer Weg für jeden Bezahlt-Haken (Offene-Posten-Center, Barzahlung,
     * Storno einer Barzahlung): Der Projektstatus muss sofort nachziehen.
     */
    @Nested
    class SetzeOffenenPostenBezahlt {

        @Test
        void abhakenDerLetztenRechnungSetztProjektAufBezahltUndBeendet() {
            Projekt projekt = projektMitAngebot(40L, false, false);
            ProjektGeschaeftsdokument posten = offenerPosten(projekt, false);

            when(projektRepository.findById(40L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(40L))
                    .thenReturn(List.of(angebot("1500.00"), gebuchteRechnung("1500.00")));
            when(projektDokumentRepository.existsOffenePostenByProjektId(40L)).thenReturn(false);
            when(projektDokumentRepository.sumBezahlteRechnungenByProjektId(40L))
                    .thenReturn(new BigDecimal("1500.00"));

            service.setzeOffenenPostenBezahlt(posten, true);

            assertThat(posten.isBezahlt()).isTrue();
            verify(projektDokumentRepository).saveAndFlush(posten);
            assertThat(projekt.isBezahlt()).isTrue();
            assertThat(projekt.isAbgeschlossen()).isTrue();
            verify(projektRepository).save(projekt);
        }

        @Test
        void zuruecksetzenNimmtBezahltSofortWiederWeg() {
            // z.B. Storno einer Barzahlung: Die Rechnung ist wieder offen, das Projekt
            // darf nicht weiter "Bezahlt" zeigen.
            Projekt projekt = projektMitAngebot(41L, true, true);
            ProjektGeschaeftsdokument posten = offenerPosten(projekt, true);

            when(projektRepository.findById(41L)).thenReturn(Optional.of(projekt));
            when(dokumentRepository.findByProjektIdOrderByDatumDesc(41L))
                    .thenReturn(List.of(angebot("1500.00"), gebuchteRechnung("1500.00")));
            when(projektDokumentRepository.existsOffenePostenByProjektId(41L)).thenReturn(true);

            service.setzeOffenenPostenBezahlt(posten, false);

            assertThat(posten.isBezahlt()).isFalse();
            verify(projektDokumentRepository).saveAndFlush(posten);
            assertThat(projekt.isBezahlt()).isFalse();
            assertThat(projekt.isAbgeschlossen()).isFalse();
        }

        @Test
        void postenOhneProjektWirdNurGespeichert() {
            ProjektGeschaeftsdokument posten = offenerPosten(null, false);

            service.setzeOffenenPostenBezahlt(posten, true);

            assertThat(posten.isBezahlt()).isTrue();
            verify(projektDokumentRepository).saveAndFlush(posten);
            verifyNoInteractions(projektRepository, dokumentRepository);
        }

        private Projekt projektMitAngebot(Long id, boolean bezahlt, boolean abgeschlossen) {
            Projekt projekt = new Projekt();
            projekt.setId(id);
            projekt.setBruttoPreis(new BigDecimal("1500.00"));
            projekt.setBezahlt(bezahlt);
            projekt.setAbgeschlossen(abgeschlossen);
            return projekt;
        }

        private ProjektGeschaeftsdokument offenerPosten(Projekt projekt, boolean bezahlt) {
            ProjektGeschaeftsdokument posten = new ProjektGeschaeftsdokument();
            posten.setProjekt(projekt);
            posten.setGeschaeftsdokumentart("Rechnung");
            posten.setBruttoBetrag(new BigDecimal("1500.00"));
            posten.setBezahlt(bezahlt);
            return posten;
        }

        private AusgangsGeschaeftsDokument angebot(String betrag) {
            AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
            angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
            angebot.setBetragBrutto(new BigDecimal(betrag));
            angebot.setStorniert(false);
            return angebot;
        }

        private AusgangsGeschaeftsDokument gebuchteRechnung(String betrag) {
            AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
            rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            rechnung.setBetragBrutto(new BigDecimal(betrag));
            rechnung.setStorniert(false);
            rechnung.setGebucht(true);
            return rechnung;
        }
    }
}
