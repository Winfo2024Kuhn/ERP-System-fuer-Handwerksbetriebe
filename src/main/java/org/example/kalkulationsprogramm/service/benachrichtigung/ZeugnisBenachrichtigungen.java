package org.example.kalkulationsprogramm.service.benachrichtigung;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPruefbedarf;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPruefbedarf.Offen;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Glocken-Quelle „Werkstoffzeugnisse prüfen“ (Issue #634): Zeugnisse, die sich nicht lesen oder nicht sicher aufteilen
 * ließen. Der Eintrag öffnet das Dokument beim Lieferanten und verschwindet, sobald jemand von Hand gespeichert oder
 * das erneute Auslesen geklappt hat.
 */
@Component
@RequiredArgsConstructor
public class ZeugnisBenachrichtigungen {

    static final String TYP = "WERKSTOFFZEUGNISSE_PRUEFEN";
    static final String EINTRAG = "WERKSTOFFZEUGNIS_PRUEFEN";
    private static final int ANZEIGE_LIMIT = 5;
    private static final int HOECHSTENS = 100;

    private final ZeugnisPruefbedarf pruefbedarf;
    private final LieferantDokumentZugriffService zugriff;

    boolean darfSehen(Authentication authentication) {
        return zugriff.sichtbareTypen(null, authentication)
                .filter(typen -> typen.contains(LieferantDokumentTyp.WERKSTOFFZEUGNIS)).isPresent();
    }

    BenachrichtigungService.Quelle<Offen> zeugnisse() {
        Page<Offen> offene = pruefbedarf.offene(HOECHSTENS);
        return BenachrichtigungService.Quelle.von(TYP, "Werkstoffzeugnisse prüfen", "FileBadge", "/lieferanten",
                offene.getContent(), ZeugnisBenachrichtigungen::schluessel, ZeugnisBenachrichtigungen::eintrag,
                ANZEIGE_LIMIT).mitNichtGeladenen(offene.getTotalElements() - offene.getNumberOfElements());
    }

    /** Mit der Version: Ein neuer Fehlschlag meldet sich sofort, auch wenn der alte weggeklickt ist. */
    private static String schluessel(Offen o) {
        return EINTRAG + ":" + o.dokumentId() + "-" + o.version();
    }

    private static BenachrichtigungEintragDto eintrag(Offen o) {
        return new BenachrichtigungEintragDto(schluessel(o), EINTRAG,
                o.beleg() == null ? o.lieferant() : o.lieferant() + " – " + o.beleg(), o.satz(),
                o.zeitpunkt() == null ? "" : o.zeitpunkt().toString(),
                "/lieferanten?lieferantId=" + o.lieferantId() + "&tab=dokumente&dokument=" + o.dokumentId());
    }
}
