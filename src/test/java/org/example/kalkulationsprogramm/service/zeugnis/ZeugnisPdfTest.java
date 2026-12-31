package org.example.kalkulationsprogramm.service.zeugnis;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.example.kalkulationsprogramm.service.BildVorschauService;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Welche Seiten stehen in den ausgelieferten PDFs? */
class ZeugnisPdfTest extends ZeugnisTestBasis {

    @MockitoSpyBean private BildVorschauService bilder;
    private Long projekt;

    @BeforeEach
    void anlegenProjekt() {
        projekt = projekt("2026/09/00001");
    }

    private static List<Integer> seiten(ZeugnisPdf.Datei datei) throws IOException {
        List<Integer> seiten = TestPdfs.seitenNummern(Files.readAllBytes(datei.pfad()));
        if (datei.temporaer()) {
            Files.delete(datei.pfad());
        }
        return seiten;
    }

    private Long geteilt() {
        kiAntwortet(ki(kiTeil("1-2", "Flachstahl", "1"), kiTeil("2,4", "Rundstahl", "2"), kiTeil("3", "Rohr", "3")));
        return zeugnis(4, flachstahl(), rundstahl(), edelstahl());
    }

    @Test
    void teilUndGanzesDokument() throws IOException {
        Long id = geteilt();
        assertThat(seiten(pdf.teil(zeige(id).teile().get(1).id()))).containsExactly(2, 4);
        assertThat(seiten(pdf.dokument(id, null))).containsExactly(1, 2, 3, 4);
        erwarte(HttpStatus.NOT_FOUND, "Zeugnis", () -> pdf.teil(999_999L));
        erwarte(HttpStatus.NOT_FOUND, "Zeugnis", () -> pdf.dokument(999_999L, null));
        erwarte(HttpStatus.NOT_FOUND, "Zeugnis", () -> pdf.dokument(id, projekt));
    }

    @Test
    void nurDieSeitenDesProjektsJedeEinmal() throws IOException {
        Long id = geteilt();
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl(), edelstahl());
        verknuepfe(id, rechnung);
        bucheNachPositionen(rechnung, projekt, projekt, null);
        assertThat(seiten(pdf.dokument(id, projekt))).containsExactly(1, 2, 4);
    }

    @Test
    void projektPdfInListenreihenfolgeMitFoto() throws IOException {
        Long id = geteilt();
        Long rechnung = rechnung("R-1", flachstahl(), rundstahl(), edelstahl());
        verknuepfe(id, rechnung);
        Long foto = zeugnis(1, flachstahl());
        ByteArrayOutputStream bild = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png", bild);
        legeAb(foto, ".png", bild.toByteArray());
        verknuepfe(foto, rechnung);
        setzeAnteile(rechnung, projekt);
        List<Boolean> inTransaktion = new ArrayList<>();
        doAnswer(a -> {
            inTransaktion.add(TransactionSynchronizationManager.isActualTransactionActive());
            return a.callRealMethod();
        }).when(bilder).erzeugeVerkleinert(any(), anyInt());

        ZeugnisPdf.Datei datei = pdf.projekt(projekt);
        assertThat(inTransaktion).as("ohne Datenbankverbindung zusammengefügt").containsExactly(false);
        assertThat(datei.name()).isEqualTo("Zeugnisse_2026_09_00001.pdf");
        // Das Foto (03.09.) steht wie das Sammel-PDF (03.09.) da, danach entscheidet die Nummer des Teils.
        assertThat(seiten(datei)).hasSize(5).startsWith(1, 2, 4, 3);
        assertThat(zeige(foto).seitenGesamt()).isNull();
        assertThat(zeige(foto).aufteilbar()).isFalse();
        assertThat(pdf.teil(zeige(foto).teile().getFirst().id()).pfad().toString()).endsWith(".png");
    }

    @Test
    void projektPdfNieUnvollstaendig() {
        erwarte(HttpStatus.NOT_FOUND, "Zu diesem Projekt gibt es noch keine Zeugnisse.", () -> pdf.projekt(projekt));

        Long rechnung = rechnung("R-1", flachstahl(), rundstahl());
        Long gut = zeugnis(1, flachstahl());
        Long kaputt = zeugnis(1, rundstahl());
        verknuepfe(gut, rechnung);
        verknuepfe(kaputt, rechnung);
        setzeAnteile(rechnung, projekt);
        legeAb(kaputt, ".pdf", "keine pdf".getBytes());
        erwarte(HttpStatus.UNPROCESSABLE_CONTENT, "Muster Stahl GmbH", () -> pdf.projekt(projekt));
        ablage.remove(kaputt);
        erwarte(HttpStatus.UNPROCESSABLE_CONTENT, "Rundstahl", () -> pdf.projekt(projekt));
    }

    @Test
    void scheitertDasZusammenfuegenBleibtKeineDateiLiegen() throws IOException {
        Long zeugnis = zeugnis(1, flachstahl());
        ZeugnisPdfVorlagen vorlagen = mock(ZeugnisPdfVorlagen.class);
        // Ohne Namen scheitert erst der letzte Schritt, da liegt die fertige Datei schon da.
        when(vorlagen.projekt(projekt)).thenReturn(new ZeugnisPdfVorlagen.Vorlage(List.of(new ZeugnisPdfVorlagen.Stueck(
                zeugnis, ablage.get(zeugnis), ablage.get(zeugnis), "a.pdf", null, "Flachstahl", "Muster Stahl GmbH")),
                null));
        Set<Path> vorher = temporaere();
        erwarte(HttpStatus.UNPROCESSABLE_CONTENT, "nicht zusammenfügen",
                () -> new ZeugnisPdf(vorlagen, bilder).projekt(projekt));
        assertThat(temporaere()).isEqualTo(vorher);
    }

    private static Set<Path> temporaere() throws IOException {
        try (var dateien = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return dateien.filter(p -> p.getFileName().toString().startsWith("zeugnis-")).collect(Collectors.toSet());
        }
    }
}
