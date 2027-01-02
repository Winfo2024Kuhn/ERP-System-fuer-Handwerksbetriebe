package org.example.kalkulationsprogramm.service.beleg;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.BelegPdfService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Die Kundenquittung zu einer Bareinnahme, die das Programm selbst schreibt. Ändert sich vor dem Monatsabschluss etwas
 * Gedrucktes, entsteht sie neu. Hochgeladene Dateien bleiben immer, wie sie sind. Ersatzbeleg und Lohnquittung auch:
 * Grund und Lohnmonat stehen nicht am Beleg. Die alte Datei bleibt liegen, der Verlauf nennt ihre Prüfsumme.
 */
@Component
@RequiredArgsConstructor
public class ErzeugteQuittung {

    private static final String DATEINAME = "Quittung-";

    private final BelegPdfService pdf;
    private final ProjektDokumentRepository rechnungen;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    /** Was auf der Quittung steht und sich am Beleg ändern lässt. */
    record Stand(BigDecimal brutto, BigDecimal satz, LocalDate datum, String wofuer, String konto) {

        static Stand von(Beleg beleg) {
            return new Stand(ohneNullen(beleg.getBetragBrutto()), ohneNullen(beleg.getMwstSatz()),
                    beleg.getBelegDatum(), beleg.getBeschreibung(), kontoText(beleg.getSachkonto()));
        }

        private static BigDecimal ohneNullen(BigDecimal wert) {
            return wert == null ? null : wert.stripTrailingZeros();
        }
    }

    /**
     * Vor dem Eintrag in den Verlauf aufrufen, damit er die Prüfsumme der neuen Datei festhält.
     *
     * @param bearbeiter steht als Ersteller darauf; {@code null} = wer gebucht hat
     * @return {@code true}, wenn eine neue Datei am Beleg hängt
     */
    boolean erneuere(Beleg beleg, Stand vorher, Mitarbeiter bearbeiter) {
        if (!istKundenquittung(beleg) || beleg.istFestgeschrieben() || beleg.getStatus() == BelegStatus.VERWORFEN
                || Stand.von(beleg).equals(vorher)) {
            return false;
        }
        BelegPdfService.ErzeugtesPdf neu = pdf.erzeugeQuittung(new BelegPdfService.QuittungDaten(
                beleg.getBetragBrutto(), beleg.getMwstSatz(), beleg.getBelegDatum(), beleg.getGegenpartei(),
                beleg.getBeschreibung(), kontoText(beleg.getSachkonto()), rechnungsnummer(beleg),
                bearbeiter == null ? beleg.getUploadedBy() : bearbeiter));
        Path datei = Belegablage.pfad(uploadPath, neu.gespeicherterDateiname());
        Belegablage.loescheBeiRollback(datei);
        beleg.setGespeicherterDateiname(neu.gespeicherterDateiname());
        beleg.setOriginalDateiname(neu.originalDateiname());
        beleg.setMimeType(neu.mimeType());
        beleg.setDateiHash(neu.sha256());
        return true;
    }

    private static boolean istKundenquittung(Beleg beleg) {
        return beleg.getQuelle() == BelegQuelle.QUITTUNG && beleg.getOriginalDateiname() != null
                && beleg.getOriginalDateiname().startsWith(DATEINAME);
    }

    private String rechnungsnummer(Beleg beleg) {
        if (beleg.getAusgangsrechnungId() == null) {
            return null;
        }
        ProjektDokument rechnung = rechnungen.findById(beleg.getAusgangsrechnungId()).orElse(null);
        return rechnung instanceof ProjektGeschaeftsdokument r ? r.getDokumentid() : null;
    }

    private static String kontoText(Sachkonto konto) {
        return konto == null ? null : konto.getNummer() + " " + konto.getBezeichnung();
    }
}
