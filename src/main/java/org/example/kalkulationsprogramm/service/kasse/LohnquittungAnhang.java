package org.example.kalkulationsprogramm.service.kasse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.BelegPdfService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;

/**
 * Hängt an einen Ehegattengehalt-Lohnbeleg die Lohnquittung als Belegdatei – so wie die
 * Kundenquittung an einer Bareinnahme (Quelle {@link BelegQuelle#QUITTUNG}, Datei unter
 * {@code {upload.path}/belege/<UUID>_Lohnquittung-<datum>.pdf}, Fingerabdruck in dateiHash).
 *
 * <p>Wird vor dem Speichern des Belegs aufgerufen, damit Protokoll und Hash-Kette die Datei
 * mit erfassen. Schlägt die PDF fehl, bleibt die Buchung ohne Datei bestehen (nur eine Warnung
 * im Log, ohne Namen und Beträge). Rollt die Buchung zurück, wird die Datei wieder gelöscht.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LohnquittungAnhang {

    private final BelegPdfService belegPdfService;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    /** @param monat für welchen Monat der Lohn ist; übergeben wird er manchmal erst im nächsten */
    public void haengeAn(Beleg lohn, YearMonth monat, String empfaenger, Mitarbeiter ersteller) {
        BelegPdfService.ErzeugtesPdf pdf;
        try {
            pdf = belegPdfService.erzeugeLohnquittung(new BelegPdfService.LohnquittungDaten(
                    lohn.getBetragBrutto(), lohn.getBelegDatum(), monat,
                    empfaenger, ersteller));
        } catch (RuntimeException e) {
            log.warn("Lohnquittung zur Lohnbuchung vom {} konnte nicht erstellt werden ({}) - Buchung ohne Datei",
                    lohn.getBelegDatum(), e.getClass().getSimpleName());
            return;
        }
        Path datei = belegPfad(pdf.gespeicherterDateiname());
        if (pdf.sha256() == null || pdf.sha256().isBlank()) {
            loesche(datei);
            log.warn("Lohnquittung zur Lohnbuchung vom {} ohne Fingerabdruck verworfen - Buchung ohne Datei",
                    lohn.getBelegDatum());
            return;
        }
        lohn.setGespeicherterDateiname(pdf.gespeicherterDateiname());
        lohn.setOriginalDateiname(pdf.originalDateiname());
        lohn.setMimeType(pdf.mimeType());
        lohn.setDateiHash(pdf.sha256());
        lohn.setQuelle(BelegQuelle.QUITTUNG);
        loescheBeiRollback(datei);
    }

    private Path belegPfad(String name) {
        Path basis = Path.of(uploadPath, "belege").toAbsolutePath().normalize();
        Path ziel = basis.resolve(Path.of(name).getFileName().toString()).normalize();
        if (!ziel.startsWith(basis) || ziel.equals(basis)) {
            throw new IllegalStateException("Ungültiger Belegpfad");
        }
        return ziel;
    }

    private void loescheBeiRollback(Path datei) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    loesche(datei);
                }
            }
        });
    }

    private static void loesche(Path datei) {
        try {
            Files.deleteIfExists(datei);
        } catch (IOException e) {
            log.warn("Lohnquittung nach fehlgeschlagener Buchung konnte nicht gelöscht werden: {}", datei.getFileName());
        }
    }
}
