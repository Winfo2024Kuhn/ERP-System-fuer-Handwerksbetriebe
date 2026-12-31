package org.example.kalkulationsprogramm.service.zeugnis;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Optional;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Die Datei hinter einem Zeugnis: Ist es eine PDF, wie viele Seiten hat sie, lässt sie sich aufteilen? */
@Component
@RequiredArgsConstructor
class ZeugnisDateien {

    static final String WIRD_GELESEN = "Das Zeugnis wird gerade gelesen. Bitte warte einen Moment.";

    private final LieferantDokumentDateiService dateien;

    /**
     * @param pdf    {@code null}, wenn es keine PDF ist, z. B. ein Foto
     * @param seiten {@code null}, wenn sich die Seiten nicht zählen lassen
     */
    record Lage(Path pdf, Integer seiten) {

        /** Warum sich diese Datei nicht aufteilen lässt, als fertiger Satz; {@code null}, wenn es geht. */
        String grundGegenAufteilen() {
            if (pdf == null) {
                return "Nur PDFs lassen sich aufteilen, dieses Zeugnis ist keine.";
            }
            if (seiten == null) {
                return "Die PDF lässt sich nicht öffnen.";
            }
            if (seiten <= 1) {
                return "Die PDF hat nur eine Seite.";
            }
            return seiten > ZeugnisSeiten.HOECHSTENS
                    ? "Die PDF hat mehr als " + ZeugnisSeiten.HOECHSTENS + " Seiten, das ist zu viel zum Aufteilen."
                    : null;
        }
    }

    Lage lage(LieferantDokument dokument) {
        return lage(dateien.findePdf(dokument).orElse(null));
    }

    static Lage lage(Path pdf) {
        return new Lage(pdf, pdf == null ? null : zaehle(pdf));
    }

    /** Warum sich dieses Zeugnis gerade nicht aufteilen lässt; {@code null}, wenn es geht. */
    static String grundGegenAufteilen(ZeugnisAufteilung aufteilung, Lage lage, LocalDateTime jetzt) {
        if (!aufteilung.getDokument().isZeugnisAufteilen()) {
            return "Dieses Zeugnis war schon vor der Aufteilung da und bleibt deshalb ganz.";
        }
        if (aufteilung.wirdGelesen(jetzt)) {
            return WIRD_GELESEN;
        }
        return lage.grundGegenAufteilen();
    }

    Optional<Path> datei(LieferantDokument dokument) {
        return dateien.findeDatei(dokument);
    }

    Optional<Path> pdf(LieferantDokument dokument) {
        return dateien.findePdf(dokument);
    }

    /** Der Arbeitsspeicher bleibt frei, große PDFs liegen beim Lesen in einer temporären Datei. */
    static PDDocument oeffne(Path pdf) throws IOException {
        return Loader.loadPDF(pdf.toFile(), IOUtils.createTempFileOnlyStreamCache());
    }

    private static Integer zaehle(Path pdf) {
        try (PDDocument dokument = oeffne(pdf)) {
            return dokument.getNumberOfPages();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
