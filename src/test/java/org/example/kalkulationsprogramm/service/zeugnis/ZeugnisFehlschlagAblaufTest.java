package org.example.kalkulationsprogramm.service.zeugnis;

import static org.mockito.Mockito.doAnswer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import java.util.concurrent.CompletableFuture;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Teil;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeugnis;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPruefbedarf.Offen;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Klappt das Auslesen oder Aufteilen nicht, bleibt es nie still: Stand und Meldung für die Glocke. */
public class ZeugnisFehlschlagAblaufTest extends ZeugnisTestBasis {

    private static final String VON_HAND_AUFTEILEN = "Das Zeugnis konnte nicht gelesen werden. Teile es von Hand auf.";
    private static final String MATERIAL_EINTRAGEN =
            "Das Zeugnis konnte nicht gelesen werden. Trag das Material von Hand ein.";
    private static final String PRUEFEN = "Bitte prüf die Aufteilung.";
    private static final String ZWEI = ki(kiTeil("1", "Flachstahl", "1"), kiTeil("2-3", "Rundstahl", "2"));

    @Autowired ZeugnisPruefbedarf pruefbedarf;

    /** Nur die Meldungen dieses Tests: Auf PostgreSQL teilen sich alle eine Datenbank. */
    private Stream<Offen> meldungen() {
        return pruefbedarf.offene(1000).getContent().stream().filter(o -> o.lieferantId().equals(lieferant.getId()));
    }

    private Offen meldung(Long dokument) {
        return meldungen().filter(o -> o.dokumentId().equals(dokument)).findFirst().orElse(null);
    }

    private void gescheitert(Long dokument) {
        tx.executeWithoutResult(s -> positionen.meldeAuslesenGescheitert(dokument));
    }

    private Long ohneGeschaeftsdaten(LieferantDokumentTyp typ) {
        return tx.execute(s -> {
            LieferantDokument d = new LieferantDokument();
            d.setLieferant(em.find(Lieferanten.class, lieferant.getId()));
            d.setTyp(typ);
            d.setOriginalDateiname("zeugnis-muster.pdf");
            d.setUploadDatum(LocalDateTime.of(2026, 9, 3, 8, 0));
            em.persist(d);
            return d.getId();
        });
    }

    @Test
    void ohneKiGiltEinMehrseitigesZeugnisAlsNichtGelesen() {
        Long id = zeugnis(3, flachstahl(), rundstahl());

        Zeugnis z = zeige(id);
        verify(kiAufruf, never()).rufKiMitPrompt(any(), anyString(), anyString());
        assertThat(z.stand()).isEqualTo(ZeugnisStand.NICHT_GELESEN);
        assertThat(z.aufteilbar()).isTrue();
        assertThat(meldung(id).satz()).isEqualTo(VON_HAND_AUFTEILEN);
        assertThat(meldung(id).lieferant()).isEqualTo("Muster Stahl GmbH");
        assertThat(meldung(id).version()).isEqualTo(z.version());
    }

    @Test
    void eineSeiteFotoOderKaputteDateiOhneZeilenGiltAlsNichtGelesen() {
        kiAntwortet(ZWEI);
        Long eineSeite = zeugnis(1);
        Long foto = zeugnis(1);
        legeAb(foto, ".jpg", "bild".getBytes(StandardCharsets.UTF_8));
        liesNeuAus(foto);
        Long kaputt = zeugnis(1);
        legeAb(kaputt, ".pdf", "keine pdf".getBytes(StandardCharsets.UTF_8));
        liesNeuAus(kaputt);
        Long zuGross = zeugnis(61);

        for (Long id : List.of(eineSeite, foto, kaputt, zuGross)) {
            assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.NICHT_GELESEN);
            assertThat(meldung(id).satz()).isEqualTo(MATERIAL_EINTRAGEN);
        }
    }

    @Test
    void gelesenesMeldetSichNicht() {
        kiAntwortet(ZWEI);
        assertThat(zeige(zeugnis(1, flachstahl())).stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(zeige(zeugnis(3, flachstahl(), rundstahl())).stand()).isEqualTo(ZeugnisStand.AUFGETEILT);
        assertThat(meldungen()).isEmpty();
    }

    @Test
    void nurEinNameIstAuchGelesen() {
        Long id = zeugnis(1, ware(null, "Flachstahl", null, null, null, null));
        aendereZeile(id);
        assertThat(meldung(id)).isNull();
    }

    /** Die Einheit der Testware weg: Gelesen wurde dann nur der Name. */
    private void aendereZeile(Long id) {
        tx.executeWithoutResult(s -> em.createQuery("UPDATE LieferantDokumentPosition p SET p.mengeneinheit = null "
                + "WHERE p.geschaeftsdokument.id = :id").setParameter("id", id).executeUpdate());
        gescheitert(id);
        assertThat(ersteZeile(id).einheit()).isNull();
    }

    @Test
    void ganzGescheiterteAnalyseBekommtTeilUndMeldung() {
        Long id = ohneGeschaeftsdaten(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        legeAb(id, ".pdf", TestPdfs.mitSeiten(3));
        assertThat(meldung(id)).as("Die Analyse läuft vielleicht noch").isNull();

        gescheitert(id);

        Zeugnis z = zeige(id);
        assertThat(z.stand()).isEqualTo(ZeugnisStand.NICHT_GELESEN);
        assertThat(z.teile()).singleElement().extracting(Teil::seiten).isNull();
        assertThat(z.aufteilbar()).isTrue();
        assertThat(meldung(id).satz()).isEqualTo(MATERIAL_EINTRAGEN);
        assertThat(meldung(id).beleg()).isEqualTo("zeugnis-muster.pdf");
    }

    @Test
    void gescheiterteAnalyseLaesstDieAufteilungTrotzdemVersuchen() {
        kiAntwortet(ki(kiTeil("1", "Flachstahl", ""), kiTeil("2-3", "Rundstahl", "")));
        Long id = ohneGeschaeftsdaten(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        legeAb(id, ".pdf", TestPdfs.mitSeiten(3));
        gescheitert(id);
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.AUFGETEILT);
        assertThat(meldung(id)).isNull();
    }

    /** Die Analyse rollt zurück und meldet sich trotzdem. */
    @Test
    void meldungUeberlebtDasZurueckrollen() {
        Long id = ohneGeschaeftsdaten(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        tx.executeWithoutResult(s -> {
            positionen.meldeAuslesenGescheitert(id);
            s.setRollbackOnly();
        });
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.NICHT_GELESEN);
    }

    @Test
    void andereBelegeUndAlteZeugnisseBleibenStill() {
        Long rechnung = ohneGeschaeftsdaten(LieferantDokumentTyp.RECHNUNG);
        gescheitert(rechnung);
        assertThat(tx.<ZeugnisAufteilung>execute(s -> em.find(ZeugnisAufteilung.class, rechnung))).isNull();

        Long alt = ohneGeschaeftsdaten(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        istAlt(alt);
        gescheitert(alt);
        assertThat(zeige(alt).stand()).isEqualTo(ZeugnisStand.GANZ);
        assertThat(meldungen()).isEmpty();
    }

    @Test
    void artVonHandUmgestelltOhneErgebnisMeldetSich() {
        Long id = dokument(LieferantDokumentTyp.SONSTIG, "WZ-1");
        legeAb(id, ".pdf", TestPdfs.mitSeiten(1));
        aendere(id, d -> d.setTyp(LieferantDokumentTyp.WERKSTOFFZEUGNIS));
        assertThat(meldung(id).satz()).isEqualTo(MATERIAL_EINTRAGEN);
        assertThat(meldung(id).beleg()).isEqualTo("WZ-1");
    }

    @Test
    void unsichereAufteilungMeldetSichBisJemandSpeichert() {
        kiAntwortet(ki(kiTeil("1", "Flachstahl", "1"), kiTeil("2", "Rundstahl", "2")));
        Long id = zeugnis(3, flachstahl(), rundstahl());
        assertThat(meldung(id).satz()).isEqualTo(PRUEFEN);

        assertThat(teileVonHand(id, "1", "2").stand()).as("Seite 3 bleibt offen").isEqualTo(ZeugnisStand.PRUEFEN);
        assertThat(meldung(id)).isNull();
    }

    @Test
    void neuerFehlschlagHatEineNeueVersionUndErfolgRaeumtAuf() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        long erste = meldung(id).version();
        liesNeuAus(id, flachstahl(), rundstahl());
        assertThat(meldung(id).version()).isGreaterThan(erste);

        kiAntwortet(ZWEI);
        liesNeuAus(id, flachstahl(), rundstahl());
        assertThat(meldung(id)).isNull();
    }

    @Test
    void ausgeblendetesUndLaufendesMeldetSichNichtAbgebrochenesSchon() {
        Long versteckt = zeugnis(3, flachstahl());
        aendere(versteckt, d -> d.setAusgeblendet(true));
        assertThat(meldung(versteckt)).isNull();

        Long id = zeugnis(3, flachstahl());
        lauf(id, LocalDateTime.now().minusMinutes(29));
        assertThat(meldung(id)).isNull();
        lauf(id, LocalDateTime.now().minusMinutes(31));
        assertThat(meldung(id).satz()).isEqualTo(VON_HAND_AUFTEILEN);
        lauf(id, null);
        assertThat(meldung(id)).as("wartet noch, bis er an der Reihe ist").isNull();
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.WIRD_GELESEN);

        Long eineSeite = zeugnis(1, flachstahl());
        lauf(eineSeite, LocalDateTime.now().minusMinutes(31));
        assertThat(meldung(eineSeite).satz()).isEqualTo("Das Lesen wurde unterbrochen. Bitte prüf das Zeugnis.");

        kiAntwortet(ZWEI);
        Long geteilt = zeugnis(3, flachstahl(), rundstahl());
        lauf(geteilt, LocalDateTime.now().minusMinutes(31));
        assertThat(zeige(geteilt).stand()).isEqualTo(ZeugnisStand.PRUEFEN);
        assertThat(meldung(geteilt).satz()).isEqualTo(PRUEFEN);
    }

    private void lauf(Long id, LocalDateTime seit) {
        tx.executeWithoutResult(s -> {
            ZeugnisAufteilung a = em.find(ZeugnisAufteilung.class, id);
            a.setStand(ZeugnisStand.WIRD_GELESEN);
            a.setLaufSeit(seit);
        });
    }

    @Test
    void laedtBegrenztUndZaehltAlle() {
        long vorher = pruefbedarf.offene(1).getTotalElements();
        zeugnis(3, flachstahl());
        zeugnis(3, flachstahl());
        var seite = pruefbedarf.offene(1);
        assertThat(seite.getContent()).hasSize(1);
        assertThat(seite.getTotalElements()).isEqualTo(vorher + 2);
    }

    @Test
    void laufSeitBeginntErstMitDemLauf() {
        kiAntwortet(ZWEI);
        doAnswer(a -> {
            assertThat(aufteilungen.findAll()).anySatisfy(x -> {
                assertThat(x.getStand()).isEqualTo(ZeugnisStand.WIRD_GELESEN);
                assertThat(x.getLaufSeit()).isNotNull();
            });
            return ZWEI;
        }).when(kiAufruf).rufKiMitPrompt(any(), anyString(), anyString());
        assertThat(zeige(zeugnis(3, flachstahl(), rundstahl())).stand()).isEqualTo(ZeugnisStand.AUFGETEILT);
    }

    /** Nach einem Neustart weiß niemand mehr von den wartenden Läufen. */
    @Test
    void wartendeLaeufeWerdenNachgeholt() {
        Long id = zeugnis(3, flachstahl(), rundstahl());
        lauf(id, null);
        kiAntwortet(ZWEI);
        listener.holeNach();
        assertThat(zeige(id).stand()).isEqualTo(ZeugnisStand.AUFGETEILT);
    }

    @Test
    void nieBearbeitetesWirdNachgeholt() {
        Long neu = ohneGeschaeftsdaten(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        aendere(neu, d -> d.setUploadDatum(LocalDateTime.now()));
        Long liegt = ohneGeschaeftsdaten(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        Long alt = ohneGeschaeftsdaten(LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        istAlt(alt);
        tx.executeWithoutResult(s -> em.createQuery("DELETE FROM ZeugnisAufteilung a WHERE a.dokumentId = :id")
                .setParameter("id", liegt).executeUpdate());

        listener.holeNach();

        assertThat(meldung(neu)).as("Die Analyse läuft vielleicht noch").isNull();
        assertThat(meldung(liegt).satz()).isEqualTo(MATERIAL_EINTRAGEN);
        assertThat(meldung(alt)).isNull();
    }

    /** Hält jemand die Sperre, wird das Auslesen trotzdem gespeichert und das Zeugnis danach nachgezogen. */
    @Test
    void gesperrtesZeugnisKipptDasAuslesenNicht() {
        Long id = zeugnis(1, flachstahl());
        tx.executeWithoutResult(s -> {
            aufteilungen.sperre(id);
            CompletableFuture.runAsync(() -> liesNeuAus(id, edelstahl())).join();
        });
        assertThat(tx.<String>execute(s -> positionenVon(id).getFirst().getBezeichnung())).startsWith("Edelstahl");
        assertThat(ersteZeile(id).bezeichnung()).startsWith("Flachstahl");

        listener.holeNach();
        assertThat(ersteZeile(id).bezeichnung()).startsWith("Edelstahl");
    }

    @Test
    void gesperrtesDokumentKipptDasErsteAuslesenNicht() {
        Long id = dokument(LieferantDokumentTyp.SONSTIG, "WZ-1");
        legeAb(id, ".pdf", TestPdfs.mitSeiten(1));
        tx.executeWithoutResult(s -> em.createNativeQuery("UPDATE lieferant_dokument SET typ = 'WERKSTOFFZEUGNIS' "
                + "WHERE id = :id").setParameter("id", id).executeUpdate());
        tx.executeWithoutResult(s -> {
            aufteilungen.sperreZeugnisDokument(id);
            CompletableFuture.runAsync(() -> liesNeuAus(id, edelstahl())).join();
        });
        listener.holeNach();
        assertThat(ersteZeile(id).bezeichnung()).startsWith("Edelstahl");
    }
}
