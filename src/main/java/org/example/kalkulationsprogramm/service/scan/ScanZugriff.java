package org.example.kalkulationsprogramm.service.scan;

import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Wer darf am Handy was scannen, und wem gehört ein Scan? */
@Component
@RequiredArgsConstructor
public class ScanZugriff {

    static final String KEIN_SCANRECHT = "Du darfst keine Dokumente scannen. Wende dich an deinen Administrator.";
    static final String NICHT_GEFUNDEN = "Diesen Scan gibt es nicht mehr.";

    private final LieferantDokumentService dokumentRechte;

    public ScanRechte rechte(Long mitarbeiterId) {
        return ScanRechte.aus(dokumentRechte.getBerechtigungen(mitarbeiterId));
    }

    /** @throws ResponseStatusException 403, wenn der Mitarbeiter gar nichts scannen darf */
    public ScanRechte mitScanrecht(Long mitarbeiterId) {
        ScanRechte rechte = rechte(mitarbeiterId);
        if (!rechte.darfScannen()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_SCANRECHT);
        }
        return rechte;
    }

    /**
     * Am Handy nur eigene Scans, keine vom Büro verworfenen.
     *
     * @throws ResponseStatusException 404; fremd und nicht vorhanden sind nicht unterscheidbar
     */
    static Beleg eigener(Beleg beleg, Long mitarbeiterId) {
        boolean sichtbar = beleg != null && beleg.getUploadedBy() != null
                && Objects.equals(beleg.getUploadedBy().getId(), mitarbeiterId)
                && beleg.getQuelle() == BelegQuelle.SCAN && beleg.getStornoFuerBelegId() == null
                && (beleg.getStatus() != BelegStatus.VERWORFEN || beleg.istNichtAngenommen());
        if (!sichtbar) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN);
        }
        return beleg;
    }
}
