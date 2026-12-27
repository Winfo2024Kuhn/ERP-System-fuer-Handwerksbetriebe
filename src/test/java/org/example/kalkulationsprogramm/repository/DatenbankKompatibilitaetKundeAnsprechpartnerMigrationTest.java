package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Datenübernahme von V482 auf echtem PostgreSQL. Die Migrationsdatei läuft in einem eigenen Schema, das am Ende
 * mit zurückgerollt wird; die echten Tabellen bleiben unberührt. Nur Dummy-Daten.
 */
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetKundeAnsprechpartnerMigrationTest {

    private static final Path V482 = Path.of("src", "main", "resources", "db", "postgresql", "migration",
            "V482__kunde_ansprechpartner.sql");

    private static final String STAND_VORHER = """
            CREATE SCHEMA v482_test;
            SET LOCAL search_path TO v482_test;
            CREATE TABLE abteilung (id BIGINT PRIMARY KEY, darf_monat_abschliessen BOOLEAN NOT NULL DEFAULT FALSE);
            CREATE TABLE kunde (id BIGINT PRIMARY KEY, anrede VARCHAR(32), ansprechspartner VARCHAR(255), geburtstag DATE,
                gesperrt_am TIMESTAMP, anonymisiert_am TIMESTAMP);
            INSERT INTO kunde VALUES
                (1, 'FRAU', '  Erika Musterfrau ', '1980-12-17', NULL, NULL),
                (2, NULL, 'Herr Max Mustermann', NULL, NULL, NULL),
                (3, 'HERR', NULL, '1975-05-01', NULL, NULL),
                (4, 'HERR', '   ', '1975-05-02', NULL, NULL),
                (5, 'HERR', 'Rest Gesperrt', NULL, '2026-01-01', NULL),
                (6, 'HERR', 'Rest Anonym', NULL, '2026-01-01', '2026-02-01');
            """;

    @Test
    @DisplayName("V482: Name, Anrede und Geburtstag ziehen um; der zweite Lauf legt Gelöschte und Umbenannte nicht neu an")
    void uebernimmtGenauEinmal() throws Exception {
        try (Connection verbindung = DriverManager.getConnection(System.getProperty("kompat.db.url"),
                System.getProperty("kompat.db.user", "kompat"), System.getProperty("kompat.db.pass", "kompat"));
                Statement befehl = verbindung.createStatement()) {
            verbindung.setAutoCommit(false);
            befehl.execute(STAND_VORHER);
            String migration = Files.readString(V482);

            befehl.execute(migration);

            assertThat(personen(befehl)).containsExactly("1|FRAU|-|Erika Musterfrau|1980-12-17|true",
                    "2|-|-|Herr Max Mustermann|-|true");
            assertThat(kunden(befehl)).containsExactly("1|FRAU|Erika Musterfrau|FRAU|-", "2|-|Herr Max Mustermann|-|-",
                    "3|HERR|-|-|1975-05-01", "4|HERR|-|-|1975-05-02", "5|HERR|-|-|-", "6|HERR|-|-|-");

            befehl.execute("UPDATE kunde_ansprechpartner SET vorname = 'Erika', nachname = 'Beispiel' WHERE kunde_id = 1");
            befehl.execute("DELETE FROM kunde_ansprechpartner WHERE kunde_id = 2");
            befehl.execute("UPDATE kunde SET geburtstag = '1970-01-01' WHERE id = 1");
            List<String> kundenVorher = kunden(befehl);
            befehl.execute(migration);

            assertThat(personen(befehl)).as("zweiter Lauf").containsExactly("1|FRAU|Erika|Beispiel|1980-12-17|true");
            assertThat(kunden(befehl)).isEqualTo(kundenVorher);

            befehl.execute("INSERT INTO kunde_ansprechpartner (kunde_id, nachname) VALUES (1, 'Zweiter'), (1, 'Dritter')");
            befehl.execute("SAVEPOINT vor_haupt");
            assertThatThrownBy(() -> befehl.execute("INSERT INTO kunde_ansprechpartner (kunde_id, nachname, hauptansprechpartner) "
                    + "VALUES (1, 'Vierter', TRUE)")).hasMessageContaining("uk_kunde_hauptansprechpartner");
            befehl.execute("ROLLBACK TO SAVEPOINT vor_haupt");
            befehl.execute("DELETE FROM kunde WHERE id = 1");
            assertThat(personen(befehl)).as("gehen mit dem Kunden").isEmpty();
            verbindung.rollback();
        }
    }

    private static List<String> personen(Statement befehl) throws SQLException {
        return zeilen(befehl, "SELECT concat_ws('|', kunde_id, COALESCE(anrede, '-'), COALESCE(vorname, '-'), nachname, "
                + "COALESCE(geburtstag::text, '-'), hauptansprechpartner::text) FROM kunde_ansprechpartner ORDER BY kunde_id, id");
    }

    private static List<String> kunden(Statement befehl) throws SQLException {
        return zeilen(befehl, "SELECT concat_ws('|', id, COALESCE(anrede, '-'), COALESCE(ansprechspartner, '-'), "
                + "COALESCE(ansprechpartner_anrede, '-'), COALESCE(geburtstag::text, '-')) FROM kunde ORDER BY id");
    }

    private static List<String> zeilen(Statement befehl, String abfrage) throws SQLException {
        List<String> zeilen = new ArrayList<>();
        try (ResultSet r = befehl.executeQuery(abfrage)) {
            while (r.next()) zeilen.add(r.getString(1));
        }
        return zeilen;
    }
}
