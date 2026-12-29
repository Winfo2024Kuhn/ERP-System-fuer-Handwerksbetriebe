package org.example.kalkulationsprogramm.service.scan;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.ScanAblehnung;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Eigene Scans am Handy lesen. */
@Service
@RequiredArgsConstructor
public class ScanAbfrage {

    static final int MAX_JE_SEITE = 50;

    private final ScanZugriff zugriff;
    private final BelegRepository belege;
    private final ScanAnsicht ansicht;

    /** Antwortet auch ohne Scan-Recht, damit die Startseite die Kachel ausblenden kann. */
    @Transactional(readOnly = true)
    public ScanDto.Rechte rechte(Long mitarbeiterId) {
        ScanRechte rechte = zugriff.rechte(mitarbeiterId);
        List<ScanDto.Art> arten = rechte.arten().stream()
                .map(art -> new ScanDto.Art(art.typ(), art.anzeigename())).toList();
        // Ohne Recht käme niemand mehr an die Meldung heran, also auch kein Hinweis darauf.
        long nichtAngenommen = rechte.darfScannen()
                ? belege.countByUploadedBy_IdAndScanAblehnung(mitarbeiterId, ScanAblehnung.OFFEN) : 0;
        return new ScanDto.Rechte(rechte.darfScannen(), arten, rechte.darfAlles(), nichtAngenommen);
    }

    /** Neueste zuerst, ohne vom Büro verworfene und ohne weggetippte nicht angenommene. */
    @Transactional(readOnly = true)
    public ScanDto.Liste liste(Long mitarbeiterId, int seite, int groesse) {
        ScanRechte rechte = zugriff.mitScanrecht(mitarbeiterId);
        Slice<Beleg> treffer = belege.findeEigeneScans(mitarbeiterId,
                SeitenAnfrage.von(seite, groesse, MAX_JE_SEITE, null));
        return new ScanDto.Liste(ansicht.von(treffer.getContent(), rechte), treffer.hasNext());
    }

    @Transactional(readOnly = true)
    public ScanDto.Scan scan(Long mitarbeiterId, Long id) {
        ScanRechte rechte = zugriff.mitScanrecht(mitarbeiterId);
        return ansicht.von(eigener(mitarbeiterId, id), rechte);
    }

    /** Der Beleg zum Scan, mit denselben Prüfungen wie {@link #scan}. */
    @Transactional(readOnly = true)
    public Beleg beleg(Long mitarbeiterId, Long id) {
        zugriff.mitScanrecht(mitarbeiterId);
        return eigener(mitarbeiterId, id);
    }

    private Beleg eigener(Long mitarbeiterId, Long id) {
        return ScanZugriff.eigener(belege.findById(id).orElse(null), mitarbeiterId);
    }
}
