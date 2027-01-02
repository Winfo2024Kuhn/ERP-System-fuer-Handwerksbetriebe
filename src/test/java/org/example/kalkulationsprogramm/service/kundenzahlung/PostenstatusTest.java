package org.example.kalkulationsprogramm.service.kundenzahlung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Gemeinsamer Weg für jeden Bezahlt-Haken: Der Projektstatus muss sofort nachziehen. */
@ExtendWith(MockitoExtension.class)
class PostenstatusTest {

    @Mock private AusgangsGeschaeftsDokumentRepository dokumentRepository;
    @Mock private ProjektRepository projektRepository;
    @Mock private AnfrageRepository anfrageRepository;
    @Mock private ProjektDokumentRepository projektDokumentRepository;

    private Postenstatus status;

    @BeforeEach
    void setUp() {
        status = new Postenstatus(projektDokumentRepository, new ProjektpreisService(dokumentRepository,
                projektRepository, anfrageRepository, projektDokumentRepository));
    }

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

        status.setzeBezahlt(posten, true);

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

        status.setzeBezahlt(posten, false);

        assertThat(posten.isBezahlt()).isFalse();
        verify(projektDokumentRepository).saveAndFlush(posten);
        assertThat(projekt.isBezahlt()).isFalse();
        assertThat(projekt.isAbgeschlossen()).isFalse();
    }

    @Test
    void postenOhneProjektWirdNurGespeichert() {
        ProjektGeschaeftsdokument posten = offenerPosten(null, false);

        status.setzeBezahlt(posten, true);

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
