package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Datei einer BWA finden: nur innerhalb der jeweiligen Ordner, nie per „../“ hinaus. */
class BwaDateiZugriffTest {

    @TempDir
    Path uploads;

    private Path anhaenge;
    private BwaDateiablage ablage;
    private BwaDateiZugriff zugriff;

    @BeforeEach
    void setUp() throws IOException {
        anhaenge = Files.createDirectories(uploads.resolve("attachments"));
        ablage = new BwaDateiablage(uploads.toString());
        zugriff = new BwaDateiZugriff(ablage, anhaenge.toString());
    }

    private static BwaUpload bwa(BwaHerkunft herkunft, String name) {
        BwaUpload b = new BwaUpload();
        b.setId(7L);
        b.setHerkunft(herkunft);
        b.setGespeicherterDateiname(name);
        return b;
    }

    @Test
    void mailAnhangUndHochgeladeneDatei() throws IOException {
        Files.write(anhaenge.resolve("anhang.pdf"), "%PDF-mail".getBytes());
        String name = ablage.speichere("%PDF-upload".getBytes());

        assertThat(zugriff.lies(bwa(BwaHerkunft.EMAIL, "anhang.pdf"))).hasValueSatisfying(
                inhalt -> assertThat(new String(inhalt)).isEqualTo("%PDF-mail"));
        assertThat(zugriff.lies(bwa(BwaHerkunft.HOCHGELADEN, name))).hasValueSatisfying(
                inhalt -> assertThat(new String(inhalt)).isEqualTo("%PDF-upload"));
        assertThat(name).endsWith(".pdf");
        assertThat(uploads.resolve("bwa").resolve(name)).exists();
    }

    @Test
    void pfadTraversalWirdAbgewiesen() throws IOException {
        Files.write(uploads.resolve("geheim.pdf"), "geheim".getBytes());

        assertThat(zugriff.pfad(bwa(BwaHerkunft.EMAIL, "../geheim.pdf"))).isEmpty();
        assertThat(zugriff.pfad(bwa(BwaHerkunft.EMAIL, "../../etc/passwd"))).isEmpty();
        assertThat(zugriff.pfad(bwa(BwaHerkunft.HOCHGELADEN, "../geheim.pdf"))).isEmpty();
        assertThat(zugriff.pfad(bwa(BwaHerkunft.HOCHGELADEN, "keine-uuid.pdf"))).isEmpty();
    }

    @Test
    void handBwaUndFehlendeDateiHabenKeinePdf() {
        assertThat(zugriff.pfad(bwa(BwaHerkunft.HAND, "anhang.pdf"))).isEmpty();
        assertThat(zugriff.pfad(bwa(BwaHerkunft.EMAIL, null))).isEmpty();
        assertThat(zugriff.lies(bwa(BwaHerkunft.EMAIL, "gibt-es-nicht.pdf"))).isEmpty();
    }

    @Test
    void loeschtNurHochgeladeneDateien() throws IOException {
        Files.write(anhaenge.resolve("anhang.pdf"), "%PDF".getBytes());
        String name = ablage.speichere("%PDF".getBytes());

        zugriff.loescheHochgeladene(bwa(BwaHerkunft.EMAIL, "anhang.pdf"));
        zugriff.loescheHochgeladene(bwa(BwaHerkunft.HOCHGELADEN, name));

        assertThat(anhaenge.resolve("anhang.pdf")).exists();
        assertThat(uploads.resolve("bwa").resolve(name)).doesNotExist();
    }
}
