package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.repository.LohnabrechnungKeinLohnRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungEingaben.LohnPdf;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Lohn von Hand nachtragen, wenn die Abrechnung vom Steuerberater fehlt oder ohne Bruttolohn kam.
 *
 * <ul>
 *   <li>Keine Abrechnung im Monat: neue Abrechnung mit Status {@link LohnabrechnungStatus#VON_HAND},
 *       ohne Steuerberater und E-Mail, PDF freiwillig.</li>
 *   <li>Abrechnung ohne Bruttolohn (z. B. KI hat ihn nicht gelesen): Bruttolohn wird ergänzt, eine
 *       PDF nur abgelegt, wenn noch keine da ist. Status und Herkunft bleiben.</li>
 *   <li>Abrechnung mit Bruttolohn: 409, nichts wird überschrieben. Bei alten Dubletten im Monat
 *       reicht eine mit Bruttolohn; sonst wird die jüngste ergänzt.</li>
 * </ul>
 * Bruttolohn und PDF prüft {@link LohnabrechnungEingaben} (gleiche Regeln wie beim Bearbeiten). Mit
 * Seitenangabe (z. B. {@code "3-4"} aus einer Sammel-PDF) werden nur diese Seiten abgelegt; hat die PDF
 * mehr als eine Seite, ist die Seitenangabe Pflicht. Scheitert das
 * Speichern oder wird die Transaktion zurückgerollt, wird eine gerade abgelegte PDF wieder gelöscht.
 * Eine Abrechnung mit Bruttolohn korrigiert {@link LohnabrechnungBearbeiten}.
 * Ein Vermerk „Kein Lohn in diesem Monat“ für denselben Monat wird entfernt.
 */
@Service
@RequiredArgsConstructor
public class LohnabrechnungNachtrag {

    static final String MITARBEITER_FEHLT = "Mitarbeiter nicht gefunden.";

    private final MitarbeiterRepository mitarbeiterRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnabrechnungKeinLohnRepository keinLohnRepository;
    private final LohnabrechnungDateiablage dateiablage;
    private final LohnabrechnungAnzeige anzeige;
    private final Clock clock;

    /** Ergebnis von {@link #trageEin}: die gespeicherte Abrechnung und, falls neu abgelegt, ihre Datei. */
    public record Eingetragen(Lohnabrechnung abrechnung, String neueDatei) {
    }

    @Transactional
    public LohnabrechnungDto nachtragen(Long mitarbeiterId, Integer jahr, Integer monat, BigDecimal bruttolohn,
            MultipartFile datei, String seiten) {
        LohnMonatEingabe.pruefe(mitarbeiterId, jahr, monat);
        BigDecimal brutto = LohnabrechnungEingaben.gueltigerBrutto(bruttolohn);
        LohnMonatEingabe.nichtInDerZukunft(jahr, monat, clock);
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                .filter(LohnabrechnungNachtrag::kannLohnHaben)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, MITARBEITER_FEHLT));
        LohnPdf pdf = LohnabrechnungEingaben.pdfFuerPerson(datei, seiten, LohnMonatEingabe.personName(mitarbeiter));
        return anzeige.dto(trageEin(mitarbeiter, jahr, monat, brutto, pdf).abrechnung());
    }

    /**
     * Lohn bekommen nur Menschen ({@link MitarbeiterArt#MENSCH}), auch ausgeschiedene; System-Mitarbeiter
     * (z. B. Maschinen) nie. Gilt für Nachtragen und Sammel-Ablage; sonst 404 {@value #MITARBEITER_FEHLT}.
     */
    static boolean kannLohnHaben(Mitarbeiter mitarbeiter) {
        return mitarbeiter.getArt() == MitarbeiterArt.MENSCH;
    }

    /**
     * Trägt den geprüften Lohn eines Monats ein – gemeinsam für Nachtragen und Sammel-Ablage
     * ({@link LohnSammelAblage}). Läuft in der Transaktion des Aufrufers.
     *
     * @param brutto schon geprüft ({@link LohnabrechnungEingaben#gueltigerBrutto})
     * @param pdf    schon geprüft und zugeschnitten, oder {@code null}
     * @throws ResponseStatusException 409, wenn es im Monat schon eine Abrechnung mit Bruttolohn gibt
     */
    public Eingetragen trageEin(Mitarbeiter mitarbeiter, int jahr, int monat, BigDecimal brutto, LohnPdf pdf) {
        // Alte Daten können mehrere Abrechnungen im Monat haben (kein eindeutiger Index).
        List<Lohnabrechnung> vorhandene = lohnabrechnungRepository
                .findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(mitarbeiter.getId(), jahr, monat);
        if (vorhandene.stream().anyMatch(l -> l.getBruttolohn() != null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Für " + LohnMonatEingabe.personName(mitarbeiter)
                    + " gibt es im " + LohnMonatEingabe.monatJahr(jahr, monat) + " schon eine Lohnabrechnung.");
        }
        Lohnabrechnung abrechnung = vorhandene.isEmpty() ? neu(mitarbeiter, jahr, monat) : vorhandene.get(0);
        abrechnung.setBruttolohn(brutto);
        String abgelegt = null;
        boolean hatSchonPdf = abrechnung.getGespeicherterDateiname() != null
                && !abrechnung.getGespeicherterDateiname().isBlank();
        if (pdf != null && !hatSchonPdf) {
            abgelegt = dateiablage.speichereBisZumRollback(pdf.inhalt());
            abrechnung.setGespeicherterDateiname(abgelegt);
            abrechnung.setOriginalDateiname(pdf.anzeigeName());
        }
        try {
            Lohnabrechnung gespeichert = lohnabrechnungRepository.save(abrechnung);
            keinLohnRepository.deleteByMitarbeiterIdAndJahrAndMonat(mitarbeiter.getId(), jahr, monat);
            return new Eingetragen(gespeichert, abgelegt);
        } catch (RuntimeException e) {
            dateiablage.loesche(abgelegt);
            throw e;
        }
    }

    private Lohnabrechnung neu(Mitarbeiter mitarbeiter, int jahr, int monat) {
        Lohnabrechnung l = new Lohnabrechnung();
        l.setMitarbeiter(mitarbeiter);
        l.setJahr(jahr);
        l.setMonat(monat);
        l.setStatus(LohnabrechnungStatus.VON_HAND);
        l.setImportDatum(LocalDateTime.now(clock));
        return l;
    }
}
