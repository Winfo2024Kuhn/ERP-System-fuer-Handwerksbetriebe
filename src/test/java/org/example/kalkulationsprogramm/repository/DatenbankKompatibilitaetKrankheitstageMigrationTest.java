package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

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
 * Ordnet V480 alte Krankheitstage auf echtem PostgreSQL richtig zu? Die Migrationsdatei selbst läuft auf temporären
 * Tabellen ({@code pg_temp} durchsucht PostgreSQL zuerst), die echten bleiben unberührt. Nur Dummy-Daten.
 */
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetKrankheitstageMigrationTest {

    private static final Path V480 = Path.of("src", "main", "resources", "db", "postgresql", "migration",
            "V480__krankheitstage_phasen_zuordnen.sql");

    /** Mitarbeiter 1: laufend (10); 2: zurückgenommen (20); 3: beendet mit altem, offenem Phasenende (30); 4: ohne Meldung. */
    private static final String STAND_VORHER = """
            CREATE TEMP TABLE langzeitkrankmeldung (id BIGINT PRIMARY KEY, mitarbeiter_id BIGINT NOT NULL, beginn DATE NOT NULL,
                ende DATE, status VARCHAR(255) NOT NULL);
            CREATE TEMP TABLE langzeitkrankmeldung_phase (id BIGINT PRIMARY KEY, langzeitkrankmeldung_id BIGINT NOT NULL,
                typ VARCHAR(255) NOT NULL, von_datum DATE NOT NULL, bis_datum DATE);
            CREATE TEMP TABLE abwesenheit (id BIGINT PRIMARY KEY, mitarbeiter_id BIGINT NOT NULL, typ VARCHAR(20) NOT NULL,
                datum DATE NOT NULL, stunden NUMERIC(10, 2) NOT NULL, langzeitkrankmeldung_id BIGINT,
                langzeitkrankmeldung_phase_id BIGINT);
            INSERT INTO langzeitkrankmeldung (id, mitarbeiter_id, beginn, ende, status) VALUES
                (10, 1, '2026-01-01', NULL, 'LAUFEND'),
                (20, 2, '2026-01-01', NULL, 'ABGEBROCHEN'),
                (30, 3, '2026-01-01', '2026-01-20', 'BEENDET');
            INSERT INTO langzeitkrankmeldung_phase (id, langzeitkrankmeldung_id, typ, von_datum, bis_datum) VALUES
                (101, 10, 'LOHNFORTZAHLUNG', '2026-01-01', '2026-02-11'), (102, 10, 'KRANKENGELD', '2026-02-12', NULL),
                (201, 20, 'LOHNFORTZAHLUNG', '2026-01-01', '2026-02-11'), (301, 30, 'LOHNFORTZAHLUNG', '2026-01-01', NULL);
            INSERT INTO abwesenheit (id, mitarbeiter_id, typ, datum, stunden, langzeitkrankmeldung_id, langzeitkrankmeldung_phase_id) VALUES
                (1, 1, 'KRANKHEIT', '2025-12-31', 8, NULL, NULL),  -- vor dem Beginn
                (2, 1, 'KRANKHEIT', '2026-01-01', 8, NULL, NULL),  -- erster Tag
                (3, 1, 'KRANKHEIT', '2026-02-11', 8, NULL, NULL),  -- letzter Tag der Lohnfortzahlung
                (4, 1, 'KRANKHEIT', '2026-02-12', 8, NULL, NULL),  -- erster Tag Krankengeld
                (5, 1, 'KRANKHEIT', '2030-01-02', 8, NULL, NULL),  -- offene Phase, weit in der Zukunft
                (6, 1, 'URLAUB', '2026-01-02', 8, NULL, NULL),     -- keine Krankheit
                (7, 1, 'KRANKHEIT', '2026-01-05', 8, 10, 102),     -- schon zugeordnet, bleibt
                (8, 1, 'KRANKHEIT', '2026-02-13', 8, 10, NULL),    -- hängt nur noch an der Meldung
                (9, 1, 'KRANKHEIT', '2026-02-16', 8, 99, NULL),    -- gehört zu einer anderen Meldung
                (10, 2, 'KRANKHEIT', '2026-01-02', 8, NULL, NULL), -- zurückgenommene Meldung
                (11, 3, 'KRANKHEIT', '2026-01-20', 8, NULL, NULL), -- letzter Krankheitstag
                (12, 3, 'KRANKHEIT', '2026-01-21', 8, NULL, NULL), -- nach dem Ende
                (13, 4, 'KRANKHEIT', '2026-01-02', 8, NULL, NULL); -- Mitarbeiter ohne Meldung
            """;

    private static final List<String> ERWARTET = List.of("1|-|-", "2|10|101", "3|10|101", "4|10|102", "5|10|102", "6|-|-",
            "7|10|102", "8|10|102", "9|99|-", "10|-|-", "11|30|301", "12|-|-", "13|-|-");

    @Test
    @DisplayName("V480: nur Krankheitstage ohne Phase bekommen die Phase ihres Tages, der zweite Lauf ändert nichts")
    void ordnetAlteKrankheitstageZu() throws Exception {
        try (Connection verbindung = DriverManager.getConnection(System.getProperty("kompat.db.url"),
                System.getProperty("kompat.db.user", "kompat"), System.getProperty("kompat.db.pass", "kompat"));
                Statement befehl = verbindung.createStatement()) {
            befehl.execute(STAND_VORHER);
            String migration = Files.readString(V480);

            assertThat(befehl.executeUpdate(migration)).isEqualTo(6);
            assertThat(zustand(befehl)).isEqualTo(ERWARTET);

            assertThat(befehl.executeUpdate(migration)).as("zweiter Lauf").isZero();
            assertThat(zustand(befehl)).isEqualTo(ERWARTET);
        }
    }

    private static List<String> zustand(Statement befehl) throws SQLException {
        List<String> zeilen = new ArrayList<>();
        try (ResultSet r = befehl.executeQuery("SELECT id || '|' || COALESCE(langzeitkrankmeldung_id::text, '-') || '|' "
                + "|| COALESCE(langzeitkrankmeldung_phase_id::text, '-') FROM abwesenheit ORDER BY id")) {
            while (r.next()) zeilen.add(r.getString(1));
        }
        return zeilen;
    }
}
