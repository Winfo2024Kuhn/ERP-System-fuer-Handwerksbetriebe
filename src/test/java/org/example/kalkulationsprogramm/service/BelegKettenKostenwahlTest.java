package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto.KostenZuordnung;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegAnteilWunsch;
import org.example.kalkulationsprogramm.service.beleg.BelegkostenZuordnung;
import org.example.kalkulationsprogramm.service.beleg.KostenstellenVorschlag;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Kosten, die in der Kasse gewählt werden: ab wann sie zählen, und was an einer vorhandenen Rechnung stehen bleibt. */
@Import({BelegkostenZuordnung.class, BelegAnteilWunsch.class})
class BelegKettenKostenwahlTest extends BelegKettenTestBasis {

    private static final LocalDate TAG = LocalDate.of(2026, 6, 10);
    private static final String SCHON_ZUGEORDNET = "Die Kosten dieser Rechnung sind unter Bestellungen schon "
            + "zugeordnet. Ändere sie dort und lass Projekt und Kostenstelle hier, wie sie waren.";
    private static final String LAGER = "Diese Rechnung ist als Lagerbestellung markiert. Nimm das zuerst unter "
            + "Bestellungen zurück, dann kannst du Projekt oder Kostenstelle wählen.";

    @Autowired private BelegkostenZuordnung belegkosten;
    @MockitoBean private KostenstellenVorschlag vorschlag;
    @MockitoSpyBean private LieferantGeschaeftsdokumentRepository geschaeftsdaten;

    private Long lieferantId;
    private Long fuhrpark;
    private Long werkstatt;

    @BeforeEach
    void grunddaten() {
        lieferantId = lieferant("Muster GmbH");
        fuhrpark = kostenstelle("Fuhrpark");
        werkstatt = kostenstelle("Werkstatt");
    }

    // ---------- Ungeprüfte Rechnung ----------

    @Test
    void ungepruefteRechnung_wahlBleibtGespeichert_zaehltAberErstNachDemPruefen() {
        Long id = bar(b -> { });

        assertThat(speichern(id, r -> r.setKostenZuordnung(kosten(fuhrpark))).getZuordnung().kostenstelleId())
                .isEqualTo(fuhrpark);
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");

        assertThat(aendern(id, r -> { }).getZuordnung().kostenstelleId()).isEqualTo(fuhrpark);
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
    }

    @Test
    void ungeprueftAufgeteilt_zaehltNicht_kassenbonSchon() {
        Long rechnung = bar(b -> { });
        Long bon = bar(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.BELEG);
            b.setBelegNummer("BON-1");
        });
        tx.executeWithoutResult(s -> List.of(rechnung, bon).forEach(id ->
                em.persist(anteil(belegRepository.findById(id).orElseThrow(), fuhrpark, 60, null, 1))));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("60.00");
        assertThat(anzahl(fuhrpark)).isEqualTo(1);
    }

    // ---------- Vorhandene Rechnung mit eigener Zuordnung ----------

    @Test
    void vorhandeneRechnungSchonAufgeteilt_andereWahl409_ohneWahlBleibtDieAufteilung() {
        Long ausDerMail = mailRechnung();
        ordneDokumentZu(ausDerMail, fuhrpark, 60, null);
        ordneDokumentZu(ausDerMail, werkstatt, 40, null);
        Long id = bar(b -> { });

        abgelehnt(id, kosten(fuhrpark), SCHON_ZUGEORDNET);
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("60.00");

        // Wahl wieder weggenommen: Prüfen geht, die Rechnung behält ihre Aufteilung.
        assertThat(aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(null, null))).getZuordnung().anzahl())
                .isEqualTo(2);
        assertThat(summe(werkstatt, 2026)).isEqualByComparingTo("40.00");
    }

    @Test
    void vorhandeneRechnung_dieselbeKostenstelle_istKeineAenderung() {
        ordneDokumentZu(mailRechnung(), fuhrpark, 100, null);
        Long id = bar(b -> { });

        aendern(id, r -> r.setKostenZuordnung(kosten(fuhrpark)));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
    }

    @Test
    void vorhandeneRechnungFuersLager_409_undBleibtFuersLager() {
        Long ausDerMail = mailRechnung();
        fuersLager(ausDerMail);
        Long id = bar(b -> { });

        abgelehnt(id, kosten(fuhrpark), LAGER);
        aendern(id, r -> r.setKostenZuordnung(new KostenZuordnung(null, null)));

        assertThat(tx.<Boolean>execute(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .getLagerbestellung())).isTrue();
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("0");
    }

    @Test
    void eigeneRechnungFuersLager_409() {
        Long id = bar(b -> { });
        aendern(id, r -> { });
        fuersLager(datenZu(id).getId());

        abgelehnt(id, kosten(fuhrpark), LAGER);
    }

    /** Wie unter Bestellungen: Die Genehmigung sagt, dass der Betrag stimmt, nicht wofür er war. */
    @Test
    void genehmigteRechnungOhneZuordnung_darfZugeordnetWerden() {
        Long ausDerMail = mailRechnung();
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(ausDerMail).orElseThrow()
                .setGenehmigt(true));

        aendern(bar(b -> { }), r -> r.setKostenZuordnung(kosten(fuhrpark)));

        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
    }

    // ---------- Doppelter Lieferschein ----------

    @Test
    void doppelterLieferschein_kostenBleibenAmBeleg() {
        Long ausDerMail = dokument(lieferantId, LieferantDokumentTyp.LIEFERSCHEIN, "RE-1", TAG, null, null);
        Long id = bar(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            b.setKostenstelle(em.find(Kostenstelle.class, fuhrpark));
        });

        assertThat(aendern(id, r -> { }).getUebernahme()).isEqualTo("SCHON_VORHANDEN");
        nurAmBeleg(id, ausDerMail, fuhrpark);

        assertThat(aendern(id, r -> r.setKostenZuordnung(kosten(werkstatt))).getZuordnung().kostenstelleId())
                .isEqualTo(werkstatt);
        nurAmBeleg(id, ausDerMail, werkstatt);

        belegkosten.ordneZu(id, List.of(alles(fuhrpark)), null);
        nurAmBeleg(id, ausDerMail, fuhrpark);
    }

    // ---------- Gleichzeitig zugeordnet ----------

    /** Während das Prüf-Fenster speichert, ordnet jemand das eigene Dokument zu: Diese Kosten dürfen nicht verschwinden. */
    @Test
    void waehrendDesSpeichernsZugeordnet_dokumentBleibt() {
        Long andererLieferant = lieferant("Anders GmbH");
        Long id = rechnungsBeleg(b -> b.setLieferant(lieferantenRepository.findById(andererLieferant).orElseThrow()));
        aendern(id, r -> { });
        Long eigenes = datenZu(id).getId();
        mailRechnung();
        TransactionTemplate daneben = new TransactionTemplate(transactionManager);
        daneben.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        doAnswer(aufruf -> {
            daneben.executeWithoutResult(s -> {
                LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
                a.setDokument(em.getReference(LieferantDokument.class, eigenes));
                a.setKostenstelle(em.find(Kostenstelle.class, fuhrpark));
                a.setProzent(100);
                a.setStreckungStartJahr(2026);
                a.setBerechneterBetrag(new BigDecimal("100.00"));
                em.persist(a);
            });
            return em.createQuery("SELECT gd FROM LieferantGeschaeftsdokument gd WHERE gd.id IN :ids ORDER BY gd.id",
                    LieferantGeschaeftsdokument.class).setParameter("ids", aufruf.getArgument(0))
                    .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        }).when(geschaeftsdaten).sperreZumBereinigen(any());

        assertThatThrownBy(() -> aendern(id, r -> r.setLieferantId(lieferantId)))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getReason())
                        .startsWith("Der Beleg ist in Bestellungen schon einem Projekt"));

        assertThat(dokumentRepository.existsById(eigenes)).isTrue();
        assertThat(summe(fuhrpark, 2026)).isEqualByComparingTo("100.00");
    }

    private void nurAmBeleg(Long belegId, Long dokumentId, Long kostenstelleId) {
        assertThat(summe(kostenstelleId, 2026)).isEqualByComparingTo("100.00");
        assertThat(anzahl(kostenstelleId)).isEqualTo(1);
        tx.executeWithoutResult(s -> {
            assertThat(belegRepository.findById(belegId).orElseThrow().getKostenstelle().getId())
                    .isEqualTo(kostenstelleId);
            assertThat(dokumentRepository.findById(dokumentId).orElseThrow().getProjektAnteile()).isEmpty();
        });
    }

    private void abgelehnt(Long id, KostenZuordnung wahl, String meldung) {
        assertThatThrownBy(() -> aendern(id, r -> r.setKostenZuordnung(wahl)))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(409);
                    assertThat(e.getReason()).isEqualTo(meldung);
                });
    }

    private void fuersLager(Long dokumentId) {
        tx.executeWithoutResult(s -> geschaeftsdokumentRepository.findById(dokumentId).orElseThrow()
                .setLagerbestellung(true));
    }

    private Long mailRechnung() {
        return dokument(lieferantId, LieferantDokumentTyp.RECHNUNG, "RE-1", TAG, "100.00", "119.00");
    }

    private Long bar(Consumer<Beleg> anpassen) {
        return rechnungsBeleg(b -> {
            b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setZahlungsart("Bar");
            anpassen.accept(b);
        });
    }

    private static KostenZuordnung kosten(Long kostenstelleId) {
        return new KostenZuordnung(null, kostenstelleId);
    }

    private static ProjektAnteil alles(Long kostenstelleId) {
        ProjektAnteil a = new ProjektAnteil();
        a.kostenstelleId = kostenstelleId;
        a.prozentanteil = new BigDecimal("100");
        return a;
    }
}
