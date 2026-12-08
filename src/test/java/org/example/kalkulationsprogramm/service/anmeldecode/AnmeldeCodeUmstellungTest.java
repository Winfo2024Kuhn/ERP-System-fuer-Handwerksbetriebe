package org.example.kalkulationsprogramm.service.anmeldecode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.Map;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.mail.MailSecretService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Einmal-Lauf auf H2 (das Altfeld {@code login_token} legt der Test selbst an, Hibernate kennt es nicht mehr).
 * Dieselbe Umstellung gegen PostgreSQL samt Migration V461: {@code AnmeldeCodeUmstellungPostgresTest}.
 */
@DataJpaTest(showSql = false)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AnmeldeCodeUmstellungTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";
    private static final String CODE_2 = "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d";
    private static final MailSecretService SCHLUESSEL = new MailSecretService("0123456789abcdef0123456789abcdef");

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PlatformTransactionManager transaktionen;
    @Autowired
    MitarbeiterRepository repository;

    @BeforeEach
    void altspalte() {
        jdbc.execute("ALTER TABLE mitarbeiter ADD COLUMN IF NOT EXISTS login_token VARCHAR(255)");
    }

    @AfterEach
    void aufraeumen() {
        repository.deleteAll();
    }

    private AnmeldeCodeUmstellung umstellung(MailSecretService schluessel) {
        return new AnmeldeCodeUmstellung(repository, transaktionen, schluessel);
    }

    private Long mensch(String alterCode, String hashAusMigration) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setArt(MitarbeiterArt.MENSCH);
        m.setAktiv(true);
        m.setAnmeldeCodeHash(hashAusMigration);
        Long id = repository.saveAndFlush(m).getId();
        jdbc.update("UPDATE mitarbeiter SET login_token = ? WHERE id = ?", alterCode, id);
        return id;
    }

    private Map<String, Object> zeile(Long id) {
        return jdbc.queryForMap("SELECT login_token, anmelde_code_hash, anmelde_code_verschluesselt FROM mitarbeiter WHERE id = ?", id);
    }

    @Test
    void verschluesseltDenAltenCodeUndLoeschtDenKlartext() {
        Long id = mensch(CODE.toUpperCase(), AnmeldeCodeHash.von(CODE));

        var ergebnis = umstellung(SCHLUESSEL).stelleUm();

        Map<String, Object> zeile = zeile(id);
        assertThat(zeile.get("login_token")).isNull();
        assertThat(zeile.get("anmelde_code_hash")).isEqualTo(AnmeldeCodeHash.von(CODE));
        assertThat(SCHLUESSEL.decrypt((String) zeile.get("anmelde_code_verschluesselt"))).isEqualTo(CODE);
        assertThat(ergebnis.verschluesselt()).isEqualTo(1);
        assertThat(new AnmeldeCodes(repository, SCHLUESSEL).findeAktiven(CODE.toUpperCase())).isPresent();
    }

    @Test
    void ergaenztEinenFehlendenHash() {
        Long id = mensch(CODE, null);

        umstellung(SCHLUESSEL).stelleUm();

        assertThat(zeile(id).get("anmelde_code_hash")).isEqualTo(AnmeldeCodeHash.von(CODE));
        assertThat(new AnmeldeCodes(repository, SCHLUESSEL).findeAktiven(CODE)).isPresent();
    }

    @Test
    void zweiterLaufAendertNichts() {
        Long id = mensch(CODE, AnmeldeCodeHash.von(CODE));
        umstellung(SCHLUESSEL).stelleUm();
        Map<String, Object> nachErstemLauf = zeile(id);

        var zweiter = umstellung(SCHLUESSEL).stelleUm();

        assertThat(zeile(id)).isEqualTo(nachErstemLauf);
        assertThat(zweiter.verschluesselt() + zweiter.ohneSchluessel() + zweiter.verworfen()).isZero();
    }

    @Test
    void ohneSchluesselWirdDerKlartextTrotzdemGeloeschtUndDasHandyBleibtAngemeldet() {
        Long id = mensch(CODE, AnmeldeCodeHash.von(CODE));

        var ergebnis = umstellung(new MailSecretService("")).stelleUm();

        Map<String, Object> zeile = zeile(id);
        assertThat(zeile.get("login_token")).isNull();
        assertThat(zeile.get("anmelde_code_verschluesselt")).isNull();
        assertThat(ergebnis.ohneSchluessel()).isEqualTo(1);
        assertThat(new AnmeldeCodes(repository, SCHLUESSEL).findeAktiven(CODE)).isPresent();
    }

    @Test
    void einInzwischenNeuErzeugterCodeBleibtStehen() {
        // Büro hat nach dem Update, aber vor dem Lauf schon einen neuen Code erzeugt.
        Long id = mensch(CODE, AnmeldeCodeHash.von(CODE_2));
        jdbc.update("UPDATE mitarbeiter SET anmelde_code_verschluesselt = ? WHERE id = ?", SCHLUESSEL.encrypt(CODE_2), id);

        umstellung(SCHLUESSEL).stelleUm();

        Map<String, Object> zeile = zeile(id);
        assertThat(zeile.get("login_token")).isNull();
        assertThat(zeile.get("anmelde_code_hash")).isEqualTo(AnmeldeCodeHash.von(CODE_2));
        assertThat(SCHLUESSEL.decrypt((String) zeile.get("anmelde_code_verschluesselt"))).isEqualTo(CODE_2);
    }

    @Test
    void wertOhneCodeFormatWirdNurGeloescht() {
        Long id = mensch("kein-code", null);

        var ergebnis = umstellung(SCHLUESSEL).stelleUm();

        assertThat(zeile(id).get("login_token")).isNull();
        assertThat(zeile(id).get("anmelde_code_hash")).isNull();
        assertThat(ergebnis.verworfen()).isEqualTo(1);
    }

    @Test
    void gleicherHashBeiZweiPersonenLoeschtNurDenKlartextDerZweiten() {
        Long erster = mensch(CODE, AnmeldeCodeHash.von(CODE));
        Long zweiter = mensch(CODE.toUpperCase(), null);

        umstellung(SCHLUESSEL).stelleUm();

        assertThat(zeile(erster).get("anmelde_code_hash")).isEqualTo(AnmeldeCodeHash.von(CODE));
        assertThat(zeile(zweiter).get("login_token")).isNull();
        assertThat(zeile(zweiter).get("anmelde_code_hash")).isNull();
    }

    @Test
    void zweiCodesDieSichNurInGrossKleinschreibungUnterscheidenGeltenBeideNicht() {
        Long erster = mensch(CODE, null);
        Long zweiter = mensch(CODE.toUpperCase(), null);

        var ergebnis = umstellung(SCHLUESSEL).stelleUm();

        for (Long id : new Long[] { erster, zweiter }) {
            assertThat(zeile(id).get("login_token")).isNull();
            assertThat(zeile(id).get("anmelde_code_hash")).isNull();
            assertThat(zeile(id).get("anmelde_code_verschluesselt")).isNull();
        }
        assertThat(ergebnis.verworfen()).isEqualTo(2);
        assertThat(new AnmeldeCodes(repository, SCHLUESSEL).findeAktiven(CODE)).isEmpty();
    }

    @Test
    void kaputterSchluesselWieOhneSchluesselKlartextWegHashErgaenzt() {
        MailSecretService kaputt = mock(MailSecretService.class);
        given(kaputt.isConfigured()).willReturn(true);
        given(kaputt.encrypt(anyString())).willThrow(new IllegalStateException("JCE"));
        Long ohneHash = mensch(CODE, null);
        Long mitHash = mensch(CODE_2, AnmeldeCodeHash.von(CODE_2));

        var ergebnis = umstellung(kaputt).stelleUm();

        assertThat(ergebnis.ohneSchluessel()).isEqualTo(2);
        assertThat(zeile(ohneHash).get("login_token")).isNull();
        assertThat(zeile(ohneHash).get("anmelde_code_hash")).isEqualTo(AnmeldeCodeHash.von(CODE));
        assertThat(zeile(mitHash).get("login_token")).isNull();
        assertThat(zeile(mitHash).get("anmelde_code_verschluesselt")).isNull();
        assertThat(new AnmeldeCodes(repository, SCHLUESSEL).findeAktiven(CODE_2)).isPresent();
    }

    @Test
    void ohneAltspalteGibtEsNichtsZuTun() {
        jdbc.execute("ALTER TABLE mitarbeiter DROP COLUMN IF EXISTS login_token");

        var ergebnis = umstellung(SCHLUESSEL).stelleUm();

        assertThat(ergebnis.verschluesselt() + ergebnis.ohneSchluessel() + ergebnis.verworfen()).isZero();
    }
}
