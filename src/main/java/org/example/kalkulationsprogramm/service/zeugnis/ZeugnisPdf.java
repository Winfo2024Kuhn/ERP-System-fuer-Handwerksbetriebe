package org.example.kalkulationsprogramm.service.zeugnis;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.example.kalkulationsprogramm.service.BildVorschauService;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPdfVorlagen.Stueck;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPdfVorlagen.Vorlage;
import org.springframework.core.io.PathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Schneidet einzelne Zeugnisse aus dem Original und fügt alle eines Projekts zusammen. Das Original bleibt unverändert.
 * Geschnittenes liegt in einer temporären Datei, nie als Ganzes im Arbeitsspeicher. Bewusst ohne Transaktion: Die Daten
 * lädt {@link ZeugnisPdfVorlagen} vorher, beim Schneiden ist keine Datenbankverbindung belegt. Dazu gehört, dass die
 * PDF-Pfade ohne Open-in-View laufen ({@code OpenEntityManagerInViewConfig}).
 */
@Service
@RequiredArgsConstructor
public class ZeugnisPdf {

    /** Kantenlänge eines Fotos in der Gesamt-PDF; Text bleibt damit gut lesbar. */
    private static final int FOTO_KANTE = 2400;
    private static final Pattern UNERWUENSCHT = Pattern.compile("[^\\p{L}\\p{N}-]++");

    private final ZeugnisPdfVorlagen vorlagen;
    private final BildVorschauService bilder;

    /** @param temporaer nach dem Ausliefern löschen; sonst ist es das Original */
    public record Datei(Path pfad, String name, boolean temporaer) {
    }

    public Datei teil(Long teilId) {
        return ausschnitt(vorlagen.teil(teilId));
    }

    /** @param projektId {@code null} = ganzes Dokument, sonst nur die Seiten dieses Projekts, jede einmal */
    public Datei dokument(Long dokumentId, Long projektId) {
        return ausschnitt(projektId == null ? vorlagen.dokument(dokumentId)
                : vorlagen.dokumentImProjekt(dokumentId, projektId));
    }

    private static Datei original(Stueck stueck) {
        if (stueck.datei() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Die Datei zu diesem Zeugnis wurde nicht gefunden.");
        }
        String name = stueck.dateiname();
        return new Datei(stueck.datei(), name == null || name.isBlank() ? "Werkstoffzeugnis" : name, false);
    }

    /** Teile eines einzigen Dokuments. */
    private static Datei ausschnitt(Vorlage vorlage) {
        List<Stueck> stuecke = vorlage.stuecke();
        Stueck erstes = stuecke.getFirst();
        if (stuecke.stream().anyMatch(t -> t.seiten() == null)) {
            return original(erstes);
        }
        Path ziel = null;
        try {
            if (erstes.pdf() == null) {
                throw new IOException("Keine PDF");
            }
            ziel = temporaer();
            schneide(erstes.pdf(), stuecke, new HashSet<>(), ziel);
            return new Datei(ziel, "Zeugnis_" + bereinigt(vorlage.name()) + ".pdf", true);
        } catch (IOException | RuntimeException e) {
            loesche(ziel);
            throw unlesbar(erstes);
        }
    }

    /** Alle Zeugnisse des Projekts in der Reihenfolge der Liste; steht eine Seite in mehreren Teilen, nur einmal. */
    public Datei projekt(Long projektId) {
        Vorlage vorlage = vorlagen.projekt(projektId);
        List<Path> geschnitten = new ArrayList<>();
        Map<Long, Set<Integer>> gedruckt = new HashMap<>();
        Path ziel = null;
        try {
            for (Stueck stueck : vorlage.stuecke()) {
                Path datei = temporaer();
                geschnitten.add(datei);
                haengeAn(stueck, gedruckt.computeIfAbsent(stueck.dokumentId(), id -> new HashSet<>()), datei);
            }
            ziel = temporaer();
            fuegeZusammen(geschnitten, ziel);
            return new Datei(ziel, "Zeugnisse_" + bereinigt(vorlage.name()) + ".pdf", true);
        } catch (ResponseStatusException unlesbar) {
            throw unlesbar;
        } catch (IOException | RuntimeException e) {
            loesche(ziel);
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Die Zeugnisse lassen sich nicht zusammenfügen.");
        } finally {
            geschnitten.forEach(ZeugnisPdf::loesche);
        }
    }

    private void haengeAn(Stueck stueck, Set<Integer> gedruckt, Path ziel) {
        try {
            if (stueck.pdf() != null) {
                schneide(stueck.pdf(), List.of(stueck), gedruckt, ziel);
            } else if (stueck.datei() != null) {
                alsSeite(stueck.datei(), ziel);
            } else {
                throw new IOException("Datei fehlt");
            }
        } catch (IOException | RuntimeException ursache) {
            throw unlesbar(stueck);
        }
    }

    /** Schreibt die noch nicht gedruckten Seiten; sind alle schon da, bleibt die Datei leer. */
    private static void schneide(Path pdf, List<Stueck> teile, Set<Integer> gedruckt, Path ziel)
            throws IOException {
        try (PDDocument original = ZeugnisDateien.oeffne(pdf); OutputStream aus = Files.newOutputStream(ziel)) {
            Set<Integer> seiten = new TreeSet<>();
            teile.forEach(t -> seiten.addAll(ZeugnisSeiten.von(t.seiten(), original.getNumberOfPages())));
            if (seiten.isEmpty()) {
                throw new IOException("Keine der Seiten gibt es in der PDF");
            }
            seiten.removeIf(s -> !gedruckt.add(s));
            if (!seiten.isEmpty()) {
                PdfSeitenAuswahl.schneide(original, List.copyOf(seiten), aus);
            }
        }
    }

    /** Ein Foto als eigene Seite, richtig herum gedreht. */
    private void alsSeite(Path foto, Path ziel) throws IOException {
        byte[] jpeg = bilder.erzeugeVerkleinert(new PathResource(foto), FOTO_KANTE);
        if (jpeg == null || jpeg.length == 0) {
            throw new IOException("Bild nicht lesbar");
        }
        try (PDDocument dokument = new PDDocument()) {
            PDImageXObject bild = PDImageXObject.createFromByteArray(dokument, jpeg, "zeugnis");
            float faktor = PDRectangle.A4.getWidth() / Math.min(bild.getWidth(), bild.getHeight());
            PDRectangle groesse = new PDRectangle(bild.getWidth() * faktor, bild.getHeight() * faktor);
            PDPage seite = new PDPage(groesse);
            dokument.addPage(seite);
            try (PDPageContentStream inhalt = new PDPageContentStream(dokument, seite)) {
                inhalt.drawImage(bild, 0, 0, groesse.getWidth(), groesse.getHeight());
            }
            dokument.save(ziel.toFile());
        }
    }

    private static void fuegeZusammen(List<Path> stuecke, Path ziel) throws IOException {
        PDFMergerUtility merger = new PDFMergerUtility();
        for (Path stueck : stuecke) {
            if (Files.size(stueck) > 0) {
                merger.addSource(stueck.toFile());
            }
        }
        merger.setDestinationFileName(ziel.toString());
        merger.mergeDocuments(IOUtils.createTempFileOnlyStreamCache());
    }

    private static ResponseStatusException unlesbar(Stueck stueck) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Das Zeugnis „" + stueck.bezeichnung()
                + "“ von " + stueck.lieferant() + " lässt sich nicht lesen.");
    }

    private static String bereinigt(String name) {
        String sauber = UNERWUENSCHT.matcher(name.strip()).replaceAll("_");
        return sauber.length() > 80 ? sauber.substring(0, 80) : sauber;
    }

    private static Path temporaer() throws IOException {
        return Files.createTempFile("zeugnis-", ".pdf");
    }

    private static void loesche(Path datei) {
        if (datei != null) {
            try {
                Files.deleteIfExists(datei);
            } catch (IOException e) {
                datei.toFile().deleteOnExit();
            }
        }
    }
}
