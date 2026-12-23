package org.example.kalkulationsprogramm.service.steuer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsDokumentStand;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.domain.SteuerartVorschlagGrund;
import org.example.kalkulationsprogramm.repository.AusgangsDokumentStandRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** Fachregel 3 aus Issue #486: Welche Umsatzsteuer bekommt ein Dokument? */
class SteuerartErmittlungTest {

    private final FirmeninformationRepository firmaRepository = mock(FirmeninformationRepository.class);
    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final AusgangsDokumentStandRepository staende = mock(AusgangsDokumentStandRepository.class);
    private final SteuerartErmittlung ermittlung = new SteuerartErmittlung(firmaRepository, dokumente, staende);
    private final List<AusgangsGeschaeftsDokument> alle = new ArrayList<>();

    @BeforeEach
    void setUp() {
        lenient().when(dokumente.findByVorgaengerIdOrderByErstelltAmAsc(anyLong())).thenAnswer(aufruf -> alle.stream()
                .filter(d -> d.getVorgaenger() != null && aufruf.getArgument(0).equals(d.getVorgaenger().getId()))
                .toList());
    }

    private void kleinunternehmer(boolean an) {
        Firmeninformation firma = new Firmeninformation();
        firma.setKleinunternehmer(an);
        when(firmaRepository.findFirmeninformation()).thenReturn(Optional.of(firma));
    }

    private AusgangsGeschaeftsDokument dokument(long id, AusgangsGeschaeftsDokumentTyp typ,
                                                AusgangsGeschaeftsDokument vorgaenger, Steuerart steuerart) {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setId(id);
        dok.setTyp(typ);
        dok.setVorgaenger(vorgaenger);
        dok.wendeSteuerartAn(steuerart);
        alle.add(dok);
        return dok;
    }

    @Test
    void ohneFirmendatenGiltDieRegelbesteuerung() {
        when(firmaRepository.findFirmeninformation()).thenReturn(Optional.empty());
        assertThat(ermittlung.aktuell()).isEqualTo(Steuerart.REGEL);
    }

    @Test
    void neuesDokumentFolgtDerEinstellung() {
        kleinunternehmer(true);
        assertThat(ermittlung.fuerNeuesDokument(null)).isEqualTo(Steuerart.KLEINUNTERNEHMER);
    }

    @Test
    void rechnungAusAltemAngebotBekommtDieAktuelleEinstellung() {
        kleinunternehmer(true);
        var angebot = dokument(1, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, Steuerart.REGEL);
        dokument(2, AusgangsGeschaeftsDokumentTyp.RECHNUNG, angebot, Steuerart.REGEL); // nur Entwurf
        assertThat(ermittlung.fuerNeuesDokument(angebot)).isEqualTo(Steuerart.KLEINUNTERNEHMER);
    }

    @Test
    void gestellteRechnungImVorgangBestimmtDieSteuerart_auchUeberAngebotUndAb() {
        kleinunternehmer(true);
        var angebot = dokument(1, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, Steuerart.REGEL);
        var ab = dokument(2, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, angebot, Steuerart.REGEL);
        var abschlag = dokument(3, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, angebot, Steuerart.REGEL);
        abschlag.setGebucht(true);
        assertThat(ermittlung.fuerNeuesDokument(ab)).isEqualTo(Steuerart.REGEL);
        assertThat(ermittlung.fuerNeuesDokument(angebot)).isEqualTo(Steuerart.REGEL);

        abschlag.setStorniert(true);
        assertThat(ermittlung.fuerNeuesDokument(ab)).isEqualTo(Steuerart.KLEINUNTERNEHMER);
    }

    @Test
    void gespeichertesDokumentGewinntVorAnfrageUndEinstellung() {
        kleinunternehmer(true);
        var rechnung = dokument(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, Steuerart.REGEL);
        when(dokumente.findByDokumentNummer("RE-2026-0001")).thenReturn(Optional.of(rechnung));

        assertThat(ermittlung.fuerDokumentnummer("RE-2026-0001", Steuerart.KLEINUNTERNEHMER))
                .isEqualTo(DokumentSteuer.fuer(Steuerart.REGEL));
        assertThat(ermittlung.fuerDokumentnummer("ENTWURF", Steuerart.REGEL).steuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(ermittlung.fuerDokumentnummer(" ", null).steuerart()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
        assertThat(ermittlung.fuerDokumentnummer(null, null).steuerart()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
    }

    @Test
    void vorschlagNurFuerBearbeitbareAbweichendeDokumente() {
        kleinunternehmer(true);
        var angebot = dokument(1, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, Steuerart.REGEL);
        assertThat(ermittlung.umstellung(angebot).vorschlag()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
        assertThat(ermittlung.umstellung(angebot).sperrgrund()).isNull();

        var passend = dokument(2, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, Steuerart.KLEINUNTERNEHMER);
        assertThat(ermittlung.umstellung(passend).vorschlag()).isNull();

        angebot.setDigitalAngenommen(true);
        assertThat(ermittlung.umstellung(angebot).vorschlag()).isNull();
    }

    @Test
    void altbestandBehaeltSeinenSatz() {
        var rechnung = dokument(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, Steuerart.REGEL);
        rechnung.setMwstSatz(new BigDecimal("0.1600"));
        when(dokumente.findByDokumentNummer("RE-2020-0001")).thenReturn(Optional.of(rechnung));

        assertThat(ermittlung.fuerDokumentnummer("RE-2020-0001", null).satz()).isEqualByComparingTo("0.16");
    }

    @Test
    void stornoUndGutschriftLassenSichNichtUmstellen() {
        kleinunternehmer(true);
        var original = dokument(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, Steuerart.REGEL);
        var gutschrift = dokument(2, AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, original, Steuerart.REGEL);
        var storno = dokument(3, AusgangsGeschaeftsDokumentTyp.STORNO, original, Steuerart.REGEL);

        assertUmstellung(gutschrift, null, null, null);
        assertUmstellung(storno, null, null, null);
    }

    @Test
    void ersatzrechnungUebernimmtDasOriginalUndLaesstSichUmstellen() {
        kleinunternehmer(true);
        var original = dokument(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, Steuerart.REGEL);
        original.setGebucht(true);
        original.setStorniert(true);
        var ersatz = dokument(4, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, Steuerart.KLEINUNTERNEHMER);
        ersatz.setErsatzFuer(original);

        ermittlung.setzeFuerNeues(ersatz);

        assertThat(ersatz.getSteuerart()).isEqualTo(Steuerart.REGEL);
        assertUmstellung(ersatz, Steuerart.KLEINUNTERNEHMER, SteuerartVorschlagGrund.ERSATZRECHNUNG, null);
    }

    @Test
    void bindendeRechnungGehtVorFirmeneinstellungUndErsatzrechnung() {
        kleinunternehmer(true);
        var ab = dokument(1, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, Steuerart.REGEL);
        dokument(2, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, Steuerart.REGEL).setGebucht(true);
        var schluss = dokument(3, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, ab, Steuerart.KLEINUNTERNEHMER);

        // Nicht die Firmeneinstellung, aber die Steuer der schon gestellten Rechnung
        assertUmstellung(schluss, Steuerart.REGEL, SteuerartVorschlagGrund.VORGANG, null);
        schluss.setErsatzFuer(ab);
        assertUmstellung(schluss, Steuerart.REGEL, SteuerartVorschlagGrund.VORGANG, null);
    }

    @Test
    void buchbarNurMitDerSteuerDesVorgangs() {
        kleinunternehmer(true);
        var ab = dokument(1, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, Steuerart.REGEL);
        var abschlag = dokument(2, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, Steuerart.REGEL);
        abschlag.setMwstSatz(new BigDecimal("0.16")); // anderer Satz, gleiche Steuerart: kein Konflikt
        var schluss = dokument(3, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, ab, Steuerart.KLEINUNTERNEHMER);
        assertThatCode(() -> ermittlung.pruefeBuchbar(schluss)).doesNotThrowAnyException();

        abschlag.setGebucht(true);
        assertThatThrownBy(() -> ermittlung.pruefeBuchbar(schluss))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(400);
                    assertThat(e.getReason()).isEqualTo("In diesem Auftrag gibt es schon eine Rechnung mit anderer "
                            + "Umsatzsteuer. Stell die Umsatzsteuer erst um.");
                });
        schluss.wendeSteuerartAn(Steuerart.REGEL);
        assertThatCode(() -> ermittlung.pruefeBuchbar(schluss)).doesNotThrowAnyException();
    }

    @Test
    void stornoGutschriftUndAuftragsbestaetigungPrueftDasBuchenNicht() {
        var ab = dokument(1, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, Steuerart.KLEINUNTERNEHMER);
        var abschlag = dokument(2, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, Steuerart.REGEL);
        abschlag.setGebucht(true);

        for (var frei : List.of(ab, dokument(3, AusgangsGeschaeftsDokumentTyp.STORNO, abschlag, Steuerart.KLEINUNTERNEHMER),
                dokument(4, AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, abschlag, Steuerart.KLEINUNTERNEHMER))) {
            assertThatCode(() -> ermittlung.pruefeBuchbar(frei)).doesNotThrowAnyException();
        }
    }

    private void assertUmstellung(AusgangsGeschaeftsDokument dok, Steuerart vorschlag, SteuerartVorschlagGrund grund,
                                  String sperrgrund) {
        assertThat(ermittlung.umstellung(dok))
                .extracting(SteuerartErmittlung.Umstellung::vorschlag, SteuerartErmittlung.Umstellung::grund,
                        SteuerartErmittlung.Umstellung::sperrgrund)
                .containsExactly(vorschlag, grund, sperrgrund);
    }

    @Test
    void sperrgrundWennImVorgangSchonAndersAbgerechnetWurde() {
        kleinunternehmer(true);
        var ab = dokument(1, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null, Steuerart.REGEL);
        dokument(2, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, Steuerart.REGEL).setGebucht(true);
        var schluss = dokument(3, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, ab, Steuerart.REGEL);

        assertUmstellung(schluss, Steuerart.KLEINUNTERNEHMER, SteuerartVorschlagGrund.FIRMENEINSTELLUNG,
                "In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer. "
                        + "Klär das bitte mit deinem Steuerberater.");
        assertThat(ermittlung.umstellung(ab).sperrgrund()).isNotNull();
    }

    @Test
    void ausdruckEinesStandsNimmtDessenSteuerart() {
        var dok = dokument(7, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, Steuerart.KLEINUNTERNEHMER);
        when(dokumente.findByDokumentNummer("AN-1")).thenReturn(Optional.of(dok));
        AusgangsDokumentStand stand = new AusgangsDokumentStand();
        stand.setSteuerart(Steuerart.REGEL);
        stand.setMwstSatz(new BigDecimal("0.16"));
        when(staende.findByIdAndDokumentId(3L, 7L)).thenReturn(Optional.of(stand));

        assertThat(ermittlung.fuerAusdruck("AN-1", 3L, null))
                .isEqualTo(new DokumentSteuer(Steuerart.REGEL, new BigDecimal("0.16")));
        assertThat(ermittlung.fuerAusdruck("AN-1", null, Steuerart.REGEL).steuerart())
                .isEqualTo(Steuerart.KLEINUNTERNEHMER);
    }

    @Test
    void fremderStandWirdAbgelehnt() {
        var dok = dokument(7, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, Steuerart.REGEL);
        when(dokumente.findByDokumentNummer("AN-1")).thenReturn(Optional.of(dok));

        for (String nummer : new String[] {"AN-1", "unbekannt", "", null}) {
            assertThatThrownBy(() -> ermittlung.fuerAusdruck(nummer, 99L, Steuerart.REGEL))
                    .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                        assertThat(e.getStatusCode().value()).isEqualTo(400);
                        assertThat(e.getReason()).isEqualTo("Dieser Stand gehört nicht zum Dokument.");
                    });
        }
    }
}
