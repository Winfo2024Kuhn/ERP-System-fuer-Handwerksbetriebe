package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.BauleistungDto;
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
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.example.kalkulationsprogramm.service.kundenzahlung.TestKundenzahlung;
import org.example.kalkulationsprogramm.service.skonto.TestSkonto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Bauleistung nach § 13b UStG vom Anlegen bis zum Buchen (Issue #566). */
class AusgangsGeschaeftsDokumentServiceBauleistungTest {

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final List<AusgangsGeschaeftsDokument> tabelle = new ArrayList<>();
    private final Kunde kunde = new Kunde();
    private AusgangsGeschaeftsDokumentService service;

    @BeforeEach
    void setUp() {
        kunde.setKundenart(KundenArt.FIRMA);
        kunde.setUstIdNr("DE123456789");
        ProjektRepository projekte = mock(ProjektRepository.class);
        AnfrageRepository anfragen = mock(AnfrageRepository.class);
        ProjektDokumentRepository projektDokumente = mock(ProjektDokumentRepository.class);
        service = new AusgangsGeschaeftsDokumentService("uploads", dokumente, TestNummern.dokumente(dokumente),
                projekte, anfragen, mock(KundeRepository.class), mock(FrontendUserProfileRepository.class),
                mock(LeistungRepository.class), mock(ProduktkategorieRepository.class), projektDokumente,
                mock(ZeitbuchungRepository.class), mock(AusgangsGeschaeftsDokumentAuditService.class),
                new ProjektpreisService(dokumente, projekte, anfragen, projektDokumente),
                TestSteuer.ermittlung(Steuerart.REGEL, dokumente), TestSkonto.aus(),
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
        dok.setBetragBrutto(new BigDecimal(netto));
        dok.wendeSteuerartAn(Steuerart.BAULEISTUNG_13B);
        dok.setKunde(kunde);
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
    void angebotAbUndRechnungBleibenOhneUmsatzsteuer() {
        gespeichert(1, AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, "1000.00");

        AusgangsGeschaeftsDokument ab = service.erstellen(
                neu(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, 1L, "1000.00"));
        assertSteuer(ab, Steuerart.BAULEISTUNG_13B, "1000.00");
        assertThat(service.getAbrechnungsverlauf(ab.getId()).getNaechsteSteuerart())
                .isEqualTo(Steuerart.BAULEISTUNG_13B);
        assertSteuer(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ab.getId(), "1000.00")),
                Steuerart.BAULEISTUNG_13B, "1000.00");
    }

    @Test
    void einzelabrufLiefertDenSchalterUndDenPflichtsatz() {
        gespeichert(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "1000.00");

        AusgangsGeschaeftsDokumentResponseDto antwort = service.findById(1L);
        assertThat(antwort.getSteuerart()).isEqualTo(Steuerart.BAULEISTUNG_13B);
        assertThat(antwort.getMwstSatz()).isEqualByComparingTo("0");
        assertThat(antwort.getSteuerHinweis())
                .isEqualTo("Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).");
        assertThat(antwort.getBauleistung()).isEqualTo(new BauleistungDto(true, null));
        assertThat(antwort.getSteuerartVorschlag()).isNull();

        tabelle.getFirst().setGebucht(true);
        assertThat(service.findById(1L).getBauleistung()).isNull();
    }

    @Test
    void ohneUstIdNrLaesstSichDieRechnungWederBuchenNochNachDemVersandBuchen() {
        AusgangsGeschaeftsDokument rechnung = gespeichert(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "1000.00");
        kunde.setUstIdNr(null);

        for (ThrowingCallable aufruf : List.<ThrowingCallable>of(() -> service.buchen(1L, null, null),
                () -> service.buchenNachEmailVersand(1L, null, null))) {
            assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getReason()).isEqualTo("Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.");
            });
        }
        assertThat(rechnung.isGebucht()).isFalse();
    }

    @Test
    void stornoGehtAuchOhneUstIdNr() {
        gespeichert(1, AusgangsGeschaeftsDokumentTyp.RECHNUNG, null, "1000.00").setGebucht(true);
        kunde.setUstIdNr(null);

        AusgangsGeschaeftsDokument storno = service.stornierenMitHinweisen(1L, null, null, "Tippfehler").storno();

        assertThat(storno.getSteuerart()).isEqualTo(Steuerart.BAULEISTUNG_13B);
        assertThat(storno.getBetragBrutto().abs()).isEqualByComparingTo("1000.00");
    }
}
