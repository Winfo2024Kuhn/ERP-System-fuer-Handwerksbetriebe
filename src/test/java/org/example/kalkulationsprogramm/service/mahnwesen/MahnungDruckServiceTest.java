package org.example.kalkulationsprogramm.service.mahnwesen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.mahnwesen.MahnungDruckDto;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/** Mahnung per Post drucken: Brief auf heute bringen und Druckdatum merken. Nur Dummy-Daten. */
@ExtendWith(MockitoExtension.class)
class MahnungDruckServiceTest
{
    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 28);
    private static final byte[] ALT = { 1 };
    private static final byte[] NEU = { 2, 2 };

    @Mock ProjektDokumentRepository dokumente;
    @Mock FirmeninformationRepository firmen;
    @Mock MahnungPdfBau pdfBau;
    @TempDir Path ordner;

    private final ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
    private final ProjektGeschaeftsdokument mahnung = new ProjektGeschaeftsdokument();
    private final Firmeninformation firma = new Firmeninformation();
    private MahnungDruckService service;

    @BeforeEach
    void setUp() throws Exception
    {
        rechnung.setId(23L);
        rechnung.setDokumentid("RE-2026/12/0001");
        rechnung.setBruttoBetrag(new BigDecimal("119.00"));
        rechnung.setGutgeschrieben(new BigDecimal("19.00"));
        rechnung.setFaelligkeitsdatum(HEUTE.minusDays(30));
        mahnung.setId(5L);
        mahnung.setDokumentid("RE-2026/12/0001-Z");
        mahnung.setMahnstufe(Mahnstufe.ZAHLUNGSERINNERUNG);
        mahnung.setReferenzDokument(rechnung);
        mahnung.setPerPost(true);
        mahnung.setBruttoBetrag(new BigDecimal("119.00"));
        mahnung.setRechnungsdatum(HEUTE.minusDays(9));
        mahnung.setFaelligkeitsdatum(HEUTE.minusDays(2));
        mahnung.setGespeicherterDateiname("alt.pdf");
        Files.write(ordner.resolve("alt.pdf"), ALT);
        firma.setMahnverfahrenNeuesZahlungszielTage(10);

        lenient().when(dokumente.findGeschaeftsdokumentByIdForUpdate(5L)).thenReturn(Optional.of(mahnung));
        lenient().when(firmen.findById(1L)).thenReturn(Optional.of(firma));
        lenient().when(pdfBau.entwurf(any()))
                .thenAnswer(a -> new MahnungEntwurf(a.getArgument(0), null, Map.of()));
        lenient().when(pdfBau.pdf(any())).thenReturn(NEU);
        Clock uhr = Clock.fixed(HEUTE.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new MahnungDruckService(dokumente, firmen, pdfBau, uhr, ordner.toString());
    }

    @AfterEach
    void transaktionBeenden()
    {
        if (TransactionSynchronizationManager.isSynchronizationActive())
        {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static void erwarte(HttpStatus status, String meldung, Executable aufruf)
    {
        assertThatThrownBy(aufruf::execute).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
    }

    @Test
    void alterBriefBekommtHeutigesDatumNeueFristUndOffenenBetrag() throws Exception
    {
        MahnungDruckDto dto = service.druckVorbereiten(5L);

        assertThat(dto.rechnungsdatum()).isEqualTo(HEUTE);
        assertThat(dto.faelligkeitsdatum()).isEqualTo(HEUTE.plusDays(10));
        // Vorbereiten ist noch kein Druck.
        assertThat(dto.gedrucktAm()).isNull();
        assertThat(dto.id()).isEqualTo(5L);
        assertThat(dto.url()).isEqualTo("/api/dokumente/" + mahnung.getGespeicherterDateiname());
        assertThat(Files.readAllBytes(ordner.resolve(mahnung.getGespeicherterDateiname()))).isEqualTo(NEU);
        assertThat(mahnung.getDateigroesse()).isEqualTo(2L);
        assertThat(mahnung.getBruttoBetrag()).isEqualByComparingTo("100.00");
        assertThat(mahnung.getDokumentid()).isEqualTo("RE-2026/12/0001-Z");
        assertThat(ordner.resolve("alt.pdf")).doesNotExist();
        ArgumentCaptor<MahnungAngaben> angaben = ArgumentCaptor.forClass(MahnungAngaben.class);
        verify(pdfBau).entwurf(angaben.capture());
        assertThat(angaben.getValue().perPost()).isTrue();
        assertThat(angaben.getValue().nummer()).isEqualTo("RE-2026/12/0001-Z");
        assertThat(angaben.getValue().tageUeberfaellig()).isEqualTo(30);
    }

    @Test
    void schonGedrucktBleibtUnveraendert() throws Exception
    {
        mahnung.setGedrucktAm(HEUTE.minusDays(8));
        MahnungDruckDto dto = service.druckVorbereiten(5L);
        assertThat(dto.rechnungsdatum()).isEqualTo(HEUTE.minusDays(9));
        assertThat(dto.gedrucktAm()).isEqualTo(HEUTE.minusDays(8));

        assertThat(Files.readAllBytes(ordner.resolve("alt.pdf"))).isEqualTo(ALT);
        verify(pdfBau, never()).pdf(any());
    }

    /** Die Anschrift liest der PDF-Bau frisch; entscheidend ist, dass auch ein Brief von heute neu gebaut wird. */
    @Test
    void geaenderteAnschriftAmSelbenTagKommtAufDenBrief() throws Exception
    {
        mahnung.setRechnungsdatum(HEUTE);

        MahnungDruckDto dto = service.druckVorbereiten(5L);

        assertThat(dto.url()).isNotEqualTo("/api/dokumente/alt.pdf");
        assertThat(Files.readAllBytes(ordner.resolve(mahnung.getGespeicherterDateiname()))).isEqualTo(NEU);
        assertThat(dto.rechnungsdatum()).isEqualTo(HEUTE);
        assertThat(dto.faelligkeitsdatum()).isEqualTo(HEUTE.plusDays(10));
    }

    @Test
    void gutschriftAmSelbenTagSenktDenBetrag()
    {
        mahnung.setRechnungsdatum(HEUTE);
        rechnung.setGutgeschrieben(new BigDecimal("50.00"));

        service.druckVorbereiten(5L);

        assertThat(mahnung.getBruttoBetrag()).isEqualByComparingTo("69.00");
    }

    /** Skonto gibt es nur für pünktliche Zahler; eine Mahnung nennt es nicht. */
    @Test
    void mahnungNenntTrotzSkontoDenVollenOffenenBetrag()
    {
        rechnung.setRechnungsdatum(HEUTE.minusDays(5));
        rechnung.setSkontoProzent(new BigDecimal("2.00"));
        rechnung.setSkontoTage(10);

        service.druckVorbereiten(5L);

        assertThat(mahnung.getBruttoBetrag()).isEqualByComparingTo("100.00");
    }

    @Test
    void nichtsMehrOffenBrauchtKeinenBrief()
    {
        String meldung = "Bei dieser Rechnung ist nichts mehr offen. Die Mahnung wird nicht mehr gebraucht.";
        rechnung.setGutgeschrieben(new BigDecimal("119.00"));
        erwarte(HttpStatus.BAD_REQUEST, meldung, () -> service.druckVorbereiten(5L));
        rechnung.setGutgeschrieben(new BigDecimal("120.00"));
        erwarte(HttpStatus.BAD_REQUEST, meldung, () -> service.druckVorbereiten(5L));

        verify(pdfBau, never()).pdf(any());
        assertThat(ordner.resolve("alt.pdf")).exists();
    }

    @Test
    void fehlerBeimPdfLaesstDieAlteDateiStehen() throws Exception
    {
        when(pdfBau.pdf(any())).thenThrow(new IllegalStateException("kaputt"));

        assertThatThrownBy(() -> service.druckVorbereiten(5L)).isInstanceOf(IllegalStateException.class);

        assertThat(mahnung.getGespeicherterDateiname()).isEqualTo("alt.pdf");
        assertThat(mahnung.getRechnungsdatum()).isEqualTo(HEUTE.minusDays(9));
        assertThat(Files.readAllBytes(ordner.resolve("alt.pdf"))).isEqualTo(ALT);
    }

    @Test
    void alteDateiGehtErstNachDemCommit()
    {
        TransactionSynchronizationManager.initSynchronization();
        service.druckVorbereiten(5L);
        assertThat(ordner.resolve("alt.pdf")).exists();

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(ordner.resolve("alt.pdf")).doesNotExist();
        assertThat(ordner.resolve(mahnung.getGespeicherterDateiname())).exists();
    }

    @Test
    void rollbackLaesstNurDieAlteDateiUebrig()
    {
        TransactionSynchronizationManager.initSynchronization();
        service.druckVorbereiten(5L);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertThat(ordner.resolve("alt.pdf")).exists();
        assertThat(ordner.resolve(mahnung.getGespeicherterDateiname())).doesNotExist();
    }

    @Test
    void ohneFirmendatenMindestensEinTagFrist()
    {
        firma.setMahnverfahrenNeuesZahlungszielTage(0);
        assertThat(service.druckVorbereiten(5L).faelligkeitsdatum()).isEqualTo(HEUTE.plusDays(1));

        mahnung.setRechnungsdatum(HEUTE.minusDays(1));
        when(firmen.findById(1L)).thenReturn(Optional.empty());
        assertThat(service.druckVorbereiten(5L).faelligkeitsdatum()).isAfter(HEUTE);
    }

    @Test
    void gedrucktSetztDasDatumNurEinmal()
    {
        assertThat(service.alsGedrucktMerken(5L).gedrucktAm()).isEqualTo(HEUTE);

        mahnung.setGedrucktAm(HEUTE.minusDays(3));
        assertThat(service.alsGedrucktMerken(5L).gedrucktAm()).isEqualTo(HEUTE.minusDays(3));
    }

    @Test
    void bezahlteRechnungBrauchtKeinenBrief()
    {
        rechnung.setBezahlt(true);

        erwarte(HttpStatus.BAD_REQUEST, "Die Rechnung ist schon bezahlt. Die Mahnung wird nicht mehr gebraucht.",
                () -> service.druckVorbereiten(5L));
        // War der Brief schon aus dem Drucker, darf das Büro den Druck trotzdem festhalten.
        assertThat(service.alsGedrucktMerken(5L).gedrucktAm()).isEqualTo(HEUTE);
    }

    @Test
    void emailMahnungWirdAbgelehnt()
    {
        mahnung.setPerPost(false);
        String meldung = "Diese Mahnung wurde per E-Mail verschickt und muss nicht gedruckt werden.";

        erwarte(HttpStatus.BAD_REQUEST, meldung, () -> service.druckVorbereiten(5L));
        erwarte(HttpStatus.BAD_REQUEST, meldung, () -> service.alsGedrucktMerken(5L));
        assertThat(mahnung.getGedrucktAm()).isNull();
    }

    @Test
    void unbekanntOderKeineMahnungIst404()
    {
        when(dokumente.findGeschaeftsdokumentByIdForUpdate(99L)).thenReturn(Optional.empty());
        when(dokumente.findGeschaeftsdokumentByIdForUpdate(23L)).thenReturn(Optional.of(rechnung));

        erwarte(HttpStatus.NOT_FOUND, "Mahnung nicht gefunden.", () -> service.druckVorbereiten(99L));
        erwarte(HttpStatus.NOT_FOUND, "Mahnung nicht gefunden.", () -> service.alsGedrucktMerken(23L));
    }
}
