package org.example.kalkulationsprogramm.service.lohn;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LohnabrechnungKeinLohnRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
 * Bruttolohn: größer 0, höchstens 1.000.000, höchstens zwei Nachkommastellen. Scheitert das Speichern
 * oder wird die Transaktion zurückgerollt, wird eine gerade abgelegte PDF wieder gelöscht.
 * Ein Vermerk „Kein Lohn in diesem Monat“ für denselben Monat wird entfernt.
 */
@Service
@RequiredArgsConstructor
public class LohnabrechnungNachtrag {

    static final long MAX_DATEIGROESSE = 10L * 1024 * 1024;
    static final BigDecimal MAX_BRUTTO = new BigDecimal("1000000");

    private final MitarbeiterRepository mitarbeiterRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final LohnabrechnungKeinLohnRepository keinLohnRepository;
    private final LohnabrechnungDateiablage dateiablage;
    private final Clock clock;

    @Transactional
    public LohnabrechnungDto nachtragen(Long mitarbeiterId, Integer jahr, Integer monat, BigDecimal bruttolohn,
            MultipartFile datei) {
        LohnMonatEingabe.pruefe(mitarbeiterId, jahr, monat);
        BigDecimal brutto = gueltigerBrutto(bruttolohn);
        LohnMonatEingabe.nichtInDerZukunft(jahr, monat, clock);
        byte[] pdf = pdfAus(datei);
        Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden."));

        // Alte Daten können mehrere Abrechnungen im Monat haben (kein eindeutiger Index).
        List<Lohnabrechnung> vorhandene = lohnabrechnungRepository
                .findByMitarbeiterIdAndJahrAndMonatOrderByIdDesc(mitarbeiterId, jahr, monat);
        if (vorhandene.stream().anyMatch(l -> l.getBruttolohn() != null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Für " + name(mitarbeiter) + " gibt es im "
                    + LohnMonatEingabe.monatJahr(jahr, monat) + " schon eine Lohnabrechnung.");
        }
        Lohnabrechnung abrechnung = vorhandene.isEmpty() ? neu(mitarbeiter, jahr, monat) : vorhandene.get(0);
        abrechnung.setBruttolohn(brutto);
        String abgelegt = null;
        boolean hatSchonPdf = abrechnung.getGespeicherterDateiname() != null
                && !abrechnung.getGespeicherterDateiname().isBlank();
        if (pdf != null && !hatSchonPdf) {
            abgelegt = legeAb(pdf);
            abrechnung.setGespeicherterDateiname(abgelegt);
            abrechnung.setOriginalDateiname(LohnabrechnungDateiablage.bereinigterName(datei.getOriginalFilename()));
        }
        try {
            Lohnabrechnung gespeichert = lohnabrechnungRepository.save(abrechnung);
            keinLohnRepository.deleteByMitarbeiterIdAndJahrAndMonat(mitarbeiterId, jahr, monat);
            return LohnabrechnungDto.aus(gespeichert);
        } catch (RuntimeException e) {
            dateiablage.loesche(abgelegt);
            throw e;
        }
    }

    /**
     * Legt die PDF ab und sorgt dafür, dass sie bei einem Rollback wieder verschwindet – eine
     * Lohnabrechnung ist Personendatei und darf nicht unauffindbar im Ordner liegen bleiben.
     */
    private String legeAb(byte[] pdf) {
        String name = dateiablage.speichereOderWirf(pdf);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        dateiablage.loesche(name);
                    }
                }
            });
        }
        return name;
    }

    /** Größer 0, höchstens 1.000.000 und höchstens zwei Nachkommastellen (Spalte numeric(10,2)). */
    private static BigDecimal gueltigerBrutto(BigDecimal bruttolohn) {
        if (bruttolohn == null || bruttolohn.signum() <= 0) {
            throw new UngueltigeEingabeException("Bitte einen Bruttolohn größer als 0 eintragen.");
        }
        if (bruttolohn.stripTrailingZeros().scale() > 2) {
            throw new UngueltigeEingabeException("Bitte den Bruttolohn mit höchstens zwei Nachkommastellen eintragen.");
        }
        if (bruttolohn.compareTo(MAX_BRUTTO) > 0) {
            throw new UngueltigeEingabeException("Der Bruttolohn ist zu hoch. Bitte den Betrag prüfen.");
        }
        return bruttolohn.setScale(2, RoundingMode.UNNECESSARY);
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

    /** Inhalt der hochgeladenen PDF oder {@code null} ohne Datei. */
    private static byte[] pdfAus(MultipartFile datei) {
        if (datei == null || datei.isEmpty()) {
            return null;
        }
        if (datei.getSize() > MAX_DATEIGROESSE) {
            throw new UngueltigeEingabeException("Die Datei ist zu groß (höchstens 10 MB).");
        }
        byte[] inhalt;
        try {
            inhalt = datei.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Hochgeladene Datei nicht lesbar", e);
        }
        if (!LohnabrechnungDateiablage.istPdf(inhalt)) {
            throw new UngueltigeEingabeException("Bitte eine PDF-Datei auswählen.");
        }
        return inhalt;
    }

    private static String name(Mitarbeiter m) {
        String vorname = m.getVorname() == null ? "" : m.getVorname().trim();
        String nachname = m.getNachname() == null ? "" : m.getNachname().trim();
        return (vorname + " " + nachname).trim();
    }
}
