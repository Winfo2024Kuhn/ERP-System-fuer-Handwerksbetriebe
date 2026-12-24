package org.example.kalkulationsprogramm.service.beleg;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAudit;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.BelegAuditChainStateRepository;
import org.example.kalkulationsprogramm.repository.BelegAuditRepository;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.BelegAuditChainVerifier;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

/**
 * Korrektur des Bestands gegen eine echte (H2-)Datenbank samt Prüfprotokoll. Der Nachlauf schreibt je Beleg in eigener
 * Transaktion, deshalb ohne Test-Transaktion; der Test räumt selbst auf. Nur Dummy-Daten.
 */
@DataJpaTest
@ExtendWith(OutputCaptureExtension.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({MwstSatzNachlauf.class, BelegAuditService.class, BelegAuditChainVerifier.class})
class MwstSatzNachlaufTest {

    @Autowired private MwstSatzNachlauf nachlauf;
    @Autowired private BelegAuditChainVerifier verifier;
    @Autowired private BelegRepository belege;
    @Autowired private BelegPositionRepository positionen;
    @Autowired private BelegAuditRepository protokoll;
    @Autowired private BelegAuditChainStateRepository kettenkopf;
    @Autowired private LieferantenRepository lieferanten;
    @Autowired private LieferantDokumentRepository dokumente;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoSpyBean private BelegAuditService auditService;
    @MockitoSpyBean private LieferantGeschaeftsdokumentRepository rechnungen;

    @AfterEach
    void raeumeAuf() {
        dokumente.deleteAll();
        lieferanten.deleteAll();
        // Das Prüfprotokoll kennt bewusst kein Löschen – hier nur die Testdatenbank leeren.
        new TransactionTemplate(transactionManager).executeWithoutResult(
                status -> entityManager.createQuery("DELETE FROM BelegAudit").executeUpdate());
        kettenkopf.deleteAll();
        positionen.deleteAll();
        belege.deleteAll();
    }

    @Test
    @DisplayName("Offener Beleg: 0,19 wird 19, ein zweiter Lauf schreibt nichts, die Kette bleibt intakt")
    void korrigiertEinmalMitProtokoll() {
        Long id = beleg("0.19", false, BelegStatus.VALIDIERT);

        nachlauf.laufe();
        nachlauf.laufe();

        assertThat(satz(id)).isEqualByComparingTo("19");
        List<BelegAudit> eintraege = protokoll.findByBelegIdOrderByGeaendertAmDesc(id);
        assertThat(eintraege).hasSize(1);
        assertThat(eintraege.get(0).getAenderungsgrund())
                .isEqualTo("Automatische Korrektur: MwSt-Satz 0,19 -> 19 (Issue #577)");
        assertThat(eintraege.get(0).getMwstSatz()).isEqualByComparingTo("19");
        assertThat(eintraege.get(0).getGeaendertVon()).isNull();
        assertThat(verifier.verify().isIntakt()).isTrue();
    }

    @Test
    @DisplayName("Festgeschriebene Belege samt Positionen, richtige Sätze, 0 und leer bleiben unberührt")
    void laesstAndereInRuhe() {
        Long fest = beleg("0.19", true, BelegStatus.VALIDIERT);
        Long festePosition = position(fest, "0.19");
        Long richtig = beleg("19", false, BelegStatus.VALIDIERT);
        Long steuerfrei = beleg("0", false, BelegStatus.NEU);
        Long ohne = beleg(null, false, BelegStatus.NEU);

        nachlauf.laufe();

        assertThat(satz(fest)).isEqualByComparingTo("0.19");
        assertThat(positionen.findById(festePosition).orElseThrow().getMwstSatz()).isEqualByComparingTo("0.19");
        assertThat(satz(richtig)).isEqualByComparingTo("19");
        assertThat(satz(steuerfrei)).isEqualByComparingTo("0");
        assertThat(satz(ohne)).isNull();
        assertThat(protokoll.findByBelegIdOrderByGeaendertAmDesc(fest)).isEmpty();
        assertThat(protokoll.findByBelegIdOrderByGeaendertAmDesc(richtig)).isEmpty();
    }

    @Test
    @DisplayName("Positionen werden umgerechnet, die gespeicherten Firmenbeträge nicht")
    void positionenMitProtokollOhneBetraegeZuAendern(CapturedOutput ausgabe) {
        Long id = mischbeleg("19");
        Long falsch = position(id, "0.19");
        Long richtig = position(id, "7");

        nachlauf.laufe();
        nachlauf.laufe();

        assertThat(positionen.findById(falsch).orElseThrow().getMwstSatz()).isEqualByComparingTo("19");
        assertThat(positionen.findById(richtig).orElseThrow().getMwstSatz()).isEqualByComparingTo("7");
        assertThat(belege.findById(id).orElseThrow().getBetragFirmaNetto()).isEqualByComparingTo("11.88");
        assertThat(protokoll.findByBelegIdOrderByGeaendertAmDesc(id)).singleElement()
                .extracting(BelegAudit::getAenderungsgrund)
                .isEqualTo("Automatische Korrektur: MwSt-Satz bei 1 Position(en) in Prozent umgerechnet, "
                        + "Firmenanteil netto bitte prüfen (Issue #577)");
        assertThat(ausgabe).contains("Beleg " + id + ": Firmenanteil (netto)");
        assertThat(verifier.verify().isIntakt()).isTrue();
    }

    @Test
    @DisplayName("Lieferantenrechnung mit 7 (= 700 %) wird 0,07, auch wenn sie genehmigt ist")
    void lieferantenrechnungAlsAnteil() {
        Long falsch = rechnung("7");
        Long richtig = rechnung("0.19");

        nachlauf.laufe();

        LieferantGeschaeftsdokument korrigiert = rechnungen.findById(falsch).orElseThrow();
        assertThat(korrigiert.getMwstSatz()).isEqualByComparingTo("0.07");
        assertThat(korrigiert.getGenehmigt()).isTrue();
        assertThat(korrigiert.getBetragBrutto()).isEqualByComparingTo("107.00");
        assertThat(rechnungen.findById(richtig).orElseThrow().getMwstSatz()).isEqualByComparingTo("0.19");
    }

    @Test
    @DisplayName("Ein Beleg, der scheitert, bleibt ganz unverändert und hält die anderen nicht auf")
    void fehlerHaeltDieAnderenNichtAuf() {
        Long kaputt = beleg("0.19", false, BelegStatus.NEU);
        Long gut = beleg("0.07", false, BelegStatus.NEU);
        doThrow(new IllegalStateException("Protokoll weg")).when(auditService)
                .protokolliereAenderung(argThat(b -> b != null && kaputt.equals(b.getId())), any(), any(), any());

        nachlauf.laufe();

        assertThat(satz(kaputt)).isEqualByComparingTo("0.19");
        assertThat(satz(gut)).isEqualByComparingTo("7");
    }

    @Test
    @DisplayName("Positionen: Das UPDATE fasst nur den Satz an, eine gleichzeitige Handy-Auswahl bleibt erhalten")
    void positionenOhneAndereSpaltenZuSchreiben(CapturedOutput ausgabe) {
        position(beleg("19", false, BelegStatus.NEU), "0.19");

        nachlauf.laufe();

        assertThat(ausgabe.toString().lines().filter(z -> z.contains("update beleg_position"))).singleElement()
                .asString().contains("mwst_satz").doesNotContain("ist_fuer_firma");
    }

    @Test
    @DisplayName("Gerundete Sätze wie 0,11 (war 10,7 %) werden nicht geraten, nur gemeldet")
    void unklareSaetzeBleibenUndWerdenGemeldet(CapturedOutput ausgabe) {
        Long unklar = beleg("0.11", false, BelegStatus.VALIDIERT);
        Long gemischt = beleg("0.19", false, BelegStatus.VALIDIERT);
        Long unklarePosition = position(gemischt, "0.06");

        nachlauf.laufe();

        assertThat(satz(unklar)).isEqualByComparingTo("0.11");
        assertThat(protokoll.findByBelegIdOrderByGeaendertAmDesc(unklar)).isEmpty();
        assertThat(satz(gemischt)).isEqualByComparingTo("19");
        assertThat(positionen.findById(unklarePosition).orElseThrow().getMwstSatz()).isEqualByComparingTo("0.06");
        assertThat(protokoll.findByBelegIdOrderByGeaendertAmDesc(gemischt)).singleElement()
                .extracting(BelegAudit::getAenderungsgrund)
                .isEqualTo("Automatische Korrektur: MwSt-Satz 0,19 -> 19 (Issue #577)");
        assertThat(ausgabe).contains("MwSt-Satz unklar, bitte prüfen – Belege [" + unklar + ", " + gemischt + "]");
    }

    @Test
    @DisplayName("Zwischen Suche und Sperre festgeschrieben: Der Beleg bleibt unverändert und ohne Eintrag")
    void inzwischenFestgeschrieben() {
        Long id = beleg("0.19", false, BelegStatus.VALIDIERT);
        Long position = position(id, "0.19");
        doAnswer(aufruf -> {
            TransactionTemplate abschluss = new TransactionTemplate(transactionManager);
            abschluss.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
            abschluss.executeWithoutResult(status -> belege.findById(id).orElseThrow().setFestgeschrieben(true));
            return aufruf.callRealMethod();
        }).when(AopTestUtils.<BelegAuditService>getUltimateTargetObject(auditService)).sperreKette(); // am Proxy nur mit Transaktion

        nachlauf.laufe();

        assertThat(satz(id)).isEqualByComparingTo("0.19");
        assertThat(positionen.findById(position).orElseThrow().getMwstSatz()).isEqualByComparingTo("0.19");
        assertThat(protokoll.findByBelegIdOrderByGeaendertAmDesc(id)).isEmpty();
    }

    @Test
    @DisplayName("Scheitern die Lieferantenrechnungen, bleiben die Belege korrigiert und der Hinweis ist da")
    void fehlerAnRechnungenVerliertDenHinweisNicht(CapturedOutput ausgabe) {
        Long id = mischbeleg("0.19");
        position(id, "0.19");
        rechnung("7");
        doThrow(new IllegalStateException("Datenbank weg")).when(rechnungen).ersetzeMwstSatz(any(), any());

        assertThatThrownBy(() -> nachlauf.laufe()).isInstanceOf(IllegalStateException.class);

        assertThat(satz(id)).isEqualByComparingTo("19");
        assertThat(protokoll.findByBelegIdOrderByGeaendertAmDesc(id)).singleElement()
                .extracting(BelegAudit::getAenderungsgrund).asString().contains("Firmenanteil netto bitte prüfen");
        assertThat(ausgabe).contains("Beleg " + id + ": Firmenanteil (netto)");
    }

    /** Teils Firma, teils privat; der Firmenanteil ist noch mit 0,19 % gerechnet. */
    private Long mischbeleg(String satz) {
        Beleg b = belege.findById(beleg(satz, false, BelegStatus.VALIDIERT)).orElseThrow();
        b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
        b.setBetragFirmaNetto(new BigDecimal("11.88"));
        b.setBetragFirmaBrutto(new BigDecimal("11.90"));
        return belege.saveAndFlush(b).getId();
    }

    private BigDecimal satz(Long id) {
        return belege.findById(id).orElseThrow().getMwstSatz();
    }

    private Long beleg(String satz, boolean festgeschrieben, BelegStatus status) {
        Beleg b = new Beleg();
        b.setStatus(status);
        b.setFestgeschrieben(festgeschrieben);
        b.setUploadDatum(LocalDateTime.of(2026, 9, 1, 8, 0));
        b.setBeschreibung("Tanken");
        b.setBetragBrutto(new BigDecimal("11.90"));
        b.setMwstSatz(satz == null ? null : new BigDecimal(satz));
        return belege.saveAndFlush(b).getId();
    }

    private Long position(Long belegId, String satz) {
        BelegPosition p = new BelegPosition();
        p.setBeleg(belege.findById(belegId).orElseThrow());
        p.setBeschreibung("Schrauben");
        p.setBetragBrutto(new BigDecimal("11.90"));
        p.setMwstSatz(new BigDecimal(satz));
        p.setIstFuerFirma(true);
        return positionen.saveAndFlush(p).getId();
    }

    private Long rechnung(String satz) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster GmbH " + satz);
        LieferantDokument d = new LieferantDokument();
        d.setLieferant(lieferanten.saveAndFlush(lieferant));
        d.setTyp(LieferantDokumentTyp.RECHNUNG);
        d.setUploadDatum(LocalDateTime.of(2026, 9, 1, 8, 0));
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokument(dokumente.saveAndFlush(d));
        gd.setBetragBrutto(new BigDecimal("107.00"));
        gd.setMwstSatz(new BigDecimal(satz));
        gd.setGenehmigt(true);
        return rechnungen.saveAndFlush(gd).getId();
    }
}
