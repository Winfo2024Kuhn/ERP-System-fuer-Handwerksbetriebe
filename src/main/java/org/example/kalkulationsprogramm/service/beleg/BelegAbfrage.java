package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Einzelne Belege lesen – am Handy nur eigene Uploads ({@link BelegZugriff#pruefeHandyEigentum}). Die Seitenliste
 * am PC liefert {@link BelegListe}.
 */
@Service
@RequiredArgsConstructor
public class BelegAbfrage {

    private final BelegRepository belegRepository;
    private final BelegZugriff zugriff;
    private final BelegMapper mapper;

    /**
     * Die letzten 20 Uploads des Aufrufers für das Handy („ist mein Scan angekommen?“). Bewusst nur eigene – die
     * Firmen-Liste gibt es nur am PC.
     */
    @Transactional(readOnly = true)
    public List<BelegDto.Response> letzteEigeneUploads(Mitarbeiter uploader) {
        if (uploader == null) {
            return List.of();
        }
        return belegRepository.findTop20ByUploadedByOrderByUploadDatumDesc(uploader)
                .stream()
                .map(b -> mapper.toDto(b, false))
                .toList();
    }

    /** Einzelsicht oder {@code null}, wenn es den Beleg nicht gibt (am Handy: 404 für fremde). */
    @Transactional(readOnly = true)
    public BelegDto.Response beleg(Long id) {
        Beleg beleg = sichtbarerBeleg(id);
        return beleg == null ? null : mapper.toDto(beleg);
    }

    /** Der Beleg selbst oder {@code null}; am Handy nur eigene (sonst 404). */
    @Transactional(readOnly = true)
    public Beleg sichtbarerBeleg(Long id) {
        Beleg beleg = belegRepository.findById(id).orElse(null);
        zugriff.pruefeHandyEigentum(beleg);
        return beleg;
    }
}
