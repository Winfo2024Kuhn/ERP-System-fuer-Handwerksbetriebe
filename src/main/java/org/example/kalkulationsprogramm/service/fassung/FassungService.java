package org.example.kalkulationsprogramm.service.fassung;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Hält fest, ob eine Auftragsbestätigung eine ältere mit anderer Nummer ersetzt. „Ja“ hängt beide in dieselbe
 * Bestellung, danach zählt nur noch die neue ({@link Fassungen}). „Nein“ wird gemerkt, damit niemand noch einmal
 * gefragt wird.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FassungService {

    private final LieferantDokumentRepository dokumente;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final LieferantDokumentErsetzungRepository ersetzungen;
    private final LieferantDokumentVerknuepfungSperreRepository sperren;

    /** @throws ResponseStatusException 404, wenn ein Beleg fehlt; 409, wenn die alte AB schon anders ersetzt ist */
    @Transactional
    public void entscheide(Long neuId, Long altId, ErsetzungsEntscheidung entscheidung, Long benutzerId) {
        if (neuId.equals(altId)) {
            throw new UngueltigeEingabeException("Bitte zwei verschiedene Auftragsbestätigungen wählen.");
        }
        // Zwei Klicks gleichzeitig: Der zweite wartet und sieht dann die Antwort des ersten.
        geschaeftsdaten.sperreZumBereinigen(List.of(neuId, altId));
        LieferantDokument neu = lade(neuId);
        LieferantDokument alt = lade(altId);
        pruefe(neu, alt);
        if (entscheidung == ErsetzungsEntscheidung.NEUE_VERSION) {
            ersetze(neu, alt, benutzerId);
        } else {
            beideGelten(neu, alt, benutzerId);
        }
        // Nur IDs, keine Nummern oder Beträge
        log.info("[Fassung] Dokument {} zu {}: {} (Benutzer {})", neuId, altId, entscheidung, benutzerId);
    }

    private LieferantDokument lade(Long id) {
        return dokumente.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Den Beleg gibt es nicht mehr."));
    }

    private static void pruefe(LieferantDokument neu, LieferantDokument alt) {
        if (neu.getTyp() != LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG
                || alt.getTyp() != LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG) {
            throw new UngueltigeEingabeException("Das geht nur mit zwei Auftragsbestätigungen.");
        }
        if (neu.getLieferant() == null || alt.getLieferant() == null
                || !Objects.equals(neu.getLieferant().getId(), alt.getLieferant().getId())) {
            throw new UngueltigeEingabeException("Die beiden Auftragsbestätigungen sind von verschiedenen Lieferanten.");
        }
    }

    private void ersetze(LieferantDokument neu, LieferantDokument alt, Long benutzerId) {
        Optional<LieferantDokumentErsetzung> bisher = ersetzungen.findByAltDokumentIdAndEntscheidung(alt.getId(),
                ErsetzungsEntscheidung.NEUE_VERSION);
        if (bisher.isPresent()) {
            if (bisher.get().getNeuDokumentId().equals(neu.getId())) {
                return;
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Diese Auftragsbestätigung ist schon durch eine andere ersetzt. Mach das zuerst rückgängig.");
        }
        if (neuere(neu).contains(alt.getId())) {
            throw new UngueltigeEingabeException(
                    "Das geht nicht: Die ältere ist selbst schon eine neuere Version der anderen.");
        }
        sperren.loeschePaar(neu.getId(), alt.getId());
        boolean angelegt = neu.getVerknuepfteDokumente().add(alt);
        alt.getVerknuepftVon().add(neu);
        dokumente.save(neu);
        merke(neu, alt, ErsetzungsEntscheidung.NEUE_VERSION, benutzerId, angelegt);
    }

    private void beideGelten(LieferantDokument neu, LieferantDokument alt, Long benutzerId) {
        ersetzungen.findByNeuDokumentIdAndAltDokumentId(neu.getId(), alt.getId())
                .filter(e -> e.getEntscheidung() == ErsetzungsEntscheidung.NEUE_VERSION)
                .ifPresent(e -> loeseVerknuepfung(e, neu, alt));
        merke(neu, alt, ErsetzungsEntscheidung.BEIDE_GELTEN, benutzerId, false);
    }

    /** Ein Paar hat nur eine Antwort; eine neue überschreibt die alte. */
    private void merke(LieferantDokument neu, LieferantDokument alt, ErsetzungsEntscheidung entscheidung,
            Long benutzerId, boolean verknuepfungAngelegt) {
        LieferantDokumentErsetzung antwort = new LieferantDokumentErsetzung(neu.getId(), alt.getId(), entscheidung,
                benutzerId, verknuepfungAngelegt);
        ersetzungen.findByNeuDokumentIdAndAltDokumentId(neu.getId(), alt.getId())
                .ifPresent(e -> antwort.setId(e.getId()));
        ersetzungen.save(antwort);
    }

    /**
     * „Rückgängig“: Beide gelten wieder. Eine Verknüpfung, die es vor dem Bestätigen schon gab, bleibt.
     *
     * @throws ResponseStatusException 404 ohne bestätigte Ersetzung
     */
    @Transactional
    public void macheRueckgaengig(Long altId, Long benutzerId) {
        // Wie in entscheide: Ein zweiter Klick wartet hier und findet danach keine Ersetzung mehr.
        geschaeftsdaten.sperreZumBereinigen(List.of(bestaetigte(altId).getNeuDokumentId(), altId));
        LieferantDokumentErsetzung ersetzung = bestaetigte(altId);
        loeseVerknuepfung(ersetzung, lade(ersetzung.getNeuDokumentId()), lade(altId));
        ersetzungen.delete(ersetzung);
        log.info("[Fassung] Ersetzung von Dokument {} rückgängig gemacht (Benutzer {})", altId, benutzerId);
    }

    private LieferantDokumentErsetzung bestaetigte(Long altId) {
        return ersetzungen.findByAltDokumentIdAndEntscheidung(altId, ErsetzungsEntscheidung.NEUE_VERSION)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Diese Auftragsbestätigung ist nicht ersetzt."));
    }

    private void loeseVerknuepfung(LieferantDokumentErsetzung ersetzung, LieferantDokument neu, LieferantDokument alt) {
        if (ersetzung.isVerknuepfungAngelegt()) {
            neu.getVerknuepfteDokumente().remove(alt);
            alt.getVerknuepftVon().remove(neu);
            dokumente.save(neu);
        }
    }

    /** Alle Auftragsbestätigungen, die den Beleg direkt oder über weitere Versionen schon ersetzen. */
    static Set<Long> neuere(LieferantDokument ab) {
        Set<Long> ids = new HashSet<>();
        Deque<LieferantDokument> offen = new ArrayDeque<>(List.of(ab));
        while (!offen.isEmpty()) {
            offen.poll().getVerknuepftVon().stream()
                    .filter(d -> d.getTyp() == LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG && ids.add(d.getId()))
                    .forEach(offen::add);
        }
        return ids;
    }
}
