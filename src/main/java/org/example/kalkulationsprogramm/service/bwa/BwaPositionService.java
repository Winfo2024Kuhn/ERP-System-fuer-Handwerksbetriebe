package org.example.kalkulationsprogramm.service.bwa;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.BwaPositionDto;
import org.example.kalkulationsprogramm.dto.BwaPositionRequest;
import org.example.kalkulationsprogramm.repository.BwaPositionRepository;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Kostenzeilen einer BWA von Hand anlegen, ändern und löschen. Angelegte Zeilen haben die Quelle
 * {@link BwaLeseQuelle#HAND}; jede Änderung setzt {@code manuellGeaendert}, damit „Neu lesen“ die
 * Zeile stehen lässt. Eine gelöschte gelesene Zeile kommt beim nächsten „Neu lesen“ wieder.
 */
@Service
@RequiredArgsConstructor
public class BwaPositionService {

    private static final BigDecimal GRENZE = new BigDecimal("10000000");
    private static final int MAX_BEZEICHNUNG = 200;
    private static final int MAX_KONTO = 10;

    private final BwaUploadRepository uploads;
    private final BwaPositionRepository positionen;

    @Transactional
    public BwaPositionDto anlegen(Long bwaId, BwaPositionRequest req) {
        BwaUpload bwa = uploads.findById(bwaId).orElseThrow(BwaPruefung::bwaFehlt);
        BwaPosition p = new BwaPosition();
        p.setBwaUpload(bwa);
        p.setQuelle(BwaLeseQuelle.HAND);
        uebernimm(p, req);
        BwaPosition gespeichert = positionen.save(p);
        bwa.getPositionen().add(gespeichert);
        return BwaMapper.alsDto(gespeichert);
    }

    @Transactional
    public BwaPositionDto aendern(Long bwaId, Long positionId, BwaPositionRequest req) {
        BwaPosition p = positionen.findByIdAndBwaUploadId(positionId, bwaId).orElseThrow(BwaPositionService::fehlt);
        uebernimm(p, req);
        return BwaMapper.alsDto(positionen.save(p));
    }

    @Transactional
    public void loeschen(Long bwaId, Long positionId) {
        BwaPosition p = positionen.findByIdAndBwaUploadId(positionId, bwaId).orElseThrow(BwaPositionService::fehlt);
        p.getBwaUpload().getPositionen().remove(p);
        positionen.delete(p);
    }

    /** Prüft alles, bevor etwas gesetzt wird; setzt dann alle Felder und „von Hand geändert“. */
    private static void uebernimm(BwaPosition p, BwaPositionRequest req) {
        String bezeichnung = req == null || req.bezeichnung() == null ? "" : req.bezeichnung().strip();
        if (bezeichnung.isEmpty()) {
            throw BwaPruefung.ungueltig("Bitte eine Bezeichnung eintragen.");
        }
        if (bezeichnung.length() > MAX_BEZEICHNUNG) {
            throw BwaPruefung.ungueltig("Die Bezeichnung darf höchstens 200 Zeichen lang sein.");
        }
        String konto = req.kontonummer() == null ? "" : req.kontonummer().strip();
        if (konto.length() > MAX_KONTO || !konto.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw BwaPruefung.ungueltig("Die Kontonummer besteht aus höchstens 10 Ziffern.");
        }
        if (req.betragMonat() == null && req.betragKumuliert() == null) {
            throw BwaPruefung.ungueltig("Bitte einen Betrag eintragen.");
        }
        BigDecimal monat = betrag(req.betragMonat());
        BigDecimal kumuliert = betrag(req.betragKumuliert());
        BwaKostengruppe gruppe = BwaKostengruppe.lies(req.kostengruppe());
        if (gruppe == null) {
            throw BwaPruefung.ungueltig("Bitte eine Kostengruppe wählen.");
        }
        p.setKontonummer(konto);
        p.setBezeichnung(bezeichnung);
        p.setBetragMonat(monat);
        p.setBetragKumuliert(kumuliert);
        p.setKostengruppe(gruppe);
        p.setManuellGeaendert(true);
    }

    private static BigDecimal betrag(BigDecimal wert) {
        if (wert == null) {
            return null;
        }
        if (wert.abs().compareTo(GRENZE) > 0) {
            throw BwaPruefung.ungueltig("Der Betrag muss zwischen -10.000.000 und 10.000.000 € liegen.");
        }
        return wert.setScale(2, RoundingMode.HALF_UP);
    }

    private static ResponseStatusException fehlt() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Zeile gibt es nicht.");
    }
}
