package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisBelegTestdaten;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import jakarta.persistence.EntityManager;

/**
 * V472 und das native Anlegen unbestätigter Bankverbindungen auf echtem PostgreSQL: {@code ON CONFLICT
 * DO NOTHING} legt dieselbe IBAN kein zweites Mal an, Löschen einer Verbindung lässt die Rechnung stehen
 * ({@code ON DELETE SET NULL}).
 *
 * <p>Läuft auf dem echten, von Flyway migrierten Schema in einer zurückgerollten Transaktion. In der CI
 * teilen sich alle {@code DatenbankKompatibilitaet*Test} eine Datenbank: Deshalb legt der Test seinen
 * eigenen Lieferanten und seine eigene Rechnung an und zählt nur deren Zeilen. Dass V472 einen zweiten
 * Lauf übersteht, prüft {@link DatenbankKompatibilitaetMigrationenTest} für alle Migrationen. Nur
 * Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetBankverbindungTest {

    private static final String IBAN = "DE02120300000000202051";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired
    LieferantBankverbindungRepository bankverbindungen;

    @Autowired
    EntityManager em;

    @Test
    @DisplayName("Anlegen ist bei gleicher IBAN still, und die Rechnung überlebt das Löschen der Verbindung")
    void anlegenUndLoeschen() {
        PreisBelegTestdaten daten = new PreisBelegTestdaten(em);
        Lieferanten lieferant = daten.lieferant("Max Mustermann GmbH");
        LieferantGeschaeftsdokument rechnung = daten
                .beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-KOMPAT-472", LocalDate.of(2026, 12, 20))
                .getGeschaeftsdaten();
        em.flush();
        Long lieferantId = lieferant.getId();
        Long rechnungId = rechnung.getId();

        assertThat(legeAn(lieferantId)).isEqualTo(1);
        assertThat(legeAn(lieferantId)).isZero();
        assertThat(bankverbindungen.countByLieferantId(lieferantId)).isEqualTo(1);
        LieferantBankverbindung angelegt = bankverbindungen.findByLieferantIdAndIban(lieferantId, IBAN)
                .orElseThrow();
        assertThat(zahl("SELECT COUNT(*) FROM lieferant_bankverbindung WHERE lieferant_id = :id "
                + "AND bestaetigt = FALSE AND aktiv = TRUE AND standard = FALSE", lieferantId)).isEqualTo(1);
        assertThat(zahl("SELECT COUNT(*) FROM lieferant_geschaeftsdokument WHERE id = :id "
                + "AND gezahlt_bestaetigen = FALSE", rechnungId)).isEqualTo(1);

        em.createNativeQuery("UPDATE lieferant_geschaeftsdokument SET bankverbindung_id = :bv WHERE id = :id")
                .setParameter("bv", angelegt.getId())
                .setParameter("id", rechnungId)
                .executeUpdate();
        em.createNativeQuery("DELETE FROM lieferant_bankverbindung WHERE id = :id")
                .setParameter("id", angelegt.getId())
                .executeUpdate();
        em.clear();

        assertThat(zahl("SELECT COUNT(*) FROM lieferant_geschaeftsdokument WHERE id = :id "
                + "AND bankverbindung_id IS NULL", rechnungId)).isEqualTo(1);
        assertThat(bankverbindungen.countByLieferantId(lieferantId)).isZero();
    }

    private int legeAn(Long lieferantId) {
        return bankverbindungen.legeUnbestaetigtAn(lieferantId, IBAN, "BYLADEM1001", "Max Mustermann", "ZUGFERD",
                LocalDate.of(2026, 12, 20), LocalDateTime.of(2026, 12, 20, 10, 0));
    }

    private long zahl(String sql, Long id) {
        return ((Number) em.createNativeQuery(sql).setParameter("id", id).getSingleResult()).longValue();
    }
}
