package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.apache.commons.codec.digest.DigestUtils;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeQuellTyp;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Online angenommen gilt genau das Skonto, das der Kunde gesehen hat (Issue #472). */
@ExtendWith(MockitoExtension.class)
class DokumentFreigabeSkontoTest {

    private static final Skonto ZWEI_PROZENT = new Skonto(new BigDecimal("2"), 10);

    @Mock
    private DokumentFreigabeRepository repository;
    @Mock
    private AusgangsGeschaeftsDokumentRepository dokumente;
    @Mock
    private AusgangsGeschaeftsDokumentService dokumentService;
    @Mock
    private AusgangsGeschaeftsDokumentAuditService auditService;
    @Mock
    private AutoAuftragsbestaetigungVersandService versand;
    @InjectMocks
    private DokumentFreigabeService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", "https://freigabe.musterbetrieb.example/");
        ReflectionTestUtils.setField(service, "hashSalt", "TEST_SALT");
    }

    @Test
    void auftragsbestaetigungTraegtDasSkontoVomVersandAuchNachGeaendertemAngebot() {
        AusgangsGeschaeftsDokument angebot = angebot(ZWEI_PROZENT);
        DokumentFreigabe freigabe = verschicke(angebot);
        angebot.legeSkontoFest(Skonto.KEINES);

        AusgangsGeschaeftsDokument ab = nimmAn(freigabe, Skonto.KEINES);

        assertThat(freigabe.skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(ab.skonto()).isEqualTo(ZWEI_PROZENT);
        assertThat(ab.isSkontoFestgelegt()).isTrue();
    }

    /** Ohne Skonto angenommen heißt ohne, auch wenn am Angebot inzwischen eines steht. */
    @Test
    void ohneSkontoAngenommenBekommtDieAuftragsbestaetigungKeines() {
        AusgangsGeschaeftsDokument angebot = angebot(Skonto.KEINES);
        DokumentFreigabe freigabe = verschicke(angebot);
        angebot.legeSkontoFest(ZWEI_PROZENT);

        AusgangsGeschaeftsDokument ab = nimmAn(freigabe, ZWEI_PROZENT);

        assertThat(ab.skonto()).isEqualTo(Skonto.KEINES);
        assertThat(ab.isSkontoFestgelegt()).isTrue();
    }

    /** Bei Freigaben von vor V495 ist unbekannt, was der Kunde gesehen hat: Es bleibt bei der Übernahme vom Angebot. */
    @Test
    void alteFreigabeLaesstDasVomAngebotUebernommeneStehen() {
        AusgangsGeschaeftsDokument angebot = angebot(Skonto.KEINES);
        DokumentFreigabe freigabe = verschicke(angebot);
        freigabe.setSkontoFestgelegt(false);

        assertThat(nimmAn(freigabe, ZWEI_PROZENT).skonto()).isEqualTo(ZWEI_PROZENT);
    }

    private AusgangsGeschaeftsDokument angebot(Skonto skonto) {
        AusgangsGeschaeftsDokument angebot = new AusgangsGeschaeftsDokument();
        angebot.setId(123L);
        angebot.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        angebot.setDokumentNummer("AN-2027-001");
        angebot.setPositionenJson("{\"blocks\":[]}");
        angebot.setBetragNetto(new BigDecimal("1000.00"));
        angebot.wendeSteuerartAn(Steuerart.REGEL);
        angebot.legeSkontoFest(skonto);
        lenient().when(dokumente.findById(123L)).thenReturn(Optional.of(angebot));
        lenient().when(repository.save(any())).thenAnswer(a -> a.getArgument(0));
        lenient().when(dokumente.save(any())).thenAnswer(a -> a.getArgument(0));
        return angebot;
    }

    private DokumentFreigabe verschicke(AusgangsGeschaeftsDokument angebot) {
        DokumentFreigabe freigabe = service.erstelleFuerAusgangsGeschaeftsDokument(angebot, "max@example.com", null);
        freigabe.setStatus(FreigabeStatus.PENDING);
        when(repository.findByUuid(freigabe.getUuid())).thenReturn(Optional.of(freigabe));
        return freigabe;
    }

    /** @param vomAngebot was die neue Auftragsbestätigung vom Angebot im heutigen Stand übernommen hat */
    private AusgangsGeschaeftsDokument nimmAn(DokumentFreigabe freigabe, Skonto vomAngebot) {
        AusgangsGeschaeftsDokument ab = new AusgangsGeschaeftsDokument();
        ab.setId(124L);
        ab.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        ab.legeSkontoFest(vomAngebot);
        when(dokumentService.erstelleZuAngenommenemPreis(any(), any())).thenReturn(ab);

        service.akzeptiere(freigabe.getUuid(), "192.0.2.10", "UA", "max@example.com", "Max", "Mustermann",
                "Max Mustermann");
        return ab;
    }

    @Test
    void hashAlterFreigabenBleibtUndSichertSeitherDasSkontoAuchKeines() {
        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setQuellTyp(FreigabeQuellTyp.AUSGANGS_DOKUMENT);
        freigabe.setQuellDokumentId(123L);
        freigabe.setDokumentNummer("AN-2027-001");
        freigabe.setDokumentArt("Angebot");
        freigabe.setDokumentBetrag(new BigDecimal("1000.00"));
        freigabe.setPositionenSnapshot("{\"blocks\":[]}");
        // Von Hand nach der Regel gebildet, die vor V495 galt
        String vorher = "AUSGANGS_DOKUMENT|123|AN-2027-001|Angebot|1000.00||{\"blocks\":[]}|TEST_SALT";
        assertThat(hash(freigabe)).isEqualTo(DigestUtils.sha256Hex(vorher));

        freigabe.setSteuerart(Steuerart.REGEL);
        assertThat(hash(freigabe)).isEqualTo(DigestUtils.sha256Hex(vorher + "|REGEL"));

        freigabe.setSkontoFestgelegt(true);
        String keines = hash(freigabe);
        freigabe.setSkontoProzent(new BigDecimal("2.00"));
        freigabe.setSkontoTage(10);
        String zehnTage = hash(freigabe);
        freigabe.setSkontoTage(14);
        assertThat(new String[] { DigestUtils.sha256Hex(vorher + "|REGEL"), keines, zehnTage, hash(freigabe) })
                .doesNotHaveDuplicates();
    }

    private String hash(DokumentFreigabe freigabe) {
        return ReflectionTestUtils.invokeMethod(service, "berechneHashOriginal", freigabe);
    }
}
