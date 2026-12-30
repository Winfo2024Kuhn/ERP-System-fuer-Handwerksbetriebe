package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.LieferantBild;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangFoto;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.dto.WareneingangDto;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Wareneingang auf echtem PostgreSQL: Migration, leere Parameter in der Liste, Sperren, Fremdschlüssel. In einer
 * zurückgerollten Transaktion und nur mit eigenen Zeilen, die Datenbank teilen sich alle Kompat-Tests.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetWareneingangTest {

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired LieferungRepository lieferungen;
    @Autowired WareneingangKontrolleRepository kontrollen;
    @Autowired LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    @Autowired EntityManager em;

    private Lieferanten lieferant;
    private Mitarbeiter max;

    @BeforeEach
    void anlegen() {
        lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster 100% GmbH " + UUID.randomUUID());
        em.persist(lieferant);
        max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        max.setAktiv(true);
        em.persist(max);
    }

    @Test
    @DisplayName("Liste, Suche und Zählung, auch mit leeren Parametern")
    void offeneLieferungen() {
        long vorher = lieferungen.zaehleOffene(LocalDateTime.now().minusDays(60));
        LieferantDokument neu = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-Neu", 1);
        LieferantDokument alt = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-Alt", 100);
        kontrolle(dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-Fertig", 1));
        dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-Weg", 1).setAusgeblendet(true);
        dokument(LieferantDokumentTyp.RECHNUNG, "RE-1", 1);
        em.flush();

        assertThat(lieferungen.zaehleOffene(LocalDateTime.now().minusDays(60))).isEqualTo(vorher + 1);
        String muster = LikeMuster.enthaelt(lieferant.getLieferantenname());
        Page<WareneingangDto.Lieferung> erste = lieferungen.findeOffene(null, muster, PageRequest.of(0, 1));
        assertThat(erste.getTotalElements()).isEqualTo(2);
        assertThat(erste.getContent()).extracting(WareneingangDto.Lieferung::id).containsExactly(neu.getId());
        assertThat(lieferungen.findeOffene(LocalDateTime.now().minusDays(60), null, PageRequest.of(0, 50)))
                .extracting(WareneingangDto.Lieferung::id).contains(neu.getId()).doesNotContain(alt.getId());
        assertThat(lieferungen.findeLieferung(alt.getId())).isPresent();
        assertThat(lieferungen.findeOffeneIds(Set.of(neu.getId(), alt.getId()))).hasSize(2);
        assertThat(geschaeftsdaten.findeZuNummern(Set.of(lieferant.getId()), Set.of("ls-neu", "re-1"))).hasSize(2);
    }

    @Test
    @DisplayName("Verknüpfte Dokumente in beiden Richtungen und Sperren")
    void verknuepftUndGesperrt() {
        LieferantDokument ab = dokument(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1", 3);
        LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", 2);
        ls.getVerknuepfteDokumente().add(ab);
        em.flush();
        em.clear();

        assertThat(lieferungen.findeVerknuepfte(ls.getId(), LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG))
                .extracting(LieferantDokument::getId).containsExactly(ab.getId());
        assertThat(lieferungen.findeVerknuepfte(ab.getId(), LieferantDokumentTyp.LIEFERSCHEIN))
                .extracting(LieferantDokument::getId).containsExactly(ls.getId());
        assertThat(lieferungen.sperre(ls.getId())).isPresent();
        assertThat(lieferungen.sperre(ab.getId())).isEmpty();
        assertThat(lieferungen.sperreAlle(List.of(ls.getId(), ab.getId()))).hasSize(2);
    }

    @Test
    @DisplayName("Kontrolle zieht um; ein gelöschtes Bild lässt sie stehen")
    void kontrolleBleibt() {
        LieferantDokument doppel = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", 2);
        LieferantDokument bleibt = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", 1);
        LieferantBild bild = new LieferantBild();
        bild.setLieferant(lieferant);
        bild.setOriginalDateiname("foto.jpg");
        bild.setGespeicherterDateiname("foto.jpg");
        em.persist(bild);
        WareneingangKontrolle kontrolle = kontrolle(doppel);
        WareneingangFoto foto = new WareneingangFoto();
        foto.setKontrolle(kontrolle);
        foto.setPosition(kontrolle.getPositionen().getFirst());
        foto.setFotoId(UUID.randomUUID().toString());
        foto.setBild(bild);
        em.persist(foto);
        em.flush();

        assertThat(kontrollen.haengeUm(doppel.getId(), bleibt)).isEqualTo(1);
        loesche("lieferant_geschaeftsdokument", doppel.getId());
        loesche("lieferant_dokument", doppel.getId());
        loesche("lieferant_bild", bild.getId());
        em.clear();

        WareneingangKontrolle danach = kontrollen.findeZuLieferschein(bleibt.getId()).orElseThrow();
        assertThat(danach.getErgebnis()).isEqualTo(WareneingangErgebnis.MANGEL);
        assertThat(kontrollen.sperreEigene(danach.getId(), max.getId())).isPresent();
        assertThat(kontrollen.findeVorgang(max.getId(), danach.getVorgangId())).isPresent();
        assertThat(kontrollen.findeKontrollierte(Set.of(bleibt.getId()))).containsExactly(bleibt.getId());
        assertThat(em.find(WareneingangFoto.class, foto.getId()).getBild()).isNull();
    }

    @Test
    @DisplayName("Die Datenbank lässt keine zweite Kontrolle zu")
    void nurEineKontrolle() {
        LieferantDokument ls = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", 1);
        kontrollen.saveAndFlush(neueKontrolle(ls));
        WareneingangKontrolle zweite = neueKontrolle(ls);
        assertThatThrownBy(() -> kontrollen.saveAndFlush(zweite)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Eine Kontrolle mit Verlauf lässt sich nicht löschen, der Verlauf ginge sonst mit")
    void verlaufBleibt() {
        Long id = kontrolle(dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", 1)).getId();
        em.createNativeQuery("INSERT INTO wareneingang_verlauf (kontrolle_id, am, von_name, art, text) "
                + "VALUES (:id, now(), 'Max Mustermann', 'BERICHTIGT', 'Test')").setParameter("id", id).executeUpdate();
        assertThatThrownBy(() -> loesche("wareneingang_kontrolle", id)).hasMessageContaining("wareneingang_verlauf");
    }

    @Test
    @DisplayName("Auch eine abgelöste Reklamation findet ihre Kontrolle; gemeldete Mängel halten sie fest")
    void reklamationKenntIhreKontrolle() {
        WareneingangKontrolle kontrolle = kontrolle(dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", 1));
        LieferantReklamation alt = reklamation();
        alt.setKontrolle(kontrolle);
        kontrolle.getPositionen().getFirst().setReklamation(alt);
        LieferantReklamation neu = reklamation();
        neu.setKontrolle(kontrolle);
        kontrolle.setReklamation(neu);
        LieferantReklamation vonHand = reklamation();
        em.flush();

        assertThat(kontrollen.sperreZuReklamation(alt.getId())).contains(kontrolle);
        assertThat(kontrollen.sperreZuReklamation(neu.getId())).contains(kontrolle);
        assertThat(kontrollen.sperreZuReklamation(vonHand.getId())).isEmpty();
        loesche("lieferant_reklamation", vonHand.getId());
        assertThatThrownBy(() -> loesche("lieferant_reklamation", alt.getId()))
                .hasMessageContaining("wareneingang_position");
    }

    @Test
    @DisplayName("Kontrollen von vor V490 bekommen die Verweise nachgetragen")
    void herkunftNachgetragen() throws Exception {
        LieferantReklamation reklamation = reklamation();
        WareneingangKontrolle kontrolle = kontrolle(dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", 1));
        kontrolle.setReklamation(reklamation);
        em.flush();
        migriere("V490__wareneingang_buero.sql");
        em.clear();

        assertThat(em.find(LieferantReklamation.class, reklamation.getId()).getKontrolle().getId())
                .isEqualTo(kontrolle.getId());
        assertThat(em.find(WareneingangKontrolle.class, kontrolle.getId()).getPositionen().getFirst()
                .getReklamation().getId()).isEqualTo(reklamation.getId());
    }

    @Test
    @DisplayName("Die Migration läuft auch ein zweites Mal")
    void migrationWiederholbar() throws Exception {
        migriere("V487__wareneingang_kontrolle.sql");
        migriere("V490__wareneingang_buero.sql");
        assertThat(kontrollen.findeKontrollierte(Set.of(-1L))).isEmpty();
    }

    private void migriere(String datei) throws IOException {
        String sql = new ClassPathResource("db/postgresql/migration/" + datei)
                .getContentAsString(StandardCharsets.UTF_8);
        em.unwrap(org.hibernate.Session.class).doWork(verbindung -> {
            try (var anweisung = verbindung.createStatement()) {
                anweisung.execute(sql);
            }
        });
    }

    private LieferantReklamation reklamation() {
        LieferantReklamation reklamation = new LieferantReklamation();
        reklamation.setLieferant(lieferant);
        em.persist(reklamation);
        return reklamation;
    }

    private void loesche(String tabelle, Long id) {
        em.createNativeQuery("DELETE FROM " + tabelle + " WHERE id = :id").setParameter("id", id).executeUpdate();
    }

    private LieferantDokument dokument(LieferantDokumentTyp typ, String nummer, int tageAlt) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setLieferant(lieferant);
        dokument.setTyp(typ);
        dokument.setOriginalDateiname("beleg.pdf");
        dokument.setUploadDatum(LocalDateTime.now().minusDays(tageAlt));
        em.persist(dokument);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(nummer);
        daten.setDokumentDatum(LocalDate.now().minusDays(tageAlt));
        em.persist(daten);
        dokument.setGeschaeftsdaten(daten);
        return dokument;
    }

    private WareneingangKontrolle kontrolle(LieferantDokument lieferschein) {
        return kontrollen.saveAndFlush(neueKontrolle(lieferschein));
    }

    /** Mit den längsten Werten, die das Handy schicken darf. */
    private WareneingangKontrolle neueKontrolle(LieferantDokument lieferschein) {
        WareneingangKontrolle kontrolle = new WareneingangKontrolle();
        kontrolle.setLieferschein(lieferschein);
        kontrolle.setMitarbeiter(max);
        kontrolle.setVorgangId(UUID.randomUUID().toString());
        kontrolle.setKontrolliertAm(LocalDateTime.now());
        kontrolle.setErgebnis(WareneingangErgebnis.MANGEL);
        WareneingangPosition position = new WareneingangPosition();
        position.setBezeichnung("x".repeat(500));
        position.setEinheit("y".repeat(20));
        position.setLautLieferschein(new BigDecimal("1000000.000"));
        position.setAngekommen(new BigDecimal("999999.999"));
        position.setMangel(WareneingangMangel.MENGE_FALSCH);
        position.setBemerkung("z".repeat(500));
        kontrolle.nimmAuf(position);
        return kontrolle;
    }
}
