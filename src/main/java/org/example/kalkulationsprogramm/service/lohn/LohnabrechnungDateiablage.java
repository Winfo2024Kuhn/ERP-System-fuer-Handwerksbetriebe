package org.example.kalkulationsprogramm.service.lohn;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import org.example.kalkulationsprogramm.service.pdf.PdfOrdnerAblage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Ablage der Lohnabrechnungs-PDFs im Lohnabrechnungs-Ordner ({@code file.lohnabrechnung-dir}):
 * immer unter einem neuen UUID-Namen, nie unter dem Namen, den Browser oder E-Mail mitbringen
 * ({@link PdfOrdnerAblage}). Gemeinsam genutzt vom Import aus Steuerberater-Mails, vom Nachtragen,
 * Bearbeiten und der Sammel-Ablage. Eine Lohnabrechnung ist eine Personendatei: Sie darf nach einem
 * Rollback nicht unauffindbar im Ordner liegen bleiben ({@link #speichereBisZumRollback}). Ersetzte PDFs
 * werden nie gelöscht, sie bleiben als frühere Fassung abrufbar ({@code LohnabrechnungFassungen}).
 * {@link #finde} sucht für den Download auch in den alten E-Mail-Anhängen ({@code file.mail-attachment-dir}),
 * auf die frühe Importe noch direkt zeigen.
 */
@Component
public class LohnabrechnungDateiablage {

    private final PdfOrdnerAblage lohnOrdner;
    private final PdfOrdnerAblage mailAnhaenge;

    public LohnabrechnungDateiablage(@Value("${file.lohnabrechnung-dir:uploads/lohnabrechnungen}") String ordner,
            @Value("${file.mail-attachment-dir}") String mailAnhangOrdner) {
        this.lohnOrdner = new PdfOrdnerAblage(Path.of(ordner));
        this.mailAnhaenge = new PdfOrdnerAblage(Path.of(mailAnhangOrdner));
    }

    /**
     * Die Datei zu einem gespeicherten Namen: erst im Lohnabrechnungs-Ordner, dann in den alten
     * E-Mail-Anhängen. Namen, die aus dem Ordner herausführen, finden nie etwas.
     */
    public Optional<Path> finde(String gespeicherterName) {
        return lohnOrdner.finde(gespeicherterName).or(() -> mailAnhaenge.finde(gespeicherterName));
    }

    /** Speichert die PDF und liefert den gespeicherten Dateinamen ({@code <uuid>.pdf}). */
    public String speichere(byte[] pdf) throws IOException {
        return lohnOrdner.speichere(pdf);
    }

    /** Wie {@link #speichere}, wirft aber ungeprüft – für Aufrufer ohne IOException in der Signatur. */
    public String speichereOderWirf(byte[] pdf) {
        return lohnOrdner.speichereOderWirf(pdf);
    }

    /**
     * Speichert die PDF und löscht sie wieder, wenn die laufende Transaktion zurückgerollt wird.
     * Ohne Transaktion wie {@link #speichereOderWirf}.
     */
    public String speichereBisZumRollback(byte[] pdf) {
        return lohnOrdner.speichereBisZumRollback(pdf);
    }

    /** Löscht eine abgelegte PDF; Namen, die aus dem Ordner herausführen, werden ignoriert. */
    public void loesche(String gespeicherterName) {
        lohnOrdner.loesche(gespeicherterName);
    }
}
