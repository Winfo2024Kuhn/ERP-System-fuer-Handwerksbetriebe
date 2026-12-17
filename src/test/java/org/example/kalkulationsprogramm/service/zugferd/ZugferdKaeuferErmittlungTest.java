package org.example.kalkulationsprogramm.service.zugferd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.junit.jupiter.api.Test;

class ZugferdKaeuferErmittlungTest {

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final ZugferdKaeuferErmittlung ermittlung = new ZugferdKaeuferErmittlung(dokumente);

    private static Kunde kunde(KundenArt art, String ustIdNr, String leitwegId) {
        Kunde kunde = new Kunde();
        kunde.setName("Stadt Musterstadt");
        kunde.setKundenart(art);
        kunde.setUstIdNr(ustIdNr);
        kunde.setLeitwegId(leitwegId);
        return kunde;
    }

    private void dokument(String nummer, AusgangsGeschaeftsDokument dokument) {
        dokument.setDokumentNummer(nummer);
        given(dokumente.findByDokumentNummer(nummer)).willReturn(Optional.of(dokument));
    }

    @Test
    void oeffentlicherAuftraggeberDesDokumentsLiefertUstIdNrUndLeitwegId() {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setKunde(kunde(KundenArt.OEFFENTLICH, "DE123456789", "991-33333TEST-33"));
        dokument("2026/12/00001", dok);

        ZugferdKaeufer kaeufer = ermittlung.fuerDokumentnummer(" 2026/12/00001 ");

        assertThat(kaeufer.ustIdNr()).isEqualTo("DE123456789");
        assertThat(kaeufer.leitwegId()).isEqualTo("991-33333TEST-33");
    }

    @Test
    void firmaLiefertNurUstIdNr() {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setKunde(kunde(KundenArt.FIRMA, "DE123456789", "991-33333TEST-33"));
        dokument("2026/12/00002", dok);

        ZugferdKaeufer kaeufer = ermittlung.fuerDokumentnummer("2026/12/00002");

        assertThat(kaeufer.ustIdNr()).isEqualTo("DE123456789");
        assertThat(kaeufer.leitwegId()).isNull();
    }

    @Test
    void privatkundeLiefertNichts() {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setKunde(kunde(KundenArt.PRIVAT, "DE123456789", "991-33333TEST-33"));
        dokument("2026/12/00003", dok);

        assertThat(ermittlung.fuerDokumentnummer("2026/12/00003")).isEqualTo(ZugferdKaeufer.KEINE);
    }

    @Test
    void ohneKundeAmDokumentZaehltDerKundeDesProjekts() {
        Projekt projekt = new Projekt();
        projekt.setKundenId(kunde(KundenArt.FIRMA, "ATU12345678", null));
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setProjekt(projekt);
        dokument("2026/12/00004", dok);

        assertThat(ermittlung.fuerDokumentnummer("2026/12/00004").ustIdNr()).isEqualTo("ATU12345678");
    }

    @Test
    void ohneKundeUndProjektZaehltDerKundeDerAnfrage() {
        Anfrage anfrage = new Anfrage();
        anfrage.setKunde(kunde(KundenArt.OEFFENTLICH, null, "08111000-33"));
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setAnfrage(anfrage);
        dokument("2026/12/00005", dok);

        ZugferdKaeufer kaeufer = ermittlung.fuerDokumentnummer("2026/12/00005");

        assertThat(kaeufer.ustIdNr()).isNull();
        assertThat(kaeufer.leitwegId()).isEqualTo("08111000-33");
    }

    @Test
    void unbekanntesDokumentOderOhneKundeLiefertNichts() {
        given(dokumente.findByDokumentNummer(any())).willReturn(Optional.empty());
        assertThat(ermittlung.fuerDokumentnummer("'; DROP TABLE kunde; --")).isEqualTo(ZugferdKaeufer.KEINE);

        dokument("2026/12/00006", new AusgangsGeschaeftsDokument());
        assertThat(ermittlung.fuerDokumentnummer("2026/12/00006")).isEqualTo(ZugferdKaeufer.KEINE);
    }

    @Test
    void ohneNummerKeineAbfrage() {
        assertThat(ermittlung.fuerDokumentnummer(null)).isEqualTo(ZugferdKaeufer.KEINE);
        assertThat(ermittlung.fuerDokumentnummer("  ")).isEqualTo(ZugferdKaeufer.KEINE);
        verify(dokumente, never()).findByDokumentNummer(any());
    }

    @Test
    void ungueltigeGespeicherteWerteGehenNichtInDieRechnung() {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setKunde(kunde(KundenArt.OEFFENTLICH, "DE1", "08111000-34"));
        dokument("2026/12/00007", dok);

        assertThat(ermittlung.fuerDokumentnummer("2026/12/00007")).isEqualTo(ZugferdKaeufer.KEINE);
    }
}
