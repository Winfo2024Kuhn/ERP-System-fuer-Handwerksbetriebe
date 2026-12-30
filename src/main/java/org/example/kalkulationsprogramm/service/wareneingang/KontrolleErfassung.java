package org.example.kalkulationsprogramm.service.wareneingang;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Eingabe;
import org.example.kalkulationsprogramm.dto.WareneingangDto.KontrolleErgebnis;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangKonflikt.Code;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Speichert eine Kontrolle samt Kopie der Positionen und, bei Mängeln, der Reklamation in einer Transaktion. Der
 * Lieferschein ist dabei gesperrt: Von zwei gleichzeitigen Kontrollen gewinnt eine, die andere bekommt 409.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KontrolleErfassung {

    private static final String SCHON_KONTROLLIERT = "Diese Lieferung wurde schon kontrolliert.";

    private final WareneingangZugriff zugriff;
    private final WareneingangKontrolleRepository kontrollen;
    private final LieferungRepository lieferungen;
    private final MitarbeiterRepository mitarbeiter;
    private final LieferungsPositionen positionen;
    private final MangelReklamation reklamation;
    private final TransactionTemplate transaktion;

    public KontrolleErgebnis speichere(Long mitarbeiterId, Long lieferungId, Eingabe eingabe) {
        transaktion.executeWithoutResult(s -> zugriff.pruefeRecht(mitarbeiterId));
        KontrollPositionen.pruefe(eingabe);
        String vorgang = eingabe.vorgangId().toString();
        // Vor der Einstellung: Wer schon gespeichert hat, bekommt seine Antwort auch nach dem Ausschalten.
        Optional<KontrolleErgebnis> schonGespeichert =
                transaktion.execute(s -> wiederholt(mitarbeiterId, lieferungId, vorgang));
        if (schonGespeichert.isPresent()) {
            return schonGespeichert.get();
        }
        zugriff.pruefeEingeschaltet();
        positionen.stelleBereit(lieferungId);
        try {
            return transaktion.execute(s -> erfasse(mitarbeiterId, lieferungId, vorgang, eingabe));
        } catch (DataIntegrityViolationException e) {
            return transaktion.execute(s -> nachAblehnung(mitarbeiterId, lieferungId, vorgang, e));
        }
    }

    /** Die Sperre hält sonst alles ab; das hier ist das letzte Netz der Datenbank. Andere Fehler bleiben Fehler. */
    private KontrolleErgebnis nachAblehnung(Long mitarbeiterId, Long lieferungId, String vorgang,
                                            DataIntegrityViolationException fehler) {
        return wiederholt(mitarbeiterId, lieferungId, vorgang).orElseThrow(
                () -> kontrollen.existsByLieferscheinId(lieferungId) ? schonKontrolliert() : fehler);
    }

    private KontrolleErgebnis erfasse(Long mitarbeiterId, Long lieferungId, String vorgang, Eingabe eingabe) {
        LieferantDokument lieferschein = lieferungen.sperre(lieferungId).orElseThrow(WareneingangZugriff::nichtGefunden);
        Optional<KontrolleErgebnis> inzwischen = wiederholt(mitarbeiterId, lieferungId, vorgang);
        if (inzwischen.isPresent()) {
            return inzwischen.get();
        }
        if (kontrollen.existsByLieferscheinId(lieferungId)) {
            throw schonKontrolliert();
        }
        List<Position> aktuell = positionen.vergleiche(lieferungId).positionen();
        KontrollPositionen.pruefeStand(eingabe.stand(), aktuell);
        List<WareneingangPosition> zeilen = KontrollPositionen.aus(aktuell, eingabe.positionen());

        WareneingangKontrolle kontrolle = new WareneingangKontrolle();
        kontrolle.setLieferschein(lieferschein);
        kontrolle.setMitarbeiter(mitarbeiter.findById(mitarbeiterId).orElseThrow(WareneingangZugriff::nichtGefunden));
        kontrolle.setVorgangId(vorgang);
        // Ohne Bruchteile: Die Antwort ist beim Wiederholen genau dieselbe.
        kontrolle.setKontrolliertAm(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        zeilen.forEach(kontrolle::nimmAuf);
        List<WareneingangPosition> maengel = zeilen.stream().filter(p -> p.getMangel() != null).toList();
        kontrolle.setErgebnis(maengel.isEmpty() ? WareneingangErgebnis.PASST : WareneingangErgebnis.MANGEL);
        if (!maengel.isEmpty()) {
            reklamation.legeAn(kontrolle, maengel, kontrolle.getMitarbeiter());
        }
        kontrollen.saveAndFlush(kontrolle);
        log.info("Lieferung {} kontrolliert: Kontrolle {}, Reklamation {}", lieferungId, kontrolle.getId(),
                kontrolle.getReklamation() == null ? null : kontrolle.getReklamation().getId());
        return KontrolleAntwort.ergebnis(kontrolle);
    }

    /** Das Netz war nach dem Speichern weg und das Handy schickt dasselbe noch einmal. */
    private Optional<KontrolleErgebnis> wiederholt(Long mitarbeiterId, Long lieferungId, String vorgang) {
        return kontrollen.findeVorgang(mitarbeiterId, vorgang).map(kontrolle -> {
            // Beim Zusammenführen von Doppeln zieht die Kontrolle um, dann gibt es die alte Lieferung nicht mehr.
            if (!kontrolle.getLieferschein().getId().equals(lieferungId)
                    && lieferungen.findeLieferung(lieferungId).isPresent()) {
                throw new WareneingangKonflikt(Code.ANDERE_LIEFERUNG,
                        "Diese Angaben gehören zu einer anderen Lieferung. Bitte öffne die Lieferung neu.");
            }
            return KontrolleAntwort.ergebnis(kontrolle);
        });
    }

    private static WareneingangKonflikt schonKontrolliert() {
        return new WareneingangKonflikt(Code.SCHON_KONTROLLIERT, SCHON_KONTROLLIERT);
    }
}
