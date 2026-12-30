package org.example.kalkulationsprogramm.service.reklamation;

import java.io.IOException;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantBild;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.repository.LieferantBildRepository;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;
import org.example.kalkulationsprogramm.service.MobileObjectAccessService;
import org.example.kalkulationsprogramm.util.NachCommit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Legt Reklamationen und ihre Fotos an, von Hand erfasst oder aus der Wareneingangskontrolle. */
@Service
@RequiredArgsConstructor
public class ReklamationErfassung {

    private final LieferantReklamationRepository reklamationen;
    private final LieferantBildRepository bilder;
    private final LieferantDateiablage dateiablage;

    /**
     * @param lieferschein darf fehlen; der Aufrufer hat geprüft, dass er zum Lieferanten gehört
     * @param von          darf fehlen, wenn niemand bekannt ist
     */
    @Transactional
    public LieferantReklamation legeAn(Lieferanten lieferant, LieferantDokument lieferschein, Mitarbeiter von,
                                       String beschreibung, ReklamationStatus status) {
        LieferantReklamation reklamation = new LieferantReklamation();
        reklamation.setLieferant(lieferant);
        reklamation.setLieferschein(lieferschein);
        reklamation.setErstelltVon(von);
        reklamation.setBeschreibung(beschreibung);
        reklamation.setStatus(status);
        return reklamationen.save(reklamation);
    }

    /**
     * Speichert ein Foto im Bilder-Ordner des Lieferanten. Der Aufrufer hat mit
     * {@link MobileObjectAccessService#istErlaubtesMobilBild} geprüft, dass es ein Foto ist: Eine SVG- oder HTML-Datei
     * würde später im Browser des Büros ausgeführt. Bei einem Rollback verschwindet die Datei wieder.
     *
     * @param reklamation {@code null} = gehört zu keiner Reklamation
     */
    @Transactional
    public LieferantBild speichereFoto(Lieferanten lieferant, LieferantReklamation reklamation, Mitarbeiter von,
                                       MultipartFile datei) throws IOException {
        // Die Endung kommt aus dem geprüften Bildtyp, nicht aus dem Namen des Absenders.
        String endung = MobileObjectAccessService.endungFuerBild(datei.getContentType());
        LieferantDateiablage.GespeicherteDatei gespeichert =
                dateiablage.speichereBild(lieferant.getId(), datei, endung);
        LieferantBild bild = new LieferantBild();
        bild.setLieferant(lieferant);
        bild.setReklamation(reklamation);
        bild.setOriginalDateiname(gespeichert.originalDateiname());
        bild.setGespeicherterDateiname(gespeichert.gespeicherterDateiname());
        bild.setErstelltAm(LocalDateTime.now());
        bild.setHochgeladenVon(von);
        NachCommit.beiRollback(() -> dateiablage.loescheBild(bild));
        return bilder.save(bild);
    }
}
