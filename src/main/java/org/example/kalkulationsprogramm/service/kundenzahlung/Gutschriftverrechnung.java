package org.example.kalkulationsprogramm.service.kundenzahlung;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.kundenzahlung.Zahlungsprotokoll.Zahlung;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Verrechnet eine gebuchte Gutschrift mit dem offenen Posten ihrer Rechnung; ihr Storno hebt das wieder auf. Deckt
 * sie den ganzen Betrag, ist die Rechnung erledigt.
 *
 * <p>Hat der Kunde schon gezahlt, bleibt die Rechnung bezahlt und nur der Abzug wird neu gerechnet (offen minus
 * gezahlt): Eine Gutschrift über einen erlassenen Rest zählt sonst doppelt als Minderung.
 */
@Service
@RequiredArgsConstructor
public class Gutschriftverrechnung {

    private final ProjektDokumentRepository posten;
    private final FrontendUserProfileRepository profile;
    private final Postenstatus status;
    private final Nettoanteile nettoanteile;
    private final Zahlungsprotokoll protokoll;

    /** @param storniert {@code true} = das Storno der Gutschrift, der Betrag ist wieder offen */
    @Transactional
    public void verrechne(AusgangsGeschaeftsDokument gutschrift, boolean storniert, Long profilId, String ipAdresse) {
        if (gutschrift.getTyp() != AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT || gutschrift.getVorgaenger() == null
                || gutschrift.getBetragBrutto() == null || gutschrift.getVorgaenger().getDokumentNummer() == null) {
            return;
        }
        posten.findGeschaeftsdokumenteByDokumentid(gutschrift.getVorgaenger().getDokumentNummer()).stream().findFirst()
                .ifPresent(rechnung -> verrechne(rechnung, gutschrift.getBetragBrutto().abs(), storniert, profilId,
                        ipAdresse));
    }

    private void verrechne(ProjektGeschaeftsdokument rechnung, BigDecimal betrag, boolean storniert, Long profilId,
            String ipAdresse) {
        BigDecimal vorher = rechnung.getGutgeschrieben() == null ? BigDecimal.ZERO : rechnung.getGutgeschrieben();
        boolean warErledigt = rechnung.istDurchGutschriftErledigt();
        rechnung.setGutgeschrieben(storniert ? vorher.subtract(betrag).max(BigDecimal.ZERO) : vorher.add(betrag));
        boolean istErledigt = rechnung.istDurchGutschriftErledigt();
        if (rechnung.hatZahlung()) {
            rechneAbzugNeu(rechnung, profilId, ipAdresse);
        } else if (!storniert && istErledigt && !rechnung.isBezahlt()) {
            status.setzeBezahlt(rechnung, true);
        } else if (storniert && warErledigt && !istErledigt && rechnung.isBezahlt()) {
            status.setzeBezahlt(rechnung, false);
        } else {
            posten.save(rechnung);
        }
    }

    private void rechneAbzugNeu(ProjektGeschaeftsdokument rechnung, Long profilId, String ipAdresse) {
        Zahlung vorher = Zahlung.von(rechnung);
        Zahlungsabzug.berechne(rechnung, rechnung.getBezahltAm(), rechnung.getGezahltBrutto(),
                nettoanteile.fuer(rechnung)).setzeAn(rechnung);
        posten.save(rechnung);
        if (!vorher.text().equals(Zahlung.von(rechnung).text())) {
            protokoll.geaendert(rechnung, vorher, new Zahlungsbearbeiter(
                    profilId == null ? null : profile.findById(profilId).orElse(null), ipAdresse),
                    "Abzug nach Gutschrift neu berechnet");
        }
    }
}
