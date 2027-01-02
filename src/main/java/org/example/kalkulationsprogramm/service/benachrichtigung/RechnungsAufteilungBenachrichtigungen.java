package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Glocken-Quelle „Rechnungen neu aufteilen“ (Issue #660): Rechnungen und Gutschriften, bei denen nach erneutem Auslesen
 * etwas von der Aufteilung nach Positionen fehlt. Der Eintrag verschwindet bei allen, sobald jemand die Aufteilung
 * speichert oder aufhebt.
 */
@Component
@RequiredArgsConstructor
public class RechnungsAufteilungBenachrichtigungen {

    static final String TYP = "RECHNUNGEN_NEU_AUFTEILEN";
    static final String EINTRAG = "RECHNUNG_NEU_AUFTEILEN";
    private static final int ANZEIGE_LIMIT = 5;
    private static final int HOECHSTENS = 100;

    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumente;
    private final LieferantDokumentZugriffService zugriff;

    boolean darfSehen(Authentication authentication) {
        return !sichtbare(authentication).isEmpty();
    }

    BenachrichtigungService.Quelle<LieferantGeschaeftsdokument> rechnungen(Authentication authentication) {
        Page<LieferantGeschaeftsdokument> offene = geschaeftsdokumente.findeNeuAufzuteilende(sichtbare(authentication),
                PageRequest.of(0, HOECHSTENS));
        return BenachrichtigungService.Quelle.von(TYP, "Rechnungen neu aufteilen", "Split", "/lieferanten",
                offene.getContent(), RechnungsAufteilungBenachrichtigungen::schluessel,
                RechnungsAufteilungBenachrichtigungen::eintrag, ANZEIGE_LIMIT)
                .mitNichtGeladenen(offene.getTotalElements() - offene.getNumberOfElements());
    }

    private Set<LieferantDokumentTyp> sichtbare(Authentication authentication) {
        Set<LieferantDokumentTyp> typen = EnumSet.of(LieferantDokumentTyp.RECHNUNG, LieferantDokumentTyp.GUTSCHRIFT);
        typen.retainAll(zugriff.sichtbareTypen(null, authentication).orElse(Set.of()));
        return typen;
    }

    /** Mit dem Zeitpunkt: Ein neuer Verlust meldet sich sofort, auch wenn der alte weggeklickt ist. */
    private static String schluessel(LieferantGeschaeftsdokument gd) {
        return EINTRAG + ":" + gd.getId() + "-" + gd.getAufteilungPruefenSeit().toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private static BenachrichtigungEintragDto eintrag(LieferantGeschaeftsdokument gd) {
        LieferantDokument d = gd.getDokument();
        String lieferant = d.getLieferant().getLieferantenname();
        String beleg = d.nummerOderDateiname();
        return new BenachrichtigungEintragDto(schluessel(gd), EINTRAG,
                beleg == null ? lieferant : lieferant + " – " + beleg,
                "Neu ausgelesen. Bitte teile die Positionen neu auf.", gd.getAufteilungPruefenSeit().toString(),
                "/lieferanten?lieferantId=" + d.getLieferant().getId() + "&tab=dokumente&dokument=" + gd.getId());
    }
}
