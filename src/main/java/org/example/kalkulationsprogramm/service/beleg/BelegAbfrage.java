package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
