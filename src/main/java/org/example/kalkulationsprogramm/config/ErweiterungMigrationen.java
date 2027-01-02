package org.example.kalkulationsprogramm.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.util.ClassUtils;
import org.springframework.web.util.UriUtils;

/**
 * Spielt die Datenbank-Migrationen von Erweiterungen ein ({@code db/erweiterungen/<name>/V1__….sql}).
 * Erweiterungen sind private Zusatzfunktionen einzelner Betriebe, die beim Bau dazugelegt werden
 * (docs/ERWEITERUNGEN.md). Ohne Erweiterung passiert hier nichts.
 *
 * <p>Jede Erweiterung hat ihre eigene Historie {@code flyway_erweiterung_<name>} und zählt ihre
 * Nummern für sich. Die Einstellungen des Programms (Ort, out-of-order, Callbacks …) gelten hier
 * bewusst nicht: Übernommen wird nur die Datenbankverbindung.
 *
 * <p>Ordnername, Historientabelle und Einstellungen sind ein Versprechen an die Erweiterungen:
 * Wer sie ändert, lässt den Start bei diesen Betrieben scheitern.
 */
public class ErweiterungMigrationen {

    /** Ordner im Klassenpfad, in den Erweiterungen ihre Migrationen legen. */
    static final String ORT = "db/erweiterungen";

    private static final Logger log = LoggerFactory.getLogger(ErweiterungMigrationen.class);

    private static final String HISTORIE = "flyway_erweiterung_";
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9]{0,29}");

    /**
     * Nur {@code V<n>__….sql} ab 1. Wiederholbare Migrationen (R__) und Callbacks liefen ohne feste
     * Reihenfolge, V0 und Tippfehler wie {@code V1_x.sql} ließe Flyway still aus.
     */
    private static final Pattern DATEI = Pattern.compile("V[1-9][0-9]*+__.+\\.sql");

    private final String ort;
    private final ClassLoader classLoader;

    public ErweiterungMigrationen(String ort) {
        this(ort, ClassUtils.getDefaultClassLoader());
    }

    ErweiterungMigrationen(String ort, ClassLoader classLoader) {
        this.ort = ort;
        this.classLoader = classLoader;
    }

    /**
     * Bringt alle Erweiterungen alphabetisch auf den neuesten Stand. Scheitert eine, bricht der
     * Start ab, damit das Nachtupdate auf die vorherige Version zurückgeht.
     */
    public void migriere(DataSource dataSource) {
        for (String name : namen()) {
            migriere(name, dataSource);
        }
    }

    private void migriere(String name, DataSource dataSource) {
        try {
            int anzahl = Flyway.configure(classLoader)
                    .dataSource(dataSource)
                    .locations("classpath:" + ort + "/" + name)
                    .table(HISTORIE + name)
                    // Das Schema ist nie leer: unterhalb von V1 beginnen, sonst fiele V1 weg
                    .baselineOnMigrate(true)
                    .baselineVersion("0")
                    .outOfOrder(false)
                    .validateOnMigrate(true)
                    .placeholderReplacement(false)
                    .load()
                    .migrate().migrationsExecuted;
            log.info("Erweiterung \"{}\": {} neue Datenbank-Migration(en) eingespielt.", name, anzahl);
        } catch (FlywayException e) {
            throw new IllegalStateException("Die Datenbank-Migration der Erweiterung \"" + name
                    + "\" ist gescheitert, das Programm startet nicht. Ordner: " + ort + "/" + name, e);
        }
    }

    String ort() {
        return ort;
    }

    /** Namen aller Erweiterungen mit SQL-Dateien, alphabetisch. Ungültiger Ordner- oder Dateiname: Abbruch. */
    List<String> namen() {
        TreeSet<String> namen = new TreeSet<>();
        for (Resource datei : sqlDateien()) {
            String pfad = pfadAbOrt(datei);
            String name = pfad.split("/", 2)[0];
            if (!NAME.matcher(name).matches()) {
                throw new IllegalStateException("Ungueltiger Name einer Erweiterung: \"" + name + "\" in " + ort
                        + ". Erlaubt sind Kleinbuchstaben (a-z) und Ziffern, vorne ein Buchstabe, hoechstens 30 Zeichen.");
            }
            if (!DATEI.matcher(pfad.substring(pfad.lastIndexOf('/') + 1)).matches()) {
                throw new IllegalStateException("Ungueltige Datei in der Erweiterung \"" + name + "\": \""
                        + pfad.substring(name.length() + 1) + "\". Erlaubt sind nur Migrationen wie V1__beschreibung.sql,"
                        + " ab Nummer 1 und mit zwei Unterstrichen.");
            }
            namen.add(name);
        }
        return List.copyOf(namen);
    }

    private Resource[] sqlDateien() {
        try {
            // Fehlt der Ordner, ist das Ergebnis leer
            return new PathMatchingResourcePatternResolver(classLoader)
                    .getResources("classpath*:" + ort + "/**/*.sql");
        } catch (IOException e) {
            throw new UncheckedIOException("Erweiterungen in " + ort + " konnten nicht gelesen werden", e);
        }
    }

    /** {@code <name>/V1__….sql}; aus der URL, weil die Dateien im Betrieb im JAR liegen. */
    private String pfadAbOrt(Resource datei) {
        try {
            String url = datei.getURL().toString();
            return UriUtils.decode(url.substring(url.lastIndexOf("/" + ort + "/") + ort.length() + 2),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Erweiterung in " + ort + " konnte nicht gelesen werden", e);
        }
    }
}
