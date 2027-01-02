package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Consumer;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegUpload;
import org.example.kalkulationsprogramm.service.scan.LieferantVorschlaege;
import org.example.kalkulationsprogramm.service.scan.ScanAbfrage;
import org.example.kalkulationsprogramm.service.scan.ScanAnsicht;
import org.example.kalkulationsprogramm.service.scan.ScanBearbeitung;
import org.example.kalkulationsprogramm.service.scan.ScanPositionenNachlesen;
import org.example.kalkulationsprogramm.service.scan.ScanRechte;
import org.example.kalkulationsprogramm.service.scan.ScanUpload;
import org.example.kalkulationsprogramm.service.wareneingang.LieferungZuScan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gemeinsamer Aufbau für den Weg eines Handy-Scans gegen eine echte Datenbank (Issue #627).
 * Hintergrundaufgaben sammelt der Test und startet sie selbst; so ist auch der Stand dazwischen prüfbar.
 */
@Import({ScanUpload.class, ScanAbfrage.class, ScanBearbeitung.class, ScanPositionenNachlesen.class, ScanAnsicht.class,
        LieferantVorschlaege.class, BelegUpload.class, LieferungZuScan.class,
        ScanAblaufTestBasis.Hintergrund.class})
abstract class ScanAblaufTestBasis extends BelegKettenTestBasis {

    static final Queue<Runnable> WARTEND = new ArrayDeque<>();

    @TestConfiguration
    static class Hintergrund {
        @Bean
        @Primary
        TaskExecutor gesammelt() {
            return aufgabe -> {
                synchronized (WARTEND) {
                    WARTEND.add(aufgabe);
                }
            };
        }
    }

    @TempDir Path ordner;

    @Autowired protected ScanUpload upload;
    @Autowired protected ScanAbfrage abfrage;
    @Autowired protected ScanBearbeitung scanBearbeitung;
    @Autowired protected BelegUpload belegUpload;
    @Autowired protected MitarbeiterRepository mitarbeiterRepository;

    protected Long max;
    protected Long erika;

    @BeforeEach
    void mitarbeiterAnlegen() {
        WARTEND.clear();
        ReflectionTestUtils.setField(belegUpload, "uploadPath", ordner.toString());
        max = mitarbeiter("Max");
        erika = mitarbeiter("Erika");
        darfScannen(false, LieferantDokumentTyp.LIEFERSCHEIN);
    }

    @AfterEach
    void mitarbeiterEntfernen() {
        tx.executeWithoutResult(s -> {
            em.createQuery("DELETE FROM WareneingangVerlauf").executeUpdate();
            em.createQuery("DELETE FROM WareneingangKontrolle").executeUpdate();
            em.createQuery("DELETE FROM LieferantDokumentPosition").executeUpdate();
            belegRepository.deleteAll(belegRepository.findAll().stream().filter(b -> b.getUploadedBy() != null)
                    .filter(b -> dokumentRepository.findByBelegId(b.getId()).isEmpty()).toList());
            dokumentRepository.deleteAll();
            belegRepository.deleteAll();
            mitarbeiterRepository.deleteAllById(List.of(max, erika));
        });
    }

    // ===================== Hilfen =====================

    protected Long gelesen(LieferantDokumentTyp typ, String lieferant) throws Exception {
        kiLiest(typ, lieferant);
        Long id = upload.hochladen(max, foto("a"), null, null).id();
        hintergrund();
        return id;
    }

    protected void kiLiest(LieferantDokumentTyp typ, String lieferant) {
        doReturn(LieferantDokumentDto.AnalyzeResponse.builder().dokumentTyp(typ).dokumentNummer("LS-1")
                .dokumentDatum(LocalDate.of(2026, 9, 1)).betragNetto(new BigDecimal("100.00"))
                .betragBrutto(new BigDecimal("119.00")).lieferantName(lieferant).build())
                .when(vorschauSpy).analyzeFile(any(), anyString());
    }

    protected static void hintergrund() {
        for (Runnable naechste; (naechste = WARTEND.poll()) != null;) {
            naechste.run();
        }
    }

    protected void darfScannen(boolean betraege, LieferantDokumentTyp... typen) {
        ScanRechte rechte = new ScanRechte(typen.length == 0 ? Set.of() : EnumSet.copyOf(List.of(typen)), betraege);
        when(scanZugriff.rechte(anyLong())).thenReturn(rechte);
        if (rechte.darfScannen()) {
            doReturn(rechte).when(scanZugriff).mitScanrecht(anyLong());
        } else {
            when(scanZugriff.mitScanrecht(anyLong())).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
        }
    }

    protected static MockMultipartFile foto(String inhalt) {
        return new MockMultipartFile("datei", "scan.jpg", "image/jpeg", inhalt.getBytes());
    }

    /** Eingabe eines Handys, das den neuesten Stand kennt. */
    protected ScanDto.Aendern wahl(Long id, String art, Long lieferantId, String aufteilung) {
        Long version = belegRepository.findById(id).map(Beleg::getVersion).orElse(0L);
        return new ScanDto.Aendern(art, lieferantId, aufteilung, version);
    }

    protected void aendere(Long id, Consumer<Beleg> aenderung) {
        tx.executeWithoutResult(s -> aenderung.accept(belegRepository.findById(id).orElseThrow()));
    }

    protected void erwarteEingabefehler(Long id, ScanDto.Aendern eingabe) {
        assertThatThrownBy(() -> scanBearbeitung.aendern(max, id, eingabe))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    protected void erwarteNichtGefunden(Long wer, Long id) {
        erwarte(HttpStatus.NOT_FOUND, () -> abfrage.scan(wer, id));
        erwarte(HttpStatus.NOT_FOUND, () -> scanBearbeitung.gesehen(wer, id));
        erwarte(HttpStatus.NOT_FOUND,
                () -> scanBearbeitung.aendern(wer, id, wahl(id, "LIEFERSCHEIN", null, "VOLLSTAENDIG")));
    }

    protected static void erwarte(HttpStatus status, org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }

    protected Long mitarbeiter(String vorname) {
        return tx.execute(s -> {
            Mitarbeiter m = new Mitarbeiter();
            m.setVorname(vorname);
            m.setNachname("Mustermann");
            m.setAktiv(true);
            return mitarbeiterRepository.save(m).getId();
        });
    }
}
