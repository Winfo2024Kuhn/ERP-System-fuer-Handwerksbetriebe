package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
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
 * Ordnet V478 alte Abwesenheitsnotizen auf echtem PostgreSQL richtig zu? Die Migrationsdatei selbst läuft auf
 * temporären Tabellen mit dem Stand vor V478; die liegen in {@code pg_temp}, das PostgreSQL zuerst durchsucht. Die
 * echten Tabellen bleiben unberührt. Nur Dummy-Daten.
 */
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetAbwesenheitMigrationTest {

    private static final Path MIGRATIONEN = Path.of("src", "main", "resources", "db", "postgresql", "migration");

    /** Benutzer 1 Max (aktiv), 2 Erika und 3 Moritz teilen sich ein Postfach, 4 ist ausgeschaltet. */
    private static final String STAND_VORHER = """
            CREATE TEMP TABLE email_absender (id BIGINT PRIMARY KEY, aktiv BOOLEAN, laeuft_aus BOOLEAN,
                fuer_geschaeftsdokumente BOOLEAN, hauptpostfach BOOLEAN);
            CREATE TEMP TABLE frontend_user_profile (id BIGINT PRIMARY KEY, active BOOLEAN NOT NULL, email_absender_id BIGINT);
            CREATE TEMP TABLE out_of_office_schedule (id BIGINT PRIMARY KEY, active BOOLEAN NOT NULL, start_at DATE NOT NULL,
                end_at DATE NOT NULL, title VARCHAR(200) NOT NULL, signature_id BIGINT, subject_template VARCHAR(300), body_template TEXT);
            CREATE TEMP TABLE out_of_office_schedule_postfach (schedule_id BIGINT NOT NULL, postfach_id BIGINT NOT NULL,
                PRIMARY KEY (schedule_id, postfach_id));
            INSERT INTO email_absender SELECT n, TRUE, FALSE, FALSE, n = 10 FROM unnest(ARRAY[10, 11, 12, 13]) n;
            INSERT INTO frontend_user_profile VALUES (1, TRUE, 11), (2, TRUE, 12), (3, TRUE, 12), (4, FALSE, 13);
            INSERT INTO out_of_office_schedule
                SELECT n, TRUE, DATE '2026-08-03', DATE '2026-08-14', 'Notiz ' || n, NULL, NULL, 'Text ' || n FROM generate_series(1, 6) n;
            INSERT INTO out_of_office_schedule_postfach VALUES
                (1, 11),            -- eigenes Postfach von Max
                (2, 11), (2, 10),   -- gemischt: Max und info@
                (3, 10),            -- allgemeines Postfach
                (5, 12),            -- Postfach von zwei Benutzern
                (6, 13);            -- Besitzer ausgeschaltet; Notiz 4 hat gar kein Postfach
            """;

    @Test
    @DisplayName("V478: Nur eine Notiz für genau ein Postfach genau eines aktiven Benutzers wird persönlich, der Rest bleibt")
    void ordnetNurEindeutigeNotizenZu() throws Exception {
        try (Connection verbindung = verbinden(); Statement befehl = verbindung.createStatement()) {
            befehl.execute(STAND_VORHER);

            befehl.execute(migration("V478__abwesenheit_je_benutzer.sql"));

            List<String> erwartet = List.of("1|1|false|false|", "2|null|false|false|10,11", "3|null|false|false|10",
                    "4|null|false|false|", "5|null|false|false|12", "6|null|false|false|13");
            assertThat(zustand(befehl)).isEqualTo(erwartet);

            befehl.execute(migration("V478__abwesenheit_je_benutzer.sql"));
            assertThat(zustand(befehl)).as("zweiter Lauf").isEqualTo(erwartet);
        }
    }

    @Test
    @DisplayName("V478 im zweiten Lauf: eine neue Notiz des Betriebs für ein später vergebenes Postfach wird nicht persönlich")
    void zweiterLaufOrdnetNichtsNeuZu() throws Exception {
        try (Connection verbindung = verbinden(); Statement befehl = verbindung.createStatement()) {
            befehl.execute(STAND_VORHER);
            befehl.execute(migration("V478__abwesenheit_je_benutzer.sql"));
            befehl.execute("UPDATE frontend_user_profile SET email_absender_id = 10 WHERE id = 3");
            befehl.execute("UPDATE out_of_office_schedule SET alle_postfaecher = TRUE WHERE id = 4");

            // Alle Migrationen noch einmal: V413 gibt Notizen ohne Postfach wieder Postfächer
            befehl.execute("INSERT INTO out_of_office_schedule_postfach VALUES (1, 10), (4, 10)");
            befehl.execute(migration("V478__abwesenheit_je_benutzer.sql"));

            assertThat(zustand(befehl)).containsExactly("1|1|false|false|", "2|null|false|false|10,11",
                    "3|null|false|false|10", "4|null|true|false|", "5|null|false|false|12", "6|null|false|false|13");
        }
    }

    private static Connection verbinden() throws SQLException {
        return DriverManager.getConnection(System.getProperty("kompat.db.url"),
                System.getProperty("kompat.db.user", "kompat"), System.getProperty("kompat.db.pass", "kompat"));
    }

    private static String migration(String datei) throws Exception {
        return Files.readString(MIGRATIONEN.resolve(datei), StandardCharsets.UTF_8);
    }

    private static List<String> zustand(Statement befehl) throws SQLException {
        List<String> zeilen = new ArrayList<>();
        try (ResultSet r = befehl.executeQuery("""
                SELECT s.id || '|' || COALESCE(s.benutzer_id::text, 'null') || '|' || s.alle_postfaecher || '|'
                    || s.signatur_anhaengen || '|' || COALESCE((SELECT string_agg(z.postfach_id::text, ',' ORDER BY z.postfach_id)
                        FROM out_of_office_schedule_postfach z WHERE z.schedule_id = s.id), '')
                FROM out_of_office_schedule s ORDER BY s.id""")) {
            while (r.next()) {
                zeilen.add(r.getString(1));
            }
        }
        return zeilen;
    }
}
