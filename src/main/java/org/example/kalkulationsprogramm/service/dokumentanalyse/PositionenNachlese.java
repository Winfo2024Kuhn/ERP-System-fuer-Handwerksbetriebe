package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.PositionenNichtLesbarException;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** Liest die Positionen eines schon gespeicherten Belegs nachträglich per KI, je Beleg nur ein Lauf zur Zeit. */
@Service
@RequiredArgsConstructor
public class PositionenNachlese {

    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    private final LieferantDokumentPositionService positionService;
    private final LieferantDokumentPositionLeser positionLeser;
    private final TransactionTemplate transactionTemplate;
    private final LieferantDokumentDateiService dokumentDateiService;
    private final AnalyseDateiZugriff dateiZugriff;
    private final DokumentKiAufruf kiAufruf;
    private final ObjectMapper objectMapper;
    private final AngabenSperre angabenSperre;

    /** Dokumente, deren Positionen gerade nachgelesen werden – je Dokument nur ein Lauf. */
    private final Set<Long> positionenInArbeit = ConcurrentHashMap.newKeySet();

    /**
     * Liest die Positionen eines Dokuments nachträglich per KI – für ältere
     * Dokumente oder wenn die Analyse sie nicht vollständig liefern konnte.
     * Kopfdaten (Nummer, Beträge, Typ) bleiben unverändert.
     *
     * <p>Die KI-Aufrufe laufen bewusst <b>außerhalb</b> einer Transaktion: Sie
     * können bei langen Belegen Minuten dauern und hielten sonst so lange eine
     * Datenbankverbindung. Nur das Laden der Datei und das Speichern sind kurze
     * Transaktionen.
     *
     * @return Anzahl gespeicherter Positionen
     * @throws NoSuchElementException wenn das Dokument fehlt
     * @throws IllegalArgumentException wenn das Dokument keine Positionen haben kann
     * @throws PositionenNichtLesbarException wenn Datei oder KI-Antwort nicht verfügbar
     *                                  sind, schon ein Lauf für das Dokument läuft oder
     *                                  jemand es zu lange gerade speichert
     */
    public int positionenNachlesen(Long dokumentId) {
        if (!positionenInArbeit.add(dokumentId)) {
            throw new PositionenNichtLesbarException("Die Positionen werden gerade schon ausgelesen");
        }
        try {
            NachleseVorlage vorlage = transactionTemplate.execute(status -> ladeNachleseVorlage(dokumentId));
            List<AusgelesenePosition> positionen =
                    positionLeser.lese(vorlage.bytes(), vorlage.mimeType(), kiAufruf::rufNurPositionen);
            if (positionen == null) {
                throw new PositionenNichtLesbarException("Die KI konnte die Positionen nicht vollständig lesen");
            }
            Integer anzahl = transactionTemplate.execute(status -> speichereNachgelesenePositionen(dokumentId, positionen));
            return anzahl != null ? anzahl : 0;
        } finally {
            positionenInArbeit.remove(dokumentId);
        }
    }

    private record NachleseVorlage(byte[] bytes, String mimeType) {
    }

    private NachleseVorlage ladeNachleseVorlage(Long dokumentId) {
        LieferantDokument dokument = dokumentRepository.findById(dokumentId)
                .orElseThrow(() -> new NoSuchElementException("Dokument nicht gefunden"));
        pruefeNachlesbar(dokument);
        Path dateiPfad = dokumentDateiService.findeDatei(dokument).orElse(null);
        if (dateiPfad == null) {
            throw new PositionenNichtLesbarException("Datei zum Dokument nicht gefunden");
        }
        try {
            return new NachleseVorlage(Files.readAllBytes(dateiZugriff.validiereAnalyseDateiPfad(dateiPfad, false)),
                    AnalyseDateiZugriff.mimeTyp(dokument.getEffektiverDateiname()));
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            // Keine Details nach außen: IO-Fehler nennen den Serverpfad.
            throw new PositionenNichtLesbarException("Datei zum Dokument nicht lesbar");
        }
    }

    private int speichereNachgelesenePositionen(Long dokumentId, List<AusgelesenePosition> positionen) {
        LieferantDokument dokument = dokumentRepository.findById(dokumentId)
                .orElseThrow(() -> new NoSuchElementException("Dokument nicht gefunden"));
        try {
            angabenSperre.sperreUndLadeNeu(dokument); // sonst überschriebe der Lauf, was gerade jemand von Hand speichert
        } catch (PessimisticLockingFailureException e) {
            throw new PositionenNichtLesbarException(
                    "Das Dokument wird gerade gespeichert. Bitte versuch es gleich noch einmal.");
        }
        pruefeNachlesbar(dokument); // könnte sich während des KI-Laufs geändert haben
        LieferantGeschaeftsdokument gd = dokument.getGeschaeftsdaten();
        String mitPositionen = LieferantDokumentPositionService.mitPositionen(gd.getAiRawJson(), positionen,
                objectMapper);
        if (mitPositionen != null) {
            gd.setAiRawJson(mitPositionen);
            lieferantGeschaeftsdokumentRepository.save(gd);
        }
        return positionService.ersetzePositionen(gd, dokument.getTyp(), positionen);
    }

    private static void pruefeNachlesbar(LieferantDokument dokument) {
        if (dokument.getGeschaeftsdaten() == null) {
            throw new IllegalArgumentException("Dokument ist noch nicht analysiert");
        }
        if (!LieferantDokumentPositionService.hatPositionen(dokument.getTyp())) {
            throw new IllegalArgumentException("Für diesen Dokumenttyp werden keine Positionen ausgelesen");
        }
    }
}
