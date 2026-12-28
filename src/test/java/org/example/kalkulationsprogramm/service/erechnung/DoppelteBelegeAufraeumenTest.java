package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.example.kalkulationsprogramm.controller.LieferantDokumentController;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService;
import org.example.kalkulationsprogramm.service.LieferantDokumentDuplikatService;
import org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.web.server.ResponseStatusException;

/** Die beiden Aufrufer der Zusammenführung: Aufräumlauf beim Start und {@code /duplicates}. */
@ExtendWith(OutputCaptureExtension.class)
class DoppelteBelegeAufraeumenTest extends DoppelteBelegeTestBasis {

    @Test
    @DisplayName("DELETE /duplicates: PDF nur am Mail-Anhang und im alten <emailId>/-Ordner – danach am bleibenden Beleg auffindbar")
    void endpunktPdfImAltenMailOrdner() throws Exception {
        var bleibt = beleg(LESE_A, XML_A, true);
        var doppel = beleg(null, null, false);
        EmailAttachment anhang = anhang("rechnung.pdf");
        anhang.setLieferantDokument(doppel);
        anhang = anhangRepository.saveAndFlush(anhang);
        doppel.setAttachment(anhang);
        dokumentRepository.saveAndFlush(doppel);
        Path pdf = imMailOrdner(anhang, "%PDF-1.7 Dummy");

        transaktion.executeWithoutResult(status -> controller().deleteDuplicates(null));

        assertThat(dokumentRepository.findById(doppel.getId())).isEmpty();
        pruefe(bleibt, anhang.getStoredFilename(), XML_A, false);
        assertThat(lade(bleibt).getOriginalDateiname()).isEqualTo("rechnung.pdf");
        assertThat(findeDatei(bleibt)).contains(pdf);
        assertThat(datei(LESE_A)).doesNotExist();
    }

    @Test
    @DisplayName("Aufräumlauf beim Start: der Verweis auf die Original-XML überlebt das Doppel")
    void duplikatService() {
        var bleibt = beleg(LESE_A, null, false);
        var doppel = beleg(LESE_A, XML_A, true);

        aufraeumlauf(null).bereinigeDateiDuplikate();

        assertThat(dokumentRepository.findById(doppel.getId())).isEmpty();
        pruefe(bleibt, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
    }

    @Test
    @DisplayName("DELETE /duplicates: zwei Doppel mit derselben Lesefassung – XML übernommen, Datei nach dem Commit weg")
    void endpunktLoeschtDoppel() {
        var bleibt = beleg(PDF, null, false);
        var doppel1 = beleg(LESE_B, XML_B, true);
        var doppel2 = beleg(LESE_B, XML_B, true);

        transaktion.executeWithoutResult(status -> {
            controller().deleteDuplicates(null);
            assertThat(datei(LESE_B)).exists();
        });

        assertThat(dokumentRepository.findAll()).extracting(LieferantDokument::getId).containsExactly(bleibt.getId());
        assertThat(doppel1.getId()).isNotEqualTo(doppel2.getId());
        pruefe(bleibt, PDF, XML_B, false);
        assertThat(datei(LESE_B)).doesNotExist();
        assertThat(datei(XML_B)).exists();
    }

    @Test
    @DisplayName("DELETE /duplicates: scheitert ein Doppel in der Schleife, bleiben alle Belege und Dateien, 409 nennt die ID")
    void endpunktFehlerInDerSchleife() {
        var bleibt = beleg(PDF, null, false);
        beleg(LESE_A, XML_A, true);
        var mitReklamation = beleg(LESE_B, XML_B, true);
        beleg("uuid_viertes.pdf", null, false);
        var reklamation = new LieferantReklamation();
        reklamation.setLieferant(lieferant);
        reklamation.setLieferschein(mitReklamation);
        reklamation.setErstelltAm(LocalDateTime.of(2026, 12, 1, 8, 0));
        reklamationRepository.saveAndFlush(reklamation);

        assertThatThrownBy(() -> transaktion.executeWithoutResult(status -> controller().deleteDuplicates(null)))
                .isInstanceOfSatisfying(ResponseStatusException.class, fehler -> {
                    assertThat(fehler.getStatusCode().value()).isEqualTo(409);
                    assertThat(fehler.getReason()).contains("Dokument " + mitReklamation.getId(), "nichts gelöscht");
                });

        assertThat(dokumentRepository.count()).isEqualTo(4);
        pruefe(bleibt, PDF, null, false);
        assertThat(datei(LESE_A)).exists();
        assertThat(datei(LESE_B)).exists();
    }

    @Test
    @DisplayName("DELETE /duplicates: Fehler außerhalb der Datenbank – auch dann nichts Halbes, Log nur mit ID und Fehlerart")
    void endpunktFehlerOhneDatenbank(CapturedOutput ausgabe) {
        var bleibt = beleg(PDF, null, false);
        beleg(LESE_A, XML_A, true);
        var zweites = beleg(LESE_B, XML_B, true);
        ERechnungBelegDateien echte = belegDateien;
        belegDateien = mock(ERechnungBelegDateien.class);
        doAnswer(aufruf -> {
            LieferantDokument doppel = aufruf.getArgument(1);
            if (doppel.getId().equals(zweites.getId())) {
                throw new IllegalStateException("Max Mustermann RE-4711");
            }
            echte.uebernimmVomDoppel(aufruf.getArgument(0), doppel);
            return null;
        }).when(belegDateien).uebernimmVomDoppel(any(), any());

        assertThatThrownBy(() -> transaktion.executeWithoutResult(status -> controller().deleteDuplicates(null)))
                .isInstanceOf(ResponseStatusException.class);

        assertThat(dokumentRepository.count()).isEqualTo(3);
        pruefe(bleibt, PDF, null, false);
        assertThat(datei(LESE_A)).exists();
        assertThat(ausgabe.getAll()).contains(zweites.getId() + ": IllegalStateException")
                .doesNotContain("Mustermann", "RE-4711", "Muster GmbH");
    }

    @Test
    @DisplayName("GET und DELETE /duplicates: Lieferschein und Rechnung mit gleicher Nummer und urn:-Nummern sind keine Doppel")
    void endpunktTrenntArtenUndProfilkennungen() {
        var lieferschein = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "RE-4711", "uuid_ls.pdf", null, false);
        var bleibt = beleg(PDF, null, false);
        var urn1 = beleg(LieferantDokumentTyp.RECHNUNG, "urn:cen.eu:en16931:2017", "uuid_u1.pdf", null, false);
        var urn2 = beleg(LieferantDokumentTyp.RECHNUNG, "urn:cen.eu:en16931:2017", "uuid_u2.pdf", null, false);
        var doppel = beleg(LESE_B, XML_B, true);

        var vorschau = controller().findDuplicates().getBody();
        var antwort = transaktion.execute(status -> controller().deleteDuplicates(null)).getBody();

        assertThat(vorschau).containsEntry("duplikateGesamt", 1);
        assertThat(vorschau.get("gruppen")).asInstanceOf(InstanceOfAssertFactories.list(Map.class)).singleElement()
                .satisfies(gruppe -> assertThat(gruppe).containsEntry("behalteId", bleibt.getId())
                        .containsEntry("typ", "RECHNUNG").containsEntry("loescheIds", List.of(doppel.getId())));
        assertThat(antwort).containsEntry("geloescht", 1).containsEntry("gruppenBereinigt", 1);
        assertThat(dokumentRepository.findAll()).extracting(LieferantDokument::getId)
                .containsExactlyInAnyOrder(lieferschein.getId(), bleibt.getId(), urn1.getId(), urn2.getId());
        pruefe(lieferschein, "uuid_ls.pdf", null, false);
    }

    @Test
    @DisplayName("DELETE /duplicates: Mail-Anhänge hängen danach am bleibenden Beleg, die XML im <emailId>/-Ordner bleibt auffindbar")
    void endpunktHaengtMailAnhaengeUm() throws Exception {
        var bleibt = beleg(PDF, null, false);
        var doppel = beleg(LESE_B, null, true);
        EmailAttachment xml = anhang("xrechnung.xml");
        xml.setLieferantDokument(doppel);
        xml.setAiProcessed(true);
        anhangRepository.saveAndFlush(xml);
        doppel.setOriginalXmlDateiname(xml.getStoredFilename());
        dokumentRepository.saveAndFlush(doppel);
        Path pfad = imMailOrdner(xml, "Dummy");

        transaktion.executeWithoutResult(status -> controller().deleteDuplicates(null));

        pruefe(bleibt, PDF, xml.getStoredFilename(), false);
        assertThat(dateien.findeOriginalXml(lade(bleibt))).contains(pfad);
        assertThat(anhangRepository.findByLieferantDokumentId(bleibt.getId())).singleElement()
                .satisfies(anhang -> assertThat(anhang.getAiProcessed()).isTrue());
    }

    @Test
    @DisplayName("DELETE /duplicates: gleiche XML im <emailId>/-Ordner – die Lesefassung geht auf den Beleg mit roher XML über")
    void endpunktVergleichtXmlImMailOrdner() throws Exception {
        var bleibt = beleg(XML_A, null, false);
        var doppel = beleg(LESE_B, null, true);
        EmailAttachment xml = anhang("xrechnung.xml");
        xml.setLieferantDokument(doppel);
        anhangRepository.saveAndFlush(xml);
        doppel.setOriginalXmlDateiname(xml.getStoredFilename());
        dokumentRepository.saveAndFlush(doppel);
        imMailOrdner(xml, "Dummy");

        transaktion.executeWithoutResult(status -> controller().deleteDuplicates(null));

        pruefe(bleibt, LESE_B, XML_A, true);
        assertThat(datei(LESE_B)).exists();
    }

    @Test
    @DisplayName("Aufräumlauf, gleicher Inhalt bei verschiedenen Arten: XML geht über, keine Lesefassung verwaist")
    void inhaltsgleicheVerschiedenerArt() {
        var sonstig = beleg(LieferantDokumentTyp.SONSTIG, null, LESE_A, XML_A, true);
        var bestaetigung = beleg(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1", LESE_B, XML_B, true);
        haengeXmlAn(sonstig, "a.xml");
        haengeXmlAn(bestaetigung, "b.xml");
        var anhangService = mock(EmailAttachmentProcessingService.class);
        when(anhangService.gleicherInhalt(any(), any())).thenReturn(true);

        assertThat(aufraeumlauf(anhangService).bereinigeInhaltsDuplikate().geloescht()).isEqualTo(1);

        assertThat(dokumentRepository.findById(sonstig.getId())).isEmpty();
        pruefe(bestaetigung, LESE_B, XML_B, true);
        assertThat(datei(LESE_A)).doesNotExist();
        assertThat(datei(LESE_B)).exists();
        assertThat(datei(XML_A)).exists();
    }

    private void haengeXmlAn(LieferantDokument beleg, String name) {
        EmailAttachment xml = anhang(name);
        xml.setSizeBytes(5L);
        xml.setLieferantDokument(beleg);
        anhangRepository.saveAndFlush(xml);
    }

    private LieferantDokumentDuplikatService aufraeumlauf(EmailAttachmentProcessingService anhangService) {
        return new LieferantDokumentDuplikatService(dokumentRepository, anhangRepository, reklamationRepository,
                sperreRepository, anhangService, belegDateien, transactionManager);
    }

    private LieferantDokumentController controller() {
        return new LieferantDokumentController(dokumentRepository, geschaeftsdokumentRepository, null, null, null,
                null, null, anhangRepository, null, null, mock(FreigegebeneRechnungSperre.class), belegDateien);
    }
}
