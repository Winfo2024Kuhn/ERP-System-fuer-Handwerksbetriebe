package org.example.kalkulationsprogramm.service.scan;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantName;
import org.example.kalkulationsprogramm.service.wareneingang.LieferungZuScan;
import org.springframework.stereotype.Component;

/** Macht aus Belegen die Einträge der Handy-App. Was der Mitarbeiter nicht sehen darf, fehlt darin. */
@Component
@RequiredArgsConstructor
public class ScanAnsicht {

    /** HEIC und WEBP kann der Server nicht verkleinern. */
    private static final Set<String> MIT_VORSCHAU = Set.of("image/jpeg", "image/jpg", "image/png", "application/pdf");

    private final LieferantVorschlaege vorschlaege;
    private final BelegPositionRepository positionen;
    private final LieferungZuScan lieferungen;

    ScanDto.Scan von(Beleg beleg, ScanRechte rechte) {
        return von(List.of(beleg), rechte).getFirst();
    }

    List<ScanDto.Scan> von(List<Beleg> belege, ScanRechte rechte) {
        LocalDateTime jetzt = LocalDateTime.now();
        List<LieferantName> aktive = belege.stream().anyMatch(b -> brauchtVorschlaege(b, ScanStand.von(b, jetzt)))
                ? vorschlaege.aktive() : List.of();
        Set<Long> mitPositionen = mitPositionen(belege);
        Map<Long, Long> lieferungZu = lieferungen.zu(belege);
        return belege.stream().map(b -> scan(b, ScanStand.von(b, jetzt), rechte, aktive, mitPositionen,
                lieferungZu.get(b.getId()))).toList();
    }

    private Set<Long> mitPositionen(List<Beleg> belege) {
        List<Long> aufgeteilt = belege.stream()
                .filter(b -> b.getAufteilungsModus() == BelegAufteilungsModus.TEILWEISE).map(Beleg::getId).toList();
        return aufgeteilt.isEmpty() ? Set.of() : Set.copyOf(positionen.findBelegIdsMitPositionen(aufgeteilt));
    }

    private static String meldung(ScanArt art, boolean jetztErlaubt) {
        return jetztErlaubt ? art.jetztErlaubt() : art.nichtErlaubt();
    }

    static boolean hatVorschau(Beleg beleg) {
        return beleg.getGespeicherterDateiname() != null && beleg.getMimeType() != null
                && MIT_VORSCHAU.contains(beleg.getMimeType().toLowerCase(Locale.ROOT));
    }

    /** NEU oder nicht angenommen, weder festgeschrieben noch storniert, und die KI liest nicht gerade. */
    static boolean offenZumAendern(Beleg beleg, ScanStand stand) {
        return stand != ScanStand.WIRD_GELESEN && (beleg.getStatus() == BelegStatus.NEU || beleg.istNichtAngenommen())
                && !beleg.istFestgeschrieben() && !beleg.istStorniert();
    }

    /** Ohne Recht „Belege“ nur Dokumente der eigenen Arten; ein nicht angenommener lässt sich immer berichtigen. */
    static boolean artErlaubt(Beleg beleg, ScanRechte rechte) {
        return beleg.istNichtAngenommen() || beleg.getDokumentTyp() == null || rechte.darf(beleg.getDokumentTyp());
    }

    private static boolean brauchtVorschlaege(Beleg beleg, ScanStand stand) {
        return beleg.getLieferant() == null && beleg.getKiVorgeschlagenerLieferant() != null
                && offenZumAendern(beleg, stand) && !beleg.istNichtAngenommen();
    }

    private static ScanDto.Scan scan(Beleg b, ScanStand stand, ScanRechte rechte, List<LieferantName> aktive,
                                     Set<Long> mitPositionen, Long lieferungId) {
        ScanArt art = ScanArt.von(b.getDokumentTyp());
        boolean abgelehnt = b.istNichtAngenommen();
        boolean jetztErlaubt = abgelehnt && art != null && rechte.darf(b.getDokumentTyp());
        Lieferanten lieferant = abgelehnt ? null : b.getLieferant();
        return new ScanDto.Scan(b.getId(), stand, b.getUploadDatum(),
                b.getDokumentTyp(), art == null ? null : art.anzeigename(),
                abgelehnt ? null : b.getBelegNummer(), abgelehnt ? null : b.getBelegDatum(),
                lieferant == null ? null : lieferant.getId(), lieferant == null ? null : lieferant.getLieferantenname(),
                abgelehnt ? null : b.getKiVorgeschlagenerLieferant(),
                brauchtVorschlaege(b, stand)
                        ? LieferantVorschlaege.zu(b.getKiVorgeschlagenerLieferant(), aktive) : List.of(),
                abgelehnt || !rechte.betraegeSehen() ? null : b.getBetragBrutto(),
                b.getAufteilungsModus(), abgelehnt && art != null ? meldung(art, jetztErlaubt) : null,
                offenZumAendern(b, stand) && artErlaubt(b, rechte), hatVorschau(b),
                jetztErlaubt, mitPositionen.contains(b.getId()), lieferungId, b.getVersion());
    }
}
