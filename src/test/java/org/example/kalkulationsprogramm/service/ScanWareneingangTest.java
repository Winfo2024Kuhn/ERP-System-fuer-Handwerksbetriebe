package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.service.beleg.BelegKette;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangEinstellung;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

/** Vom gescannten Lieferschein zur Lieferung, und was mit einer kontrollierten Lieferung nicht mehr geht. */
class ScanWareneingangTest extends ScanAblaufTestBasis {

    private static final String MIT_POSITIONEN = """
            {"artikelPositionen":[{"bezeichnung":"Flachstahl 50x5","menge":4,"mengeneinheit":"Stk"}]}""";
    private static final LocalDate TAG = LocalDate.of(2026, 9, 1);

    @Autowired private WareneingangEinstellung einstellung;
    @Autowired private BelegKette kette;

    private Long muster;

    @BeforeEach
    void einschalten() {
        einstellung.speichere(true);
        muster = lieferant("Muster GmbH");
        doReturn(1).when(nachleseSpy).positionenNachlesen(anyLong());
    }

    /** Die Datenbank teilen sich mehrere Testklassen, der Schalter darf dort nicht an bleiben. */
    @AfterEach
    void ausschalten() {
        einstellung.speichere(false);
    }

    // ===================== Lieferung zum Scan =====================

    @Test
    void neuerLieferscheinNenntSeineLieferungUndHatPositionen() throws Exception {
        Long scan = scanne(MIT_POSITIONEN);

        Long dokument = dokumentZu(scan);
        assertThat(abfrage.scan(max, scan).lieferungId()).isEqualTo(dokument);
        assertThat(abfrage.liste(max, 0, 25).eintraege()).extracting(ScanDto.Scan::lieferungId).containsExactly(dokument);
        assertThat(positionen()).isEqualTo(1);
        verify(nachleseSpy, never()).positionenNachlesen(anyLong());
    }

    /** Papier und E-Mail sind eine Lieferung. */
    @Test
    void doppelNenntDasVorhandeneDokumentAusDerMail() throws Exception {
        Long ausMail = dokument(muster, LieferantDokumentTyp.LIEFERSCHEIN, "ls-1", TAG, null, null);
        Long scan = scanne(MIT_POSITIONEN);

        assertThat(dokumentRepository.findByBelegId(scan)).isEmpty();
        assertThat(abfrage.scan(max, scan).lieferungId()).isEqualTo(ausMail);
        assertThat(abfrage.liste(max, 0, 25).eintraege()).extracting(ScanDto.Scan::lieferungId).containsExactly(ausMail);
        kontrolliere(ausMail);
        assertThat(abfrage.scan(max, scan).lieferungId()).isNull();
    }

    @Test
    void listeFragtNichtJeScan() throws Exception {
        dokument(muster, LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", TAG, null, null);
        scanne("LS-1", MIT_POSITIONEN);
        scanne("LS-2", MIT_POSITIONEN);
        long mitZwei = abfragenDerListe(2);
        for (int i = 3; i <= 5; i++) {
            dokument(muster, LieferantDokumentTyp.LIEFERSCHEIN, "DOPPEL-" + i, TAG, null, null);
            scanne("DOPPEL-" + i, MIT_POSITIONEN);
            scanne("LS-" + i, MIT_POSITIONEN);
        }
        assertThat(abfragenDerListe(8)).isEqualTo(mitZwei);
    }

    private long abfragenDerListe(int erwarteteLieferungen) {
        var statistik = em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();
        statistik.setStatisticsEnabled(true);
        statistik.clear();
        assertThat(abfrage.liste(max, 0, 25).eintraege()).extracting(ScanDto.Scan::lieferungId)
                .hasSize(erwarteteLieferungen).doesNotContainNull();
        return statistik.getPrepareStatementCount();
    }

    @Test
    void ausgeschaltetWederLieferungNochPositionenNochKi() throws Exception {
        einstellung.speichere(false);
        Long scan = scanne(MIT_POSITIONEN);
        assertThat(abfrage.scan(max, scan).lieferungId()).isNull();
        assertThat(positionen()).isZero();
        Long ohne = scanne("LS-2", null);
        assertThat(ohne).isNotEqualTo(scan);
        verify(nachleseSpy, never()).positionenNachlesen(anyLong());
    }

    @Test
    void ausgeblendeterOderAndererBelegHatKeineLieferung() throws Exception {
        Long scan = scanne(MIT_POSITIONEN);
        tx.executeWithoutResult(s -> em.find(LieferantDokument.class, dokumentZu(scan)).setAusgeblendet(true));
        assertThat(abfrage.scan(max, scan).lieferungId()).isNull();

        darfScannen(true, LieferantDokumentTyp.BELEG);
        assertThat(abfrage.scan(max, gelesen(LieferantDokumentTyp.RECHNUNG, "Muster GmbH")).lieferungId()).isNull();
    }

    // ===================== Positionen nachlesen =====================

    @Test
    void ohnePositionenInDerAntwortLiestDieKiImHintergrundNach() throws Exception {
        Long scan = scanne("{\"artikelPositionen\":[]}");
        verify(nachleseSpy).positionenNachlesen(dokumentZu(scan));
    }

    @Test
    void gescheitertesNachlesenStoertDenScanNicht() throws Exception {
        doThrow(new IllegalStateException("KI nicht erreichbar")).when(nachleseSpy).positionenNachlesen(anyLong());
        assertThat(abfrage.scan(max, scanne(null)).lieferungId()).isNotNull();
    }

    /** Der Nachlauf holt Jahre alte Belege in die Kette; dafür fragt niemand die KI. */
    @Test
    void alteBelegeFragenDieKiNicht() {
        Long alt = lieferscheinBeleg(LocalDateTime.now().minusDays(100));
        tx.executeWithoutResult(s -> kette.nachAuslesung(em.find(Beleg.class, alt), null));
        assertThat(dokumentRepository.findByBelegId(alt)).isPresent();
        verify(nachleseSpy, never()).positionenNachlesen(anyLong());
    }

    // ===================== Kontrollierte Lieferung bleibt =====================

    @Test
    void kontrollierterLieferscheinVerlaesstDieKetteNicht() throws Exception {
        Long scan = scanne(MIT_POSITIONEN);
        Long dokument = dokumentZu(scan);
        kontrolliere(dokument);

        erwarte(HttpStatus.CONFLICT, () -> aendern(scan, r -> r.setDokumentTyp("RECHNUNG")));
        erwarte(HttpStatus.CONFLICT, () -> aendern(scan, r -> r.setStatus("VERWORFEN")));
        erwarte(HttpStatus.CONFLICT, () -> tx.executeWithoutResult(
                s -> kette.nimmBeiStornoHeraus(em.find(Beleg.class, scan))));
        assertThat(dokumentZu(scan)).isEqualTo(dokument);
        assertThat(kontrollen()).isEqualTo(1);
    }

    @Test
    void reklamierteLieferungNurAusDemScanLaesstSichNichtStornieren() throws Exception {
        Long scan = scanne(MIT_POSITIONEN);
        Long dokument = dokumentZu(scan);
        reklamiere(dokument);

        erwarte(HttpStatus.CONFLICT, () -> tx.executeWithoutResult(
                s -> kette.nimmBeiStornoHeraus(em.find(Beleg.class, scan))));

        assertThat(dokumentZu(scan)).isEqualTo(dokument);
    }

    /** Kam der Lieferschein auch per E-Mail, verliert er beim Storno nur den Beleg. */
    @Test
    void reklamierteLieferungAuchPerMailBleibtBeimStornoVollstaendig() throws Exception {
        Long scan = scanne(MIT_POSITIONEN);
        Long dokument = dokumentZu(scan);
        reklamiere(dokument);
        tx.executeWithoutResult(s -> em.find(LieferantDokument.class, dokument).setOriginalXmlDateiname("ls.xml"));
        long positionen = positionen();

        tx.executeWithoutResult(s -> assertThat(kette.nimmBeiStornoHeraus(em.find(Beleg.class, scan))).get()
                .asString().contains("bleibt stehen"));

        assertThat(dokumentRepository.findByBelegId(scan)).isEmpty();
        assertThat(positionen()).isEqualTo(positionen);
        tx.executeWithoutResult(s -> {
            WareneingangKontrolle kontrolle = em.createQuery("FROM WareneingangKontrolle", WareneingangKontrolle.class)
                    .getSingleResult();
            assertThat(kontrolle.getLieferschein().getId()).isEqualTo(dokument);
            assertThat(kontrolle.getLieferschein().hatDatei()).isTrue();
            assertThat(kontrolle.getReklamation().getLieferschein().getId()).isEqualTo(dokument);
        });
    }

    @Test
    void lieferantLaesstSichBerichtigen() throws Exception {
        Long scan = scanne(MIT_POSITIONEN);
        kontrolliere(dokumentZu(scan));
        Long anderer = lieferant("Beispiel GmbH");
        aendern(scan, r -> r.setLieferantId(anderer));
        assertThat(kontrollen()).isEqualTo(1);
    }

    @Test
    void berichtigteNummerErgibtDoppelUndDieKontrolleZiehtUm() throws Exception {
        // Ohne Positionen: Nur PostgreSQL löscht sie mit dem Dokument, das Schema aus den Entities nicht.
        Long scan = scanne(null);
        kontrolliere(dokumentZu(scan));
        Long ausMail = dokument(muster, LieferantDokumentTyp.LIEFERSCHEIN, "LS-7", TAG, null, null);

        assertThat(aendern(scan, r -> r.setBelegNummer("LS-7")).getUebernahme()).isEqualTo("SCHON_VORHANDEN");

        assertThat(dokumentRepository.findByBelegId(scan)).isEmpty();
        Long an = tx.execute(s -> em.createQuery("SELECT k.lieferschein.id FROM WareneingangKontrolle k", Long.class)
                .getSingleResult());
        assertThat(an).isEqualTo(ausMail);
    }

    @Test
    void sindBeideKontrolliertBleibtAllesStehen() throws Exception {
        Long scan = scanne(MIT_POSITIONEN);
        kontrolliere(dokumentZu(scan));
        kontrolliere(dokument(muster, LieferantDokumentTyp.LIEFERSCHEIN, "LS-7", TAG, null, null));

        erwarte(HttpStatus.CONFLICT, () -> aendern(scan, r -> r.setBelegNummer("LS-7")));

        assertThat(dokumentRepository.findByBelegId(scan)).isPresent();
        assertThat(kontrollen()).isEqualTo(2);
    }

    // ===================== Hilfen =====================

    private Long scanne(String kiAntwort) throws Exception {
        return scanne("LS-1", kiAntwort);
    }

    private Long scanne(String nummer, String kiAntwort) throws Exception {
        doReturn(LieferantDokumentDto.AnalyzeResponse.builder().dokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN)
                .dokumentNummer(nummer).dokumentDatum(TAG).lieferantName("Muster GmbH").aiRawJson(kiAntwort).build())
                .when(vorschauSpy).analyzeFile(any(), anyString());
        Long id = upload.hochladen(max, foto(nummer), null, null).id();
        hintergrund();
        return id;
    }

    private Long lieferscheinBeleg(LocalDateTime hochgeladen) {
        Long id = beleg(muster);
        aendere(id, b -> {
            b.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            b.setBelegNummer("LS-ALT");
            b.setBetragBrutto(new BigDecimal("1.00"));
            b.setUploadDatum(hochgeladen);
        });
        return id;
    }

    private Long dokumentZu(Long scan) {
        return dokumentRepository.findByBelegId(scan).orElseThrow().getId();
    }

    private void kontrolliere(Long dokument) {
        tx.executeWithoutResult(s -> {
            WareneingangKontrolle kontrolle = new WareneingangKontrolle();
            kontrolle.setLieferschein(em.find(LieferantDokument.class, dokument));
            kontrolle.setMitarbeiter(em.find(Mitarbeiter.class, max));
            kontrolle.setVorgangId(UUID.randomUUID().toString());
            kontrolle.setKontrolliertAm(LocalDateTime.now());
            kontrolle.setErgebnis(WareneingangErgebnis.PASST);
            em.persist(kontrolle);
        });
    }

    private void reklamiere(Long dokument) {
        kontrolliere(dokument);
        tx.executeWithoutResult(s -> {
            WareneingangKontrolle kontrolle = em.createQuery("FROM WareneingangKontrolle", WareneingangKontrolle.class)
                    .getSingleResult();
            LieferantReklamation reklamation = new LieferantReklamation();
            reklamation.setLieferant(kontrolle.getLieferschein().getLieferant());
            reklamation.setLieferschein(kontrolle.getLieferschein());
            em.persist(reklamation);
            kontrolle.reklamiere(reklamation, List.of());
        });
    }

    @AfterEach
    void reklamationenEntfernen() {
        tx.executeWithoutResult(s -> em.createQuery("DELETE FROM LieferantReklamation").executeUpdate());
    }

    private long positionen() {
        return zaehle("LieferantDokumentPosition");
    }

    private long kontrollen() {
        return zaehle("WareneingangKontrolle");
    }

    private long zaehle(String entity) {
        return tx.execute(s -> em.createQuery("SELECT COUNT(x) FROM " + entity + " x", Long.class).getSingleResult());
    }
}
