package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Belegfreie Buchung am PC über {@code POST /api/buchhaltung/umbuchungen} für Bank und Kreditkarte (z. B. Kasse →
 * Bank). Kassenbewegungen laufen über {@code KassenbuchungService}. Die Buchung ist sofort geprüft, als Umbuchung
 * markiert und hat keine Datei.
 */
@Service
@RequiredArgsConstructor
public class BelegUmbuchung {

    private final BelegRepository belegRepository;
    private final SachkontoRepository sachkontoRepository;
    private final KasseSaldoService kasseSaldoService;
    private final BelegAuditService auditService;
    private final KassenbuchSchreibschutz schreibschutz;

    /**
     * @throws IllegalArgumentException bei fehlenden oder ungültigen Eingaben (400); UNZUGEORDNET und
     *                                  SONSTIGER_BELEG sind keine Umbuchung
     */
    @Transactional
    public Beleg anlegen(BelegDto.UmbuchungCreateRequest req, Mitarbeiter ersteller) {
        BelegKategorie kategorie = pruefe(req);
        // Erst die Eingaben, dann die Buchhaltungsregel: Ein Tippfehler soll den passenden Hinweis bekommen und
        // nicht „Monat abgeschlossen“. In einen abgeschlossenen Monat darf nichts mehr hinein.
        schreibschutz.assertMonatOffen(req.getBelegDatum());

        Beleg beleg = new Beleg();
        beleg.setStatus(BelegStatus.VALIDIERT);
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE); // direkt erfasst, keine KI nötig
        beleg.setBelegKategorie(kategorie);
        beleg.setIstUmbuchung(true);
        beleg.setBelegDatum(req.getBelegDatum());
        beleg.setBetragBrutto(req.getBetragBrutto());
        beleg.setBeschreibung(req.getBeschreibung());
        beleg.setZahlungsart(req.getZahlungsart());
        beleg.setNotiz(req.getNotiz());
        beleg.setUploadDatum(LocalDateTime.now());
        beleg.setUploadedBy(ersteller);
        beleg.setValidiertAm(LocalDateTime.now());
        beleg.setValidiertVon(ersteller);
        if (req.getSachkontoId() != null) {
            sachkontoRepository.findById(req.getSachkontoId()).ifPresent(beleg::setSachkonto);
        }

        // Sofort geprüft, also darf sie die Kasse nicht unter den Mindestbestand drücken. Neu = kein alter Beitrag.
        if (kategorie.istKassenBewegung()) {
            BigDecimal projiziert = kasseSaldoService.projiziereSaldo(null, null, kategorie, req.getBetragBrutto());
            kasseSaldoService.assertSaldoMindestensMindestbestand(projiziert);
        }

        Beleg gespeichert = belegRepository.save(beleg);
        auditService.protokolliereErfassung(gespeichert, ersteller, null);
        return gespeichert;
    }

    private static BelegKategorie pruefe(BelegDto.UmbuchungCreateRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Anfrage fehlt");
        }
        if (req.getBelegKategorie() == null || req.getBelegKategorie().isBlank()) {
            throw new IllegalArgumentException("Kategorie fehlt");
        }
        BelegKategorie kategorie;
        try {
            kategorie = BelegKategorie.valueOf(req.getBelegKategorie());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Ungueltige Kategorie");
        }
        // Sonst Geisterbuchungen ohne Wirkung im Kassenbuch und in der Auswertung.
        if (kategorie == BelegKategorie.UNZUGEORDNET || kategorie == BelegKategorie.SONSTIGER_BELEG) {
            throw new IllegalArgumentException(
                    "Umbuchungen muessen einer Kassen-, Bank- oder Privat-Kategorie zugeordnet sein");
        }
        if (req.getBetragBrutto() == null || req.getBetragBrutto().signum() <= 0) {
            throw new IllegalArgumentException("Betrag fehlt oder ist nicht positiv");
        }
        if (req.getBelegDatum() == null) {
            throw new IllegalArgumentException("Datum fehlt");
        }
        if (req.getBeschreibung() != null && req.getBeschreibung().length() > 500) {
            throw new IllegalArgumentException("Beschreibung zu lang (max. 500 Zeichen)");
        }
        if (req.getNotiz() != null && req.getNotiz().length() > 1000) {
            throw new IllegalArgumentException("Notiz zu lang (max. 1000 Zeichen)");
        }
        return kategorie;
    }
}
