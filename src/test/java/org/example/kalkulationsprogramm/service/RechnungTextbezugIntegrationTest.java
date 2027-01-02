package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.service.textbezug.RechnungTextbezug;
import org.example.kalkulationsprogramm.service.textbezug.TestRechnungPdf;
import org.example.kalkulationsprogramm.service.textbezug.TextbezugAuswahl;
import org.example.kalkulationsprogramm.service.textbezug.TextbezugListener;
import org.example.kalkulationsprogramm.service.textbezug.TextbezugNachlauf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Der ganze Weg gegen eine echte (H2-)Datenbank: Beleg einordnen → Ereignis nach dem Commit → Nummer im
 * PDF-Text → Verknüpfung gespeichert. Die PDFs entstehen im Test, alle Nummern sind erfunden.
 */
@Import({ RechnungTextbezug.class, TextbezugAuswahl.class, TextbezugListener.class, TextbezugNachlauf.class,
        RechnungsVorschlagService.class })
class RechnungTextbezugIntegrationTest extends BelegKettenTestBasis {

    private static final LocalDate RECHNUNGSDATUM = LocalDate.of(2026, 7, 31);
    private static final String TEXT = "Rechnung RE-2026-0815\nUrsprünglicher Auftrag AU-2026-1234\nMax Mustermann";

    @TempDir
    static Path uploads;

    @DynamicPropertySource
    static void ordner(DynamicPropertyRegistry r) {
        r.add("upload.path", () -> uploads.toString());
        r.add("file.upload-dir", () -> uploads.toString());
        r.add("file.mail-attachment-dir", () -> uploads.resolve("attachments").toString());
    }

    @Autowired private BelegZuordnungService zuordnung;
    @Autowired private TextbezugNachlauf nachlauf;
    @Autowired private RechnungsVorschlagService vorschlaege;
    @MockitoSpyBean private LieferantDokumentDateiService dateien;

    private Long lieferantId;

    @BeforeEach
    void legeLieferantAn() {
        lieferantId = lieferant("Muster GmbH");
    }

    @AfterEach
    void loeschePositionen() {
        tx.executeWithoutResult(s -> em.createQuery("DELETE FROM LieferantDokumentPosition").executeUpdate());
    }

    private Long rechnung(String pdfText) throws Exception {
        Long id = dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-2026-0815", RECHNUNGSDATUM, "500.00",
                "595.00");
        TestRechnungPdf.schreibe(uploads.resolve("rechnung-" + id + ".pdf"), pdfText);
        aendere(id, d -> {
            d.setGespeicherterDateiname("rechnung-" + id + ".pdf");
            d.getGeschaeftsdaten().setDatenquelle("ZUGFERD");
        });
        return id;
    }

    private Long ab(Long lieferant, String nummer) {
        return dokument(lieferant, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, nummer, LocalDate.of(2026, 7, 1),
                "500.00", "595.00");
    }

    private Long lieferschein(String nummer) {
        return dokument(lieferantId, LieferantDokumentTyp.LIEFERSCHEIN, nummer, LocalDate.of(2026, 7, 15), null, null);
    }

    private void aendere(Long id, java.util.function.Consumer<LieferantDokument> aenderung) {
        tx.executeWithoutResult(s -> {
            LieferantDokument d = dokumentRepository.findById(id).orElseThrow();
            aenderung.accept(d);
            dokumentRepository.save(d);
        });
    }

    /** Wie beim Import: in der Transaktion angemeldet, eingeordnet wird nach dem Commit. */
    private void ordneEin(Long id) {
        tx.executeWithoutResult(s -> zuordnung.ordneEin(dokumentRepository.findById(id).orElseThrow()));
    }

    private List<Long> vorgaenger(Long id) {
        return tx.execute(s -> dokumentRepository.findById(id).orElseThrow().getVerknuepfteDokumente().stream()
                .map(LieferantDokument::getId).sorted().toList());
    }

    @Test
    void auftragsnummerNurImTextWirdZugeordnet() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        ab(lieferantId, "AU-2026-7777");
        ab(lieferant("Beispiel KG"), "AU-2026-1234");
        Long rechnung = rechnung(TEXT);

        ordneEin(rechnung);

        assertThat(vorgaenger(rechnung)).containsExactly(ab);
    }

    @Test
    void neuAnalyseUndBearbeitenLoesenDieSucheAuchAus() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long rechnung = rechnung(TEXT);

        tx.executeWithoutResult(s -> verknuepfungSpy.performRelink(dokumentRepository.findById(rechnung).orElseThrow()));

        assertThat(vorgaenger(rechnung)).containsExactly(ab);
    }

    @Test
    void neuVerknuepfenVonHandSuchtAuchImText() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long rechnung = rechnung(TEXT);
        Long andererLieferant = lieferant("Beispiel KG");

        tx.executeWithoutResult(s -> verknuepfungSpy.relinkDokumenteByLieferant(andererLieferant));
        assertThat(vorgaenger(rechnung)).isEmpty();
        tx.executeWithoutResult(s -> verknuepfungSpy.relinkDokumenteByLieferant(lieferantId));

        assertThat(vorgaenger(rechnung)).containsExactly(ab);
    }

    @Test
    void neuVerknuepfenAllerLieferantenSuchtImTextNurOhneNachlauf() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long rechnung = rechnung(TEXT);

        tx.executeWithoutResult(s -> verknuepfungSpy.relinkAlleDokumenteOhneTextsuche());
        assertThat(vorgaenger(rechnung)).isEmpty();
        tx.executeWithoutResult(s -> verknuepfungSpy.relinkAlleDokumente());

        assertThat(vorgaenger(rechnung)).containsExactly(ab);
    }

    @Test
    void rollbackOrdnetNichtsZu() throws Exception {
        ab(lieferantId, "AU-2026-1234");
        Long rechnung = rechnung(TEXT);

        tx.executeWithoutResult(s -> {
            verknuepfungSpy.performRelink(dokumentRepository.findById(rechnung).orElseThrow());
            s.setRollbackOnly();
        });

        assertThat(vorgaenger(rechnung)).isEmpty();
    }

    @Test
    void spaeterEintreffendeAbUndLieferscheineKommenDazu() throws Exception {
        Long rechnung = rechnung(TEXT + "\nLieferscheine LS-70001, LS-70002");
        ordneEin(rechnung);
        assertThat(vorgaenger(rechnung)).isEmpty();

        Long ab = ab(lieferantId, "AU-2026-1234");
        ordneEin(ab);
        assertThat(vorgaenger(rechnung)).containsExactly(ab);

        Long ls1 = lieferschein("LS-70001");
        ordneEin(ls1);
        Long ls2 = lieferschein("LS-70002");
        ordneEin(ls2);
        assertThat(vorgaenger(rechnung)).containsExactly(ab, ls1, ls2);
    }

    @Test
    void vonHandGeloestesPaarBleibtGeloest() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long rechnung = rechnung(TEXT);
        ordneEin(rechnung);

        vorschlaege.haengeAb(rechnung, null);
        ordneEin(rechnung);
        ordneEin(ab);

        assertThat(vorgaenger(rechnung)).isEmpty();
    }

    @Test
    void waehrendDesLesensGeloestOderGeaendertGilt() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long ls = lieferschein("LS-70001");
        Long rechnung = rechnung(TEXT + "\nLS-70001");
        AtomicBoolean erstes = new AtomicBoolean(true);
        doAnswer(aufruf -> {
            Object pfad = aufruf.callRealMethod();
            if (erstes.getAndSet(false)) {
                // Zwischen Laden und Verknüpfen: Paar gesperrt, Lieferschein bekommt eine andere Nummer
                Thread nutzer = new Thread(() -> {
                    tx.executeWithoutResult(s -> sperreRepository.save(
                            new LieferantDokumentVerknuepfungSperre(rechnung, ab, LocalDateTime.now())));
                    aendere(ls, d -> d.getGeschaeftsdaten().setDokumentNummer("LS-99999"));
                });
                nutzer.start();
                nutzer.join();
            }
            return pfad;
        }).when(dateien).findePdf(any());

        ordneEin(rechnung);

        assertThat(erstes).isFalse();
        assertThat(vorgaenger(rechnung)).isEmpty();
    }

    @Test
    void nurGleicherBetragBleibtEinVorschlag() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long rechnung = rechnung("Rechnung ohne Auftragsnummer, Kunden-Nr. AU-2026-1234");

        ordneEin(rechnung);

        assertThat(vorgaenger(rechnung)).isEmpty();
        var vorschlag = tx.execute(s -> vorschlaege.bewerte(
                List.of(dokumentRepository.findById(ab).orElseThrow()),
                List.of(dokumentRepository.findById(rechnung).orElseThrow()), vorschlaege.neuerSpeicher(List.of())));
        assertThat(vorschlag).singleElement().satisfies(v -> {
            assertThat(v.trefferquote()).isPositive();
            assertThat(v.einschaetzung().sicher()).isFalse();
        });
    }

    @Test
    void lesefassungUndKiRechnungBleibenUnveraendert() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long lesefassung = rechnung(TEXT);
        aendere(lesefassung, d -> d.setLesefassung(true));
        Long ki = rechnung(TEXT);
        aendere(ki, d -> d.getGeschaeftsdaten().setDatenquelle("AI"));

        ordneEin(lesefassung);
        ordneEin(ki);
        ordneEin(ab);

        assertThat(vorgaenger(lesefassung)).isEmpty();
        assertThat(vorgaenger(ki)).isEmpty();
        verify(dateien, never()).findePdf(any());
    }

    @Test
    void pdfOhneTextDefektOderFehlendStoertNicht() throws Exception {
        ab(lieferantId, "AU-2026-1234");
        Long ohneText = rechnung("");
        Long defekt = rechnung(TEXT);
        Files.writeString(uploads.resolve("rechnung-" + defekt + ".pdf"), "%PDF-1.7 kaputt");
        Long fehlt = rechnung(TEXT);
        Files.delete(uploads.resolve("rechnung-" + fehlt + ".pdf"));

        for (Long id : List.of(ohneText, defekt, fehlt)) {
            ordneEin(id);
            assertThat(vorgaenger(id)).isEmpty();
        }
    }

    @Test
    void nachlaufPrueftNurERechnungenOhneNummern() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long treffer = rechnung(TEXT);
        aendere(treffer, d -> {
            d.getGeschaeftsdaten().setBestellnummer(" ");
            d.getGeschaeftsdaten().setReferenzNummer("");
        });
        Long offen = rechnung("ohne Nummer");
        Long mitNummer = rechnung(TEXT);
        aendere(mitNummer, d -> d.getGeschaeftsdaten().setBestellnummer("B-4711"));

        var ergebnis = nachlauf.laufe();

        assertThat(ergebnis).isEqualTo(new TextbezugNachlauf.Ergebnis(1, 1, 0, 0, 0, 0));
        assertThat(vorgaenger(treffer)).containsExactly(ab);
        assertThat(vorgaenger(offen)).isEmpty();
        assertThat(vorgaenger(mitNummer)).isEmpty();
        // Zweiter Lauf ändert nichts mehr
        assertThat(nachlauf.laufe().zugeordnet()).isZero();
    }

    @Test
    void gespeichertePositionenKommenAusDerDatenbank() throws Exception {
        Long ab = ab(lieferantId, "AU-2026-1234");
        Long rechnung = rechnung("ohne Nummer");
        for (Long id : List.of(ab, rechnung)) {
            tx.executeWithoutResult(s -> {
                for (int nr = 1; nr <= 3; nr++) {
                    var p = new LieferantDokumentPosition();
                    p.setGeschaeftsdokument(geschaeftsdokumentRepository.findById(id).orElseThrow());
                    p.setPositionNr(nr);
                    p.setPositionsArt(PositionsArt.WARE);
                    p.setExterneArtikelnummer("ART-100" + nr);
                    p.setBezeichnung("Flachstahl Muster " + nr);
                    p.setMenge(new BigDecimal(nr));
                    p.setMengeneinheit("Stück");
                    em.persist(p);
                }
            });
        }

        var vorschlag = tx.execute(s -> vorschlaege.bewerte(
                List.of(dokumentRepository.findById(ab).orElseThrow()),
                List.of(dokumentRepository.findById(rechnung).orElseThrow()), vorschlaege.neuerSpeicher(List.of())));

        assertThat(vorschlag.get(0).einschaetzung().gruende()).contains("3 von 3 Positionen gleich", "Gleiche Mengen");
    }
}
