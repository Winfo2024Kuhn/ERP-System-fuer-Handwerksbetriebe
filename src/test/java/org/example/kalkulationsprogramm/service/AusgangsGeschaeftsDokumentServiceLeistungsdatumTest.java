package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

/** Leistungsdatum am Ausgangsdokument: speichern, löschen und wer es vom Vorgänger übernimmt. */
@ExtendWith(MockitoExtension.class)
class AusgangsGeschaeftsDokumentServiceLeistungsdatumTest {

    private static final LocalDate VON = LocalDate.of(2026, 12, 1);
    private static final LocalDate BIS = LocalDate.of(2026, 12, 15);

    @Mock private AusgangsGeschaeftsDokumentRepository dokumentRepository;
    @Mock private ProjektRepository projektRepository;
    @Mock private AnfrageRepository anfrageRepository;
    @Mock private KundeRepository kundeRepository;
    @Mock private FrontendUserProfileRepository frontendUserProfileRepository;
    @Mock private LeistungRepository leistungRepository;
    @Mock private ProduktkategorieRepository produktkategorieRepository;
    @Mock private ProjektDokumentRepository projektDokumentRepository;
    @Mock private ZeitbuchungRepository zeitbuchungRepository;
    @Mock private AusgangsGeschaeftsDokumentAuditService auditService;

    private AusgangsGeschaeftsDokumentService service;

    @BeforeEach
    void setUp() {
        service = new AusgangsGeschaeftsDokumentService("uploads", dokumentRepository,
                TestNummern.dokumente(dokumentRepository), projektRepository, anfrageRepository, kundeRepository,
                frontendUserProfileRepository, leistungRepository, produktkategorieRepository,
                projektDokumentRepository, zeitbuchungRepository, auditService,
                new ProjektpreisService(dokumentRepository, projektRepository, anfrageRepository,
                        projektDokumentRepository),
                TestSteuer.ermittlung(Steuerart.REGEL, dokumentRepository), TestSkonto.aus(),
                TestKundenzahlung.gutschriften(projektDokumentRepository, dokumentRepository, new ProjektpreisService(dokumentRepository, projektRepository, anfrageRepository, projektDokumentRepository)));
        lenient().when(dokumentRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private AusgangsGeschaeftsDokument gespeichert(long id, AusgangsGeschaeftsDokumentTyp typ, boolean gebucht) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setId(id);
        d.setTyp(typ);
        d.setDokumentNummer("DOK-" + id);
        d.setBetragNetto(new BigDecimal("1000.00"));
        d.setBetragBrutto(new BigDecimal("1190.00"));
        d.setMwstSatz(new BigDecimal("0.19"));
        d.setPositionenJson("{\"blocks\":[{\"id\":\"s1\",\"type\":\"SERVICE\",\"title\":\"Geländer\",\"quantity\":1,"
                + "\"price\":1000}]}");
        d.setLeistungsdatum(VON);
        d.setLeistungsdatumBis(BIS);
        d.setGebucht(gebucht);
        lenient().when(dokumentRepository.findById(id)).thenReturn(Optional.of(d));
        return d;
    }

    private static AusgangsGeschaeftsDokumentErstellenDto neu(AusgangsGeschaeftsDokumentTyp typ, Long vorgaenger,
            LocalDate von, LocalDate bis) {
        AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
        dto.setTyp(typ);
        dto.setVorgaengerId(vorgaenger);
        dto.setLeistungsdatum(von);
        dto.setLeistungsdatumBis(bis);
        return dto;
    }

    private static AusgangsGeschaeftsDokumentUpdateDto aenderung(LocalDate von, LocalDate bis) {
        AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
        dto.setLeistungsdatum(von);
        dto.setLeistungsdatumBis(bis);
        return dto;
    }

    private static void assertLeistung(AusgangsGeschaeftsDokument d, LocalDate von, LocalDate bis) {
        assertThat(d.getLeistungsdatum()).isEqualTo(von);
        assertThat(d.getLeistungsdatumBis()).isEqualTo(bis);
    }

    @Test
    @DisplayName("Anlegen: Zeitraum wird gespeichert, Ende = Beginn wird zum einzelnen Tag")
    void anlegen() {
        assertLeistung(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, VON, BIS)), VON, BIS);
        assertLeistung(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, VON, VON)), VON, null);
        assertLeistung(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, null, null)), null, null);
    }

    @Test
    @DisplayName("Ungültiger Zeitraum: 400, nichts gespeichert")
    void ungueltig() {
        gespeichert(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, false);
        assertThatThrownBy(() -> service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, null, BIS)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Bitte auch den Beginn der Arbeiten eintragen.");
        assertThatThrownBy(() -> service.aktualisieren(1L, aenderung(BIS, VON)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.");
        verify(dokumentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Speichern: Der gesendete Wert gilt immer, null löscht")
    void aktualisieren() {
        AusgangsGeschaeftsDokument d = gespeichert(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, false);
        service.aktualisieren(1L, aenderung(BIS, null));
        assertLeistung(d, BIS, null);
        service.aktualisieren(1L, aenderung(null, null));
        assertLeistung(d, null, null);
    }

    @Test
    void gebuchtBleibtUnveraendert() {
        AusgangsGeschaeftsDokument d = gespeichert(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, true);
        assertThatThrownBy(() -> service.aktualisieren(1L, aenderung(null, null)))
                .hasMessageContaining("gesperrt");
        assertLeistung(d, VON, BIS);
    }

    @Test
    void stornoUebernimmtVomOriginal() {
        gespeichert(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, true);
        assertLeistung(service.stornieren(1L), VON, BIS);
    }

    @Test
    @DisplayName("Gutschrift: beim Anlegen vorbelegt, ein eigener Wert geht vor")
    void gutschriftAnlegen() {
        gespeichert(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, true);
        assertLeistung(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, 1L, null, null)), VON, BIS);
        assertLeistung(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, 1L, BIS, null)), BIS, null);
    }

    @Test
    @DisplayName("Gutschrift: danach änderbar und löschbar, die Rechnung setzt den Wert nicht zurück")
    void gutschriftAendern() {
        AusgangsGeschaeftsDokument rechnung = gespeichert(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, true);
        AusgangsGeschaeftsDokument gutschrift = gespeichert(2L, AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, false);
        gutschrift.setVorgaenger(rechnung);
        service.aktualisieren(2L, aenderung(BIS, null));
        assertLeistung(gutschrift, BIS, null);
        service.aktualisieren(2L, aenderung(null, null));
        assertLeistung(gutschrift, null, null);
    }

    @Test
    @DisplayName("Normales Folgedokument übernimmt nichts")
    void folgedokument() {
        gespeichert(1L, AusgangsGeschaeftsDokumentTyp.ANGEBOT, true);
        assertLeistung(service.erstellen(neu(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, 1L, null, null)),
                null, null);
    }

    @Test
    void antwortLiefertBeideFelder() {
        gespeichert(1L, AusgangsGeschaeftsDokumentTyp.RECHNUNG, false);
        AusgangsGeschaeftsDokumentResponseDto antwort = service.findById(1L);
        assertThat(antwort.getLeistungsdatum()).isEqualTo(VON);
        assertThat(antwort.getLeistungsdatumBis()).isEqualTo(BIS);
    }
}
