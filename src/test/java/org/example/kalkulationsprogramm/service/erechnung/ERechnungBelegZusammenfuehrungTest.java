package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.nio.file.Files;
import java.util.List;

import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.service.lieferantduplikat.DoppelZusammenfuehrung;
import org.example.kalkulationsprogramm.service.textbezug.BelegEingeordnet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Regeln von {@link ERechnungBelegDateien#uebernimmVomDoppel}, einmal mit Commit und einmal mit Rollback. */
class ERechnungBelegZusammenfuehrungTest extends DoppelteBelegeTestBasis {

    @Test
    @DisplayName("Bleibender Beleg ohne Original-XML übernimmt die des Doppels, sein PDF bleibt")
    void uebernimmtOriginalXml() {
        var bleibt = beleg(PDF, null, false);
        var doppel = beleg(LESE_B, XML_B, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, PDF, XML_B, false);
        assertThat(datei(LESE_B)).doesNotExist();
        assertThat(datei(XML_B)).exists();
        assertThat(datei(PDF)).exists();
    }

    @Test
    @DisplayName("Hat der bleibende Beleg schon eine Original-XML, bleibt seine – die andere Datei bleibt liegen")
    void eigeneXmlBleibt() {
        var bleibt = beleg(LESE_A, XML_A, true);
        var doppel = beleg(LESE_B, XML_B, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
        assertThat(datei(LESE_B)).doesNotExist();
        assertThat(datei(XML_A)).exists();
        assertThat(datei(XML_B)).exists();
    }

    @Test
    @DisplayName("Dieselbe Datei: Kennzeichen gilt, wenn es bei einem der beiden stand; Datei bleibt")
    void dieselbeDatei() {
        var bleibt = beleg(LESE_A, null, false);
        var doppel = beleg(LESE_A, XML_A, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
    }

    @Test
    @DisplayName("Zeigt der bleibende Beleg die rohe XML, übernimmt er die Lesefassung des Doppels")
    void roheXmlBekommtLesefassung() {
        var bleibt = beleg(XML_A, XML_A, false);
        var doppel = beleg(LESE_B, XML_B, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, LESE_B, XML_A, true);
        assertThat(lade(bleibt).getOriginalDateiname()).isEqualTo("Anzeige " + LESE_B);
        assertThat(datei(LESE_B)).exists();
        assertThat(datei(XML_A)).exists();
    }

    private void fuehreMitDienstZusammen(LieferantDokument bleibt, LieferantDokument doppel) {
        transaktion.executeWithoutResult(status -> {
            LieferantDokument behalten = lade(bleibt);
            behalten.getGeschaeftsdaten().setDatenquelle("XML");
            zusammenfuehrung().fuehreZusammen(new DoppelZusammenfuehrung.Entscheidung(behalten,
                    List.of(lade(doppel)), null), DoppelZusammenfuehrung.Art.GLEICHE_NUMMER);
        });
    }

    @Test
    @DisplayName("Kommt so das PDF des Lieferanten an den Beleg, wird im PDF-Text nach Belegen gesucht")
    void lieferantenPdfLoestTextsucheAus() {
        var bleibt = beleg(LESE_A, XML_A, true);
        fuehreMitDienstZusammen(bleibt, beleg(PDF, null, false));

        pruefe(bleibt, PDF, XML_A, false);
        verify(ereignisse).publishEvent(new BelegEingeordnet(bleibt.getId()));
    }

    @Test
    @DisplayName("Bleibt die Anzeige-Datei gleich, wird nicht erneut gesucht")
    void gleicheAnzeigeLoestKeineTextsucheAus() {
        fuehreMitDienstZusammen(beleg(PDF, null, false), beleg(LESE_B, XML_B, true));

        verifyNoInteractions(ereignisse);
    }

    @Test
    @DisplayName("Das PDF des Lieferanten am Doppel ersetzt die Lesefassung; XML bleibt, alte Lesefassung ist weg")
    void lieferantenPdfErsetztLesefassung() {
        var bleibt = beleg(LESE_A, XML_A, true);
        var doppel = beleg(PDF, XML_B, false);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, PDF, XML_A, false);
        assertThat(lade(bleibt).getOriginalDateiname()).isEqualTo("Anzeige " + PDF);
        assertThat(lade(bleibt).getGeschaeftsdaten().getDokumentNummer()).isEqualTo("RE-4711");
        assertThat(findeDatei(bleibt)).contains(datei(PDF));
        assertThat(datei(LESE_A)).doesNotExist();
        assertThat(datei(XML_A)).exists();
        assertThat(datei(XML_B)).exists();
    }

    @Test
    @DisplayName("Rollback beim Ersetzen: Beleg und Lesefassung wie vorher")
    void rollbackLieferantenPdf() {
        var bleibt = beleg(LESE_A, XML_A, true);
        var doppel = beleg(PDF, null, false);

        transaktion.executeWithoutResult(status -> {
            LieferantDokument stand = lade(bleibt);
            belegDateien.uebernimmVomDoppel(stand, lade(doppel));
            assertThat(stand.getGespeicherterDateiname()).isEqualTo(PDF);
            status.setRollbackOnly();
        });

        pruefe(bleibt, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
        assertThat(datei(PDF)).exists();
    }

    @Test
    @DisplayName("Zeigt ein dritter Beleg die ersetzte Lesefassung, bleibt ihre Datei")
    void dritterBelegZeigtErsetzteLesefassung() {
        var bleibt = beleg(LESE_A, XML_A, true);
        var doppel = beleg(PDF, null, false);
        beleg(LESE_A, XML_A, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, PDF, XML_A, false);
        assertThat(datei(LESE_A)).exists();
    }

    @Test
    @DisplayName("Anderer Typ (Lieferschein mit gleicher Nummer): ersetzt nichts, sein PDF bleibt liegen")
    void andererTypErsetztNichts() {
        var bleibt = beleg(LESE_A, XML_A, true);
        var doppel = beleg(PDF, null, false);
        doppel.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        doppel = dokumentRepository.saveAndFlush(doppel);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
        assertThat(datei(PDF)).exists();
    }

    @Test
    @DisplayName("Das PDF fehlt oder ist keins: nichts umstellen, die Lesefassung bleibt")
    void pdfNichtAuffindbar() throws Exception {
        var bleibt = beleg(LESE_A, XML_A, true);
        var fehlt = beleg("uuid_fehlt.pdf", null, false);
        var keinPdf = beleg("uuid_kein.pdf", null, false);
        Files.writeString(datei("uuid_kein.pdf"), "Dummy");

        fuehreZusammen(bleibt, fehlt);
        fuehreZusammen(bleibt, keinPdf);

        pruefe(bleibt, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
    }

    @Test
    @DisplayName("PDF am Mail-Anhang, aber im Lieferanten-Ordner: auffindbar, der Beleg braucht den Anhang nicht")
    void pdfAmAnhangImLieferantenOrdner() throws Exception {
        var bleibt = beleg(LESE_A, XML_A, true);
        var doppel = beleg(null, null, false);
        EmailAttachment anhang = anhang("rechnung.pdf");
        doppel.setAttachment(anhang);
        doppel = dokumentRepository.saveAndFlush(doppel);
        String name = anhang.getStoredFilename();
        Files.writeString(datei(name), "%PDF-1.7 Dummy");

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, name, XML_A, false);
        assertThat(lade(bleibt).getAttachment()).isNull();
        assertThat(findeDatei(bleibt)).contains(datei(name));
    }

    @Test
    @DisplayName("Der bleibende Beleg hängt an einem anderen Mail-Anhang: Der ginge vor, also nichts umstellen")
    void andererAnhangGehtVor() {
        var bleibt = beleg(LESE_A, XML_A, true);
        bleibt.setAttachment(anhang("anderes.pdf"));
        bleibt = dokumentRepository.saveAndFlush(bleibt);
        var doppel = beleg(PDF, null, false);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
        assertThat(datei(PDF)).exists();
    }

    @Test
    @DisplayName("Zeigt noch ein dritter Beleg die Lesefassung, bleibt die Datei")
    void dritterBelegZeigtDieDatei() {
        var bleibt = beleg(PDF, null, false);
        var doppel = beleg(LESE_B, XML_B, true);
        beleg(LESE_B, XML_B, true);

        fuehreZusammen(bleibt, doppel);

        assertThat(datei(LESE_B)).exists();
    }

    @Test
    @DisplayName("Rollback: keine Datei weg, beide Belege wie vorher")
    void rollback() {
        var bleibt = beleg(PDF, null, false);
        var doppel = beleg(LESE_B, XML_B, true);

        transaktion.executeWithoutResult(status -> {
            belegDateien.uebernimmVomDoppel(lade(bleibt), lade(doppel));
            status.setRollbackOnly();
        });

        pruefe(bleibt, PDF, null, false);
        assertThat(datei(LESE_B)).exists();
    }

    @Test
    @DisplayName("Andere Art und andere Datei: nichts übernehmen, keine Datei löschen")
    void andereArtUndAndereDatei() {
        var bleibt = beleg(PDF, null, false);
        var doppel = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "RE-4711", LESE_B, XML_B, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, PDF, null, false);
        assertThat(datei(LESE_B)).exists();
        assertThat(datei(XML_B)).exists();
    }

    @Test
    @DisplayName("Andere Art, aber dieselbe Datei: XML und Kennzeichen gehen über")
    void andereArtDieselbeDatei() {
        var bleibt = beleg(LieferantDokumentTyp.WERKSTOFFZEUGNIS, "Z-1", LESE_A, null, false);
        var doppel = beleg(LieferantDokumentTyp.SONSTIG, null, LESE_A, XML_A, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
    }

    @Test
    @DisplayName("Rohe XML ohne Vermerk: Die eigene XML wird das Original, die Lesefassung einer anderen XML passt nicht dazu")
    void roheXmlOhneVermerkBehaeltIhrOriginal() throws Exception {
        Files.writeString(datei(XML_B), "anderer Inhalt");
        var bleibt = beleg(XML_A, null, false);
        var doppel = beleg(LESE_B, XML_B, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, XML_A, XML_A, false);
        assertThat(datei(LESE_B)).doesNotExist();
        assertThat(datei(XML_A)).exists();
        assertThat(datei(XML_B)).exists();
    }

    @Test
    @DisplayName("Rohe XML ohne Vermerk, das Doppel hat dieselbe XML: Lesefassung geht über, Original bleibt die eigene")
    void roheXmlOhneVermerkMitGleicherXml() {
        var bleibt = beleg(XML_A, null, false);
        var doppel = beleg(LESE_B, XML_B, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, LESE_B, XML_A, true);
        assertThat(datei(LESE_B)).exists();
    }

    @Test
    @DisplayName("Fehlt eine der XML-Dateien, ist die Gleichheit nicht belegt: rohe XML bleibt die Anzeige")
    void gleichheitNichtBelegt() throws Exception {
        Files.delete(datei(XML_B));
        var bleibt = beleg(XML_A, null, false);
        var doppel = beleg(LESE_B, XML_B, true);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, XML_A, XML_A, false);
    }

    @Test
    @DisplayName("Rohe XML als Anzeige: Das PDF des Lieferanten ersetzt sie, die XML bleibt als Original liegen")
    void lieferantenPdfErsetztRoheXml() {
        var bleibt = beleg(XML_A, null, false);
        var doppel = beleg(PDF, XML_B, false);

        fuehreZusammen(bleibt, doppel);

        pruefe(bleibt, PDF, XML_A, false);
        assertThat(datei(XML_A)).exists();
        assertThat(datei(XML_B)).exists();
    }
}
