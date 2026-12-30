package org.example.kalkulationsprogramm.service.wareneingang;

import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.WareneingangFoto;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.domain.WareneingangVerlaufArt;
import org.example.kalkulationsprogramm.dto.WareneingangDto;
import org.example.kalkulationsprogramm.repository.WareneingangFotoRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.service.MobileObjectAccessService;
import org.example.kalkulationsprogramm.service.reklamation.ReklamationErfassung;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Fotos zu einer Kontrolle, einzeln nach dem Speichern hochgeladen. Das geht auch noch, wenn der Betrieb die Kontrolle
 * inzwischen ausgeschaltet hat: Die Beweise zu einem gemeldeten Mangel sollen nicht verloren gehen.
 */
@Service
@RequiredArgsConstructor
public class KontrolleFotos {

    static final int MAX_FOTOS = 20;

    private final WareneingangZugriff zugriff;
    private final WareneingangKontrolleRepository kontrollen;
    private final WareneingangFotoRepository fotos;
    private final ReklamationErfassung reklamationen;
    private final WareneingangVerlaufBuch verlauf;

    /** @param positionId {@code null} = Foto der ganzen Lieferung; es hängt dann nicht an der Reklamation */
    @Transactional(rollbackFor = IOException.class)
    public WareneingangDto.Foto speichere(Long mitarbeiterId, Long kontrolleId, UUID fotoId, Long positionId,
                                          MultipartFile datei) throws IOException {
        zugriff.pruefeRecht(mitarbeiterId);
        if (fotoId == null) {
            throw WareneingangZugriff.ungueltig("Die Angaben sind ungültig. Bitte mach das Foto noch einmal.");
        }
        if (!MobileObjectAccessService.istErlaubtesMobilBild(datei)) {
            throw WareneingangZugriff.ungueltig("Bitte schick ein Foto (JPG, PNG, WEBP oder HEIC).");
        }
        WareneingangKontrolle kontrolle = kontrollen.sperreEigene(kontrolleId, mitarbeiterId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Kontrolle gibt es nicht mehr."));
        WareneingangFoto vorhanden = fotos.findByKontrolle_IdAndFotoId(kontrolleId, fotoId.toString()).orElse(null);
        if (vorhanden != null) {
            return new WareneingangDto.Foto(vorhanden.getId());
        }
        if (fotos.countByKontrolle_Id(kontrolleId) >= MAX_FOTOS) {
            throw WareneingangZugriff.ungueltig("Mehr als " + MAX_FOTOS + " Fotos je Kontrolle gehen nicht.");
        }
        WareneingangPosition position = positionId == null ? null : position(kontrolle, positionId);
        LieferantReklamation reklamation = position == null ? null : position.getReklamation();

        WareneingangFoto foto = new WareneingangFoto();
        foto.setKontrolle(kontrolle);
        foto.setPosition(position);
        foto.setFotoId(fotoId.toString());
        foto.setBild(reklamationen.speichereFoto(kontrolle.getLieferschein().getLieferant(), reklamation,
                kontrolle.getMitarbeiter(), datei));
        verlauf.schreibe(kontrolle, kontrolle.getMitarbeiter(), WareneingangVerlaufArt.FOTO, "Foto zu "
                + (position == null ? "der ganzen Lieferung" : MengenText.gekuerzt(position.getBezeichnung()))
                + " hinzugefügt.");
        return new WareneingangDto.Foto(fotos.save(foto).getId());
    }

    private static WareneingangPosition position(WareneingangKontrolle kontrolle, Long positionId) {
        return kontrolle.getPositionen().stream().filter(p -> p.getId().equals(positionId)).findFirst().orElseThrow(
                () -> WareneingangZugriff.ungueltig("Die Position gehört nicht zu dieser Kontrolle."));
    }
}
