package org.example.kalkulationsprogramm.service.wareneingang;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.KlaerungErgebnis;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangVerlaufArt;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.KlaerungEingabe;
import org.example.kalkulationsprogramm.repository.LieferungStandRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Das Büro klärt den Mangel einer Lieferung. Damit ist auch die Reklamation abgeschlossen. */
@Slf4j
@Service
@RequiredArgsConstructor
public class MangelKlaerung {

    private final KontrolleSperre sperre;
    private final LieferungStandRepository lieferungen;
    private final MitarbeiterRepository mitarbeiter;
    private final WareneingangVerlaufBuch verlauf;

    /** @param mitarbeiterId steht im Verlauf; der Aufrufer hat das Recht geprüft */
    @Transactional
    public void klaere(Long lieferungId, Long mitarbeiterId, KlaerungEingabe eingabe) {
        if (eingabe == null || eingabe.version() == null) {
            throw WareneingangZugriff.ungueltig("Die Angaben sind unvollständig. Bitte öffne die Lieferung neu.");
        }
        KlaerungErgebnis wie = Arrays.stream(KlaerungErgebnis.values())
                .filter(e -> e.name().equals(eingabe.ergebnis())).findFirst()
                .orElseThrow(() -> WareneingangZugriff.ungueltig("Bitte wähle, wie der Mangel geklärt wurde."));
        KontrollPositionen.pruefeLaenge(eingabe.bemerkung(), KontrollPositionen.MAX_TEXT, "Die Bemerkung");
        WareneingangKontrolle kontrolle = sperre.hole(lieferungId, eingabe.version())
                .orElseThrow(() -> lieferungen.finde(lieferungId).isPresent() ? nichtsOffen()
                        : WareneingangZugriff.nichtGefunden());
        if (!kontrolle.hatOffeneReklamation()) {
            throw nichtsOffen();
        }
        Mitarbeiter von = mitarbeiter.findById(mitarbeiterId).orElseThrow(WareneingangZugriff::nichtGefunden);
        String bemerkung = KontrollPositionen.leer(eingabe.bemerkung()) ? null : eingabe.bemerkung().strip();
        kontrolle.getReklamation().setStatus(ReklamationStatus.ABGESCHLOSSEN);
        kontrolle.klaere(wie, LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS), von, bemerkung);
        verlauf.schreibe(kontrolle, von, WareneingangVerlaufArt.GEKLAERT,
                "Mangel geklärt (" + WareneingangVerlaufBuch.reklamation(kontrolle.getReklamation()) + "): "
                        + wie.text() + "." + (bemerkung == null ? "" : " " + bemerkung));
        log.info("Lieferung {}: Mangel geklärt, Reklamation {}", lieferungId, kontrolle.getReklamation().getId());
    }

    private static RuntimeException nichtsOffen() {
        return KontrolleSperre.konflikt("Diese Lieferung hat keine offene Reklamation mehr.");
    }
}
