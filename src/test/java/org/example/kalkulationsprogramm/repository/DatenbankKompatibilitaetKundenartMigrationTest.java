package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Ordnet V470 bestehende Kunden auf echtem PostgreSQL richtig zu? Die Namensregeln nutzen
 * PostgreSQL-Regex ({@code ~*}, Wortgrenzen {@code \m}/{@code \M}), die H2 nicht kennt.
 *
 * <p>Statt die Regex zu kopieren, laeuft die Migrationsdatei selbst: auf einer temporaeren
 * Tabelle {@code kunde}. Temporaere Tabellen liegen in {@code pg_temp}, das PostgreSQL bei
 * Tabellennamen immer zuerst durchsucht - die echte Kundentabelle bleibt unberuehrt, und die
 * Tabelle verschwindet mit der Verbindung. Nur Dummy-Namen.
 */
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetKundenartMigrationTest {

    private static final Path V470 = Path.of("src", "main", "resources", "db", "postgresql", "migration",
            "V470__kunde_kundenart_ustid_leitweg.sql");

    @Test
    @DisplayName("V470 ordnet Bestandskunden nach dem Namen Firma, Behörde oder Privat zu, auch im zweiten Lauf")
    void ordnetBestandNachNamenZu() throws Exception {
        Map<String, String> erwartet = new LinkedHashMap<>();
        erwartet.put("Mustermann GmbH", "FIRMA");
        erwartet.put("Stadt Musterstadt", "OEFFENTLICH");
        erwartet.put("Stadtbau Muster GmbH", "FIRMA");
        erwartet.put("WEG Musterstraße 5", "PRIVAT");
        erwartet.put("Max Schulze", "PRIVAT");
        erwartet.put("Grundschule Musterstadt", "OEFFENTLICH");
        erwartet.put("Fahrschule Muster", "PRIVAT");
        erwartet.put("Zweckverband Muster", "OEFFENTLICH");
        erwartet.put("Maria-Stern-Schule", "OEFFENTLICH");
        erwartet.put("Freistaat Muster", "OEFFENTLICH");
        erwartet.put("Bauamt Musterstadt", "OEFFENTLICH");
        erwartet.put("Gymnasium Musterstadt", "OEFFENTLICH");
        erwartet.put("Max Mustermann", "PRIVAT");

        String migration = Files.readString(V470, StandardCharsets.UTF_8);
        try (Connection verbindung = DriverManager.getConnection(System.getProperty("kompat.db.url"),
                System.getProperty("kompat.db.user", "kompat"), System.getProperty("kompat.db.pass", "kompat"));
                Statement befehl = verbindung.createStatement()) {
            befehl.execute("CREATE TEMP TABLE kunde (id SERIAL PRIMARY KEY, name VARCHAR(255))");
            try (PreparedStatement einfuegen = verbindung.prepareStatement("INSERT INTO kunde (name) VALUES (?)")) {
                for (String name : erwartet.keySet()) {
                    einfuegen.setString(1, name);
                    einfuegen.executeUpdate();
                }
            }

            befehl.execute(migration);
            assertThat(zuordnung(befehl)).isEqualTo(erwartet);

            // Zweiter Lauf (idempotent): ändert nichts, auch keine im Büro umgestellte Art
            befehl.execute("UPDATE kunde SET kundenart = 'FIRMA' WHERE name = 'Max Schulze'");
            befehl.execute(migration);
            erwartet.put("Max Schulze", "FIRMA");
            assertThat(zuordnung(befehl)).isEqualTo(erwartet);
        }
    }

    private static Map<String, String> zuordnung(Statement befehl) throws Exception {
        Map<String, String> ergebnis = new LinkedHashMap<>();
        try (ResultSet zeilen = befehl.executeQuery("SELECT name, kundenart FROM kunde ORDER BY id")) {
            while (zeilen.next()) {
                ergebnis.put(zeilen.getString("name"), zeilen.getString("kundenart"));
            }
        }
        return ergebnis;
    }
}
