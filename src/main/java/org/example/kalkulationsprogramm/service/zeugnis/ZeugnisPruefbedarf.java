package org.example.kalkulationsprogramm.service.zeugnis;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** Welche Zeugnisse braucht noch jemand von Hand, weil Auslesen oder Aufteilen nicht geklappt hat? Für die Glocke. */
@Service
@RequiredArgsConstructor
public class ZeugnisPruefbedarf {

    private static final String NICHT_GELESEN = "Das Zeugnis konnte nicht gelesen werden. ";

    private final ZeugnisAufteilungRepository aufteilungen;
    private final ZeugnisTeilRepository teile;
    private final ZeugnisZeileRepository zeilen;
    private final ZeugnisDateien dateien;
    private final Clock uhr;

    /**
     * @param version steigt mit jedem Lauf, also auch mit jedem neuen Fehlschlag
     * @param beleg   Nummer des Dokuments, sonst sein Dateiname; {@code null}, wenn es beides nicht gibt
     * @param satz    was zu tun ist, als fertiger Satz
     */
    public record Offen(Long dokumentId, long version, Long lieferantId, String lieferant, String beleg, String satz,
            LocalDateTime zeitpunkt) {
    }

    /** Neueste zuerst, höchstens so viele wie genannt; die Seite kennt trotzdem die Zahl aller. */
    @Transactional(readOnly = true)
    public Page<Offen> offene(int hoechstens) {
        LocalDateTime jetzt = LocalDateTime.now(uhr);
        Page<ZeugnisAufteilung> gefunden = aufteilungen.findeZuPruefende(
                jetzt.minus(ZeugnisAufteilung.LAUF_HOECHSTENS), PageRequest.of(0, hoechstens));
        List<Long> ids = gefunden.map(ZeugnisAufteilung::getDokumentId).getContent();
        Set<Long> geteilt = ids.isEmpty() ? Set.of() : teile.findeGeteilte(ids);
        Set<Long> mitMaterial = ids.isEmpty() ? Set.of() : zeilen.findeMitMaterial(ids);
        return gefunden.map(a -> {
            Long id = a.getDokumentId();
            LieferantDokument d = a.getDokument();
            return new Offen(id, a.getVersion(), d.getLieferant().getId(), d.getLieferant().getLieferantenname(),
                    beleg(d), satz(a, ZeugnisAnsicht.stand(a, geteilt.contains(id), jetzt), mitMaterial.contains(id)),
                    a.getLaufSeit() == null ? d.getUploadDatum() : a.getLaufSeit());
        });
    }

    private String satz(ZeugnisAufteilung a, ZeugnisStand stand, boolean mitMaterial) {
        if (stand == ZeugnisStand.PRUEFEN) {
            return "Bitte prüf die Aufteilung.";
        }
        // Das Material steht schon da und zum Aufteilen gibt es nichts: Nur ein abgebrochener Lauf endet so.
        if (mitMaterial && a.getStand() == ZeugnisStand.WIRD_GELESEN
                && dateien.lage(a.getDokument()).grundGegenAufteilen() != null) {
            return "Das Lesen wurde unterbrochen. Bitte prüf das Zeugnis.";
        }
        return NICHT_GELESEN + (mitMaterial ? "Teile es von Hand auf." : "Trag das Material von Hand ein.");
    }

    private static String beleg(LieferantDokument d) {
        String nummer = d.getGeschaeftsdaten() == null ? null : d.getGeschaeftsdaten().getDokumentNummer();
        String name = nummer == null || nummer.isBlank() ? d.getEffektiverDateiname() : nummer;
        return name == null || name.isBlank() ? null : name;
    }
}
