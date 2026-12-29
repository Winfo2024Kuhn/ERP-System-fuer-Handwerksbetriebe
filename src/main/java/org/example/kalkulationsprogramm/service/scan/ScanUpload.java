package org.example.kalkulationsprogramm.service.scan;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegUpload;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Nimmt einen Scan vom Handy an und legt ihn über den vorhandenen Beleg-Weg ({@link BelegUpload}) ab. Dieselbe Datei
 * desselben Mitarbeiters ergibt keinen zweiten Beleg: Bricht das Netz nach dem Speichern weg, schickt das Handy sie
 * noch einmal. War der Scan nicht angenommen, zählen die Rechte und Angaben von jetzt.
 */
@Service
@RequiredArgsConstructor
public class ScanUpload {

    private final ScanZugriff zugriff;
    private final MitarbeiterRepository mitarbeiter;
    private final BelegRepository belege;
    private final BelegUpload upload;
    private final ScanAnsicht ansicht;
    private final ScanBearbeitung bearbeitung;

    /**
     * @param lieferantId unbekannte werden ignoriert
     * @param art         {@code null} oder leer = die KI erkennt sie
     * @throws IllegalArgumentException ungültige Datei
     * @throws ResponseStatusException  403, wenn der Mitarbeiter gar nichts oder diese Art nicht scannen darf
     */
    @Transactional(rollbackFor = IOException.class)
    public ScanDto.Scan hochladen(Long mitarbeiterId, MultipartFile datei, Long lieferantId, String art)
            throws IOException {
        ScanRechte rechte = zugriff.mitScanrecht(mitarbeiterId);
        LieferantDokumentTyp typ = art == null || art.isBlank() ? null : ScanEingabe.erlaubteArt(art, rechte);
        // Gleichzeitige Uploads desselben Mitarbeiters warten hier, sonst fände keiner den Beleg des anderen.
        Mitarbeiter uploader = mitarbeiter.sperreFuerScan(mitarbeiterId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.FORBIDDEN, ScanZugriff.KEIN_SCANRECHT));
        Optional<Beleg> vorhanden = schonHochgeladen(mitarbeiterId, datei);
        if (vorhanden.filter(Beleg::istNichtAngenommen).isPresent()) {
            return bearbeitung.nimmErneutHochgeladenenAn(vorhanden.get().getId(), typ, lieferantId, rechte);
        }
        Beleg beleg = vorhanden.isPresent() ? vorhanden.get()
                : upload.hochladen(datei, lieferantId, null, uploader, typ);
        return ansicht.von(beleg, rechte);
    }

    private Optional<Beleg> schonHochgeladen(Long mitarbeiterId, MultipartFile datei) throws IOException {
        if (datei == null || datei.isEmpty()) {
            return Optional.empty(); // die Meldung dazu kommt aus BelegUpload
        }
        try (InputStream in = datei.getInputStream()) {
            return belege.findeEigeneMitHash(mitarbeiterId, BelegUpload.fingerabdruck(in), Limit.of(1)).stream()
                    .findFirst();
        }
    }
}
