package org.example.kalkulationsprogramm.service.kundenzahlung;

import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Setzt den Bezahlt-Haken eines offenen Postens und zieht den Projektstatus („Bezahlt“, automatisch „Beendet“) sofort
 * nach. Zahlung, Barzahlung, deren Storno und Gutschrift gehen hier durch; sonst bliebe am Projekt ein veralteter
 * Status stehen, bis jemand es öffnet.
 */
@Service
@RequiredArgsConstructor
public class Postenstatus {

    private final ProjektDokumentRepository posten;
    private final ProjektpreisService projektpreise;

    @Transactional
    public void setzeBezahlt(ProjektGeschaeftsdokument rechnung, boolean bezahlt) {
        rechnung.setBezahlt(bezahlt);
        // Sofort schreiben: Die Regel fragt die offenen Posten per JPQL ab und muss den neuen Haken schon sehen.
        posten.saveAndFlush(rechnung);
        if (rechnung.getProjekt() != null) {
            projektpreise.aktualisiereProjektPreisAusDokumenten(rechnung.getProjekt().getId());
        }
    }
}
