package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * V472 und das native Anlegen unbestätigter Bankverbindungen auf echtem PostgreSQL: Migration zweimal
 * (idempotent), {@code ON CONFLICT DO NOTHING} legt dieselbe IBAN kein zweites Mal an, Löschen einer
 * Verbindung lässt die Rechnung stehen. Läuft in einem eigenen Schema, das am Ende wieder verschwindet.
 * Nur Dummy-Daten.
 */
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetBankverbindungTest {

    private static final Path V472 = Path.of("src", "main", "resources", "db", "postgresql", "migration",
            "V472__lieferant_bankverbindung_gezahlt_bestaetigen.sql");

    @Test
    @DisplayName("V472 läuft zweimal, das Anlegen ist bei gleicher IBAN still und die Rechnung überlebt das Löschen")
    void migrationUndAnlegen() throws Exception {
        String migration = Files.readString(V472, StandardCharsets.UTF_8);
        try (Connection verbindung = DriverManager.getConnection(System.getProperty("kompat.db.url"),
                System.getProperty("kompat.db.user", "kompat"), System.getProperty("kompat.db.pass", "kompat"));
                Statement befehl = verbindung.createStatement()) {
            befehl.execute("DROP SCHEMA IF EXISTS kompat_v472 CASCADE");
            befehl.execute("CREATE SCHEMA kompat_v472");
            befehl.execute("SET search_path TO kompat_v472");
            try {
                befehl.execute("CREATE TABLE lieferanten (id BIGSERIAL PRIMARY KEY, lieferantenname VARCHAR(255))");
                befehl.execute("CREATE TABLE lieferant_geschaeftsdokument (id BIGINT PRIMARY KEY)");
                befehl.execute("INSERT INTO lieferanten (lieferantenname) VALUES ('Max Mustermann GmbH')");
                befehl.execute("INSERT INTO lieferant_geschaeftsdokument (id) VALUES (1)");

                befehl.execute(migration);
                befehl.execute(migration);

                assertThat(legeAn(verbindung)).isEqualTo(1);
                assertThat(legeAn(verbindung)).isZero();
                assertThat(zahl(befehl, "SELECT COUNT(*) FROM lieferant_bankverbindung")).isEqualTo(1);
                assertThat(zahl(befehl, "SELECT COUNT(*) FROM lieferant_bankverbindung WHERE bestaetigt = FALSE "
                        + "AND aktiv = TRUE AND standard = FALSE")).isEqualTo(1);
                assertThat(zahl(befehl, "SELECT COUNT(*) FROM lieferant_geschaeftsdokument "
                        + "WHERE gezahlt_bestaetigen = FALSE")).isEqualTo(1);

                befehl.execute("UPDATE lieferant_geschaeftsdokument SET bankverbindung_id = "
                        + "(SELECT id FROM lieferant_bankverbindung)");
                befehl.execute("DELETE FROM lieferant_bankverbindung");
                assertThat(zahl(befehl, "SELECT COUNT(*) FROM lieferant_geschaeftsdokument "
                        + "WHERE bankverbindung_id IS NULL")).isEqualTo(1);
            } finally {
                befehl.execute("SET search_path TO public");
                befehl.execute("DROP SCHEMA kompat_v472 CASCADE");
            }
        }
    }

    /** Das native SQL aus {@link LieferantBankverbindungRepositoryErweiterungImpl}, Named-Params als {@code ?}. */
    private static int legeAn(Connection verbindung) throws Exception {
        String sql = LieferantBankverbindungRepositoryErweiterungImpl.UPSERT.replaceAll(":[a-zA-Z]++", "?");
        try (PreparedStatement anlegen = verbindung.prepareStatement(sql)) {
            anlegen.setLong(1, 1L);
            anlegen.setString(2, "DE02120300000000202051");
            anlegen.setString(3, "BYLADEM1001");
            anlegen.setString(4, "Max Mustermann");
            anlegen.setDate(5, Date.valueOf(LocalDate.of(2026, 12, 20)));
            anlegen.setString(6, "ZUGFERD");
            anlegen.setTimestamp(7, Timestamp.valueOf(LocalDateTime.of(2026, 12, 20, 10, 0)));
            return anlegen.executeUpdate();
        }
    }

    private static long zahl(Statement befehl, String sql) throws Exception {
        try (ResultSet zeile = befehl.executeQuery(sql)) {
            zeile.next();
            return zeile.getLong(1);
        }
    }
}
