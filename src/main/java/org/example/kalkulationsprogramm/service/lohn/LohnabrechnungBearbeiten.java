package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungEingaben.LohnPdf;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Eine falsch eingetragene Lohnabrechnung korrigieren – egal ob von Hand nachgetragen oder vom
 * Steuerberater. Änderbar sind nur der Bruttolohn und die PDF; Mitarbeiter, Monat, Jahr, Status,
 * Steuerberater und Herkunft bleiben.
 *
 * <ul>
 *   <li>Ändert sich der Bruttolohn oder kommt eine neue PDF, wird vorher der bisherige Stand als Fassung
 *       gesichert ({@link LohnabrechnungFassungen}). <b>Keine Datei wird gelöscht.</b></li>
 *   <li>Neuer Bruttolohn: Der Nettolohn wird leer (er passt nicht mehr; der alte steht in der Fassung).</li>
 *   <li>Ohne Datei bleibt die PDF. Mit Datei wird die neue (ggf. zugeschnittene) PDF abgelegt; hat sie mehr
 *       als eine Seite, sind die Seiten Pflicht. Rollback oder Fehler beim Speichern: Die neue Datei wird
 *       wieder gelöscht.</li>
 *   <li>Ohne Änderung (gleicher Bruttolohn, keine Datei): keine Fassung, nichts wird gespeichert.</li>
 * </ul>
 * Regeln für Bruttolohn und PDF wie beim Nachtragen ({@link LohnabrechnungEingaben}).
 */
@Service
@RequiredArgsConstructor
public class LohnabrechnungBearbeiten {

    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnabrechnungDateiablage dateiablage;
    private final LohnabrechnungFassungen fassungen;
    private final LohnabrechnungAnzeige anzeige;

    /** @param bearbeiter Anzeigename des angemeldeten Benutzers für die Fassung */
    @Transactional
    public LohnabrechnungDto bearbeiten(Long id, BigDecimal bruttolohn, MultipartFile datei, String seiten,
            String bearbeiter) {
        BigDecimal brutto = LohnabrechnungEingaben.gueltigerBrutto(bruttolohn);
        Lohnabrechnung abrechnung = (id == null ? null : lohnabrechnungRepository.findById(id).orElse(null));
        if (abrechnung == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Lohnabrechnung nicht gefunden.");
        }
        LohnPdf pdf = LohnabrechnungEingaben.pdfFuerPerson(datei, seiten,
                LohnMonatEingabe.personName(abrechnung.getMitarbeiter()));
        boolean neuerBrutto = abrechnung.getBruttolohn() == null || abrechnung.getBruttolohn().compareTo(brutto) != 0;
        if (!neuerBrutto && pdf == null) {
            return anzeige.dto(abrechnung);
        }

        fassungen.sichere(abrechnung, bearbeiter);
        if (neuerBrutto) {
            abrechnung.setBruttolohn(brutto);
            abrechnung.setNettolohn(null);
        }
        String neueDatei = null;
        if (pdf != null) {
            neueDatei = dateiablage.speichereBisZumRollback(pdf.inhalt());
            abrechnung.setGespeicherterDateiname(neueDatei);
            abrechnung.setOriginalDateiname(pdf.anzeigeName());
        }
        try {
            return anzeige.dto(lohnabrechnungRepository.save(abrechnung));
        } catch (RuntimeException e) {
            dateiablage.loesche(neueDatei);
            throw e;
        }
    }
}
