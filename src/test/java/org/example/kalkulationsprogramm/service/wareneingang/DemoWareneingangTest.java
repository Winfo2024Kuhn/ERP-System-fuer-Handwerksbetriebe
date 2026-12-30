package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Wird {@code demo-wareneingang.sql} mitgeladen? Den Inhalt prüft {@link DemoWareneingangPostgresTest}. */
class DemoWareneingangTest {

    private static final Path DEMO = Path.of("scripts/demo");
    private static final Pattern SQL_DATEI = Pattern.compile("demo-[a-z-]++\\.sql");
    private static final Pattern FOTO = Pattern.compile("(?<=')wareneingang-[a-z-]++\\.jpg");

    /** Die Dateien aus {@code einrichten.sh}, die in einer Transaktion geladen werden, in dieser Reihenfolge. */
    static List<Path> geladeneDateien() throws IOException {
        String skript = Files.readString(DEMO.resolve("einrichten.sh"));
        int von = skript.indexOf("cat demo-bausteine.sql");
        assertThat(von).isNotNegative();
        return SQL_DATEI.matcher(skript.substring(von, skript.indexOf("| psql", von))).results()
                .map(t -> DEMO.resolve(t.group())).toList();
    }

    @Test
    @DisplayName("Der Wareneingang lädt nach dem Einkauf und vor den Zeiten, die sich nach den Kosten richten")
    void reihenfolge() throws IOException {
        List<String> namen = geladeneDateien().stream().map(p -> p.getFileName().toString()).toList();

        assertThat(namen).doesNotHaveDuplicates()
                .containsSubsequence("demo-einkauf.sql", "demo-wareneingang.sql", "demo-zeiten-auffuellen.sql");
    }

    @Test
    @DisplayName("Zu jedem Foto in den Daten gibt es das Bild")
    void fotosLiegenBereit() throws IOException {
        List<String> fotos = FOTO.matcher(Files.readString(DEMO.resolve("demo-wareneingang.sql"))).results()
                .map(t -> t.group()).toList();

        assertThat(fotos).hasSize(3).allSatisfy(f -> assertThat(DEMO.resolve("bilder").resolve(f)).isRegularFile());
    }
}
