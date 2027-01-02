package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.domain.SteuerartVorschlagGrund;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AbrechnungsverlaufDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LeistungRepository;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.example.kalkulationsprogramm.service.kundenzahlung.TestKundenzahlung;
import org.example.kalkulationsprogramm.service.skonto.TestSkonto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Umsatzsteuer beim Anlegen, wenn der Betrieb auf Kleinunternehmer umgestellt hat (Issue #486). */
class AusgangsGeschaeftsDokumentServiceSteuerartTest {

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final List<AusgangsGeschaeftsDokument> tabelle = new ArrayList<>();
    private AusgangsGeschaeftsDokumentService service;

    @BeforeEach
    void setUp() {
        ProjektRepository projekte = mock(ProjektRepository.class);
        AnfrageRepository anfragen = mock(AnfrageRepository.class);
        ProjektDokumentRepository projektDokumente = mock(ProjektDokumentRepository.class);
        service = new AusgangsGeschaeftsDokumentService("uploads", dokumente, TestNummern.dokumente(dokumente),
                projekte, anfragen, mock(KundeRepository.class), mock(FrontendUserProfileRepository.class),
                mock(LeistungRepository.class), mock(ProduktkategorieRepository.class), projektDokumente,
                mock(ZeitbuchungRepository.class), mock(AusgangsGeschaeftsDokumentAuditService.class),
                new ProjektpreisService(dokumente, projekte, anfragen, projektDokumente),
                TestSteuer.ermittlung(Steuerart.KLEINUNTERNEHMER, dokumente), TestSkonto.aus(),
                TestKundenzahlung.gutschriften(projektDokumente, dokumente, new ProjektpreisService(dokumente, projekte, anfragen, projektDokumente)));
        lenient().when(dokumente.findById(any())).thenAnswer(aufruf -> tabelle.stream()
                .filter(d -> d.getId().equals(aufruf.getArgument(0))).findFirst());
        lenient().when(dokumente.findByVorgaengerIdOrderByErstelltAmAsc(any())).thenAnswer(aufruf -> tabelle.stream()
                .filter(d -> d.getVorgaenger() != null && d.getVorgaenger().getId().equals(aufruf.getArgument(0)))
                .toList());
        lenient().when(dokumente.save(any())).thenAnswer(aufruf -> {
            AusgangsGeschaeftsDokument dok = aufruf.getArgument(0);
            if (dok.getId() == null) {
                dok.setId(100L + tabelle.size());
                tabelle.add(dok);
            }
            return dok;
        });
    }

    private AusgangsGeschaeftsDokument gespeichert(long id, AusgangsGeschaeftsDokumentTyp typ,
            AusgangsGeschaeftsDokument vorgaenger, String netto) {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setId(id);
        dok.setTyp(typ);
        dok.setVorgaenger(vorgaenger);
        dok.setDokumentNummer("ALT-" + id);
        dok.setBetragNetto(new BigDecimal(netto));
        dok.setBetragBrutto(new BigDecimal(netto).multiply(new BigDecimal("1.19")));
        dok.wendeSteuerartAn(Steuerart.REGEL);
        tabelle.add(dok);
        return dok;
    }

    private static AusgangsGeschaeftsDokumentErstellenDto neu(AusgangsGeschaeftsDokumentTyp typ, Long vorgaengerId,
            String netto) {
        AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
        dto.setTyp(typ);
        dto.setVorgaengerId(vorgaengerId);
        dto.setBetragNetto(netto == null ? null : new BigDecimal(netto));
        return dto;
    }

    private static void assertSteuer(AusgangsGeschaeftsDokument dok, Steuerart art, String brutto) {
        assertThat(dok.getSteuerart()).isEqualTo(art);
        assertThat(dok.getMwstSatz()).isEqualByComparingTo(art.getSatz());
        assertThat(dok.getBetragBrutto()).isEqualByComparingTo(brutto);
    }

    @Test
    void neueRechnungHatKeineUmsatzsteuer() {
        assertSteuer(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "3200.00")),
                Steuerart.KLEINUNTERNEHMER, "3200.00");
    }

    @Test
    void rechnungAusAltemAngebotFolgtDerEinstellung() {
        AusgangsGeschaeftsDokument angebot = gespeichert(1, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, "3200.00");

        assertSteuer(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG, angebot.getId(), "3200.00")),
                Steuerart.KLEINUNTERNEHMER, "3200.00");
        assertThat(angebot.getSteuerart()).isEqualTo(Steuerart.REGEL);
    }

    @Test
    void naechsteRechnungImBegonnenenVorgangBehaelt19Prozent() {
        AusgangsGeschaeftsDokument ab = gespeichert(1, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null,
                "3200.00");
        gespeichert(2, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, "1000.00").setGebucht(true);

        AbrechnungsverlaufDto verlauf = service.getAbrechnungsverlauf(1L);
        assertThat(verlauf.getNaechsteSteuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(verlauf.getNaechsterSteuersatz()).isEqualByComparingTo("0.19");
        assertSteuer(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, 1L, "1000.00")),
                Steuerart.REGEL, "1190.00");
    }

    @Test
    void abZumAngenommenenPreisBehaeltDieSteuerDesAngebots() {
        AusgangsGeschaeftsDokument angebot = gespeichert(1, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, "3200.00");

        AusgangsGeschaeftsDokument ab = service.erstelleZuAngenommenemPreis(
                neu(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, 1L, "3200.00"),
                DokumentSteuer.angenommen(null, new BigDecimal("0.19"), angebot));
        assertSteuer(ab, Steuerart.REGEL, "3808.00");

        // Die Rechnung daraus folgt wieder der Einstellung
        assertSteuer(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ab.getId(), "3200.00")),
                Steuerart.KLEINUNTERNEHMER, "3200.00");
    }

    @Test
    void stornoUndErsatzrechnungBehaltenDieSteuerDesOriginals() {
        AusgangsGeschaeftsDokument rechnung = gespeichert(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "1000.00");
        rechnung.setGebucht(true);

        AusgangsGeschaeftsDokument storno = service.stornierenMitHinweisen(1L, null, null, "Tippfehler").storno();
        assertThat(storno.getSteuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(storno.getBetragBrutto().abs()).isEqualByComparingTo("1190.00");

        AusgangsGeschaeftsDokument ersatz = service.erstellen(
                neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "1000.00"), null, null, rechnung);
        assertSteuer(ersatz, Steuerart.REGEL, "1190.00");
    }

    @Test
    void einzelabrufLiefertSteuerartVorschlagUndSperrgrund() {
        AusgangsGeschaeftsDokument ab = gespeichert(1, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null,
                "3200.00");
        gespeichert(3, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, "500.00");

        AusgangsGeschaeftsDokumentResponseDto frei = service.findById(3L);
        assertThat(frei.getSteuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(frei.getSteuerHinweis()).isNull();
        assertThat(frei.getSteuerartVorschlag()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
        assertThat(frei.getSteuerartVorschlagGrund()).isEqualTo(SteuerartVorschlagGrund.FIRMENEINSTELLUNG);
        assertThat(frei.getSteuerartSperrgrund()).isNull();

        gespeichert(4, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, "1000.00").setGebucht(true);
        assertThat(service.findById(3L).getSteuerartSperrgrund()).startsWith("In diesem Auftrag gibt es schon");
        assertThat(service.findById(4L).getSteuerartVorschlag()).isNull();
        assertThat(service.findById(4L).getSteuerartVorschlagGrund()).isNull();
    }

    @Test
    void abweichendeRechnungLaesstSichWederBuchenNochNachDemVersandBuchen() {
        AusgangsGeschaeftsDokument ab = gespeichert(1, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null,
                "3200.00");
        gespeichert(2, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, "1000.00").setGebucht(true);
        AusgangsGeschaeftsDokument abweichend = gespeichert(3, AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab,
                "500.00");
        abweichend.wendeSteuerartAn(Steuerart.KLEINUNTERNEHMER);

        for (ThrowingCallable aufruf : List.<ThrowingCallable>of(() -> service.buchen(3L, null, null),
                () -> service.buchenNachEmailVersand(3L, null, null))) {
            assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getReason()).isEqualTo("In diesem Auftrag gibt es schon eine Rechnung mit anderer "
                        + "Umsatzsteuer. Stell die Umsatzsteuer erst um.");
            });
        }
        assertThat(abweichend.isGebucht()).isFalse();
        assertThat(abweichend.getVersandDatum()).isNull();
        verify(dokumente, never()).save(any());

        AusgangsGeschaeftsDokumentResponseDto antwort = service.findById(3L);
        assertThat(antwort.getSteuerartVorschlag()).isEqualTo(Steuerart.REGEL);
        assertThat(antwort.getSteuerartVorschlagGrund()).isEqualTo(SteuerartVorschlagGrund.VORGANG);
        assertThat(antwort.getSteuerartSperrgrund()).isNull();
    }

    @Test
    void steuersatzInDerAntwortIstNieLeer() {
        gespeichert(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "100.00").setMwstSatz(null);

        assertThat(service.findById(1L).getMwstSatz()).isEqualByComparingTo("0.19");
    }

    /** Die Liste leitet je Schlussrechnung den Betrag ab; die Steuer des Vorgangs braucht sie dafür nicht. */
    @Test
    void listeLiestDenVorgangJeSchlussrechnungNurEinmal() {
        AusgangsGeschaeftsDokument ab = gespeichert(1, AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null,
                "3200.00");
        AusgangsGeschaeftsDokument schluss = gespeichert(2, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, ab,
                "3200.00");
        when(dokumente.findByProjektIdOrderByDatumDesc(9L)).thenReturn(List.of(schluss));

        assertThat(service.findByProjekt(9L)).hasSize(1);

        verify(dokumente, times(1)).findByVorgaengerIdOrderByErstelltAmAsc(1L);
    }
}
