package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Nimmt das aus einem Beleg entstandene Lieferanten-Dokument wieder aus der Kette. Beleg und Datei bleiben, damit ist
 * auch der Aufbewahrungspflicht genügt. Kam zu dem Dokument später noch etwas per E-Mail, bleibt es stehen und verliert
 * nur die Verbindung zum Beleg. Läuft in der Transaktion des Aufrufers.
 */
@Component
@RequiredArgsConstructor
public class ScanDokumentEntfernung {

    private final LieferantDokumentRepository dokumente;
    private final EmailAttachmentRepository mailAnhaenge;
    private final ScanDokumentSperren sperren;
    private final WareneingangSchutz wareneingang;

    /**
     * @throws org.springframework.web.server.ResponseStatusException 409, siehe {@link ScanDokumentSperren}
     */
    void entferne(LieferantDokument dokument) {
        sperren.pruefeEntfernen(dokument);
        nimmHeraus(dokument, () -> wareneingang.pruefeEntfernen(dokument));
    }

    /**
     * Die Rechnung war nur ein Kassenbon. Zugeordnete Kosten blockieren nicht, der Aufrufer hängt sie an den Beleg.
     *
     * @return {@code false}, wenn das Dokument auch per E-Mail kam und deshalb samt Kosten stehen bleibt
     * @throws org.springframework.web.server.ResponseStatusException 409, siehe {@link ScanDokumentSperren}
     */
    boolean entferneAlsKassenbon(LieferantDokument dokument) {
        sperren.pruefeWirdKassenbon(dokument);
        return nimmHeraus(dokument, () -> wareneingang.pruefeEntfernen(dokument));
    }

    /**
     * Das Papier gibt es beim Lieferanten schon: Das vorhandene Dokument übernimmt eine Wareneingangskontrolle.
     *
     * @throws org.springframework.web.server.ResponseStatusException 409, siehe {@link ScanDokumentSperren}; auch,
     *                                                                wenn beide Lieferungen kontrolliert sind
     */
    void entferneZugunsten(LieferantDokument dokument, LieferantDokument vorhandenes) {
        sperren.pruefeEntfernen(dokument);
        nimmHeraus(dokument, () -> wareneingang.zieheUm(dokument, vorhandenes));
    }

    /**
     * Beim Storno des Belegs: Das nur aus dem Scan entstandene Dokument geht samt Zuordnung der Kosten.
     *
     * @return {@code false}, wenn es auch per E-Mail kam und deshalb stehen bleibt
     * @throws org.springframework.web.server.ResponseStatusException 409, wenn genehmigt oder von Hand
     *                                                                reklamiert; am Handy kontrolliert nur, wenn es
     *                                                                verschwinden würde
     */
    boolean entferneBeiStorno(LieferantDokument dokument) {
        sperren.pruefeStorno(dokument, !bleibtStehen(dokument));
        return nimmHeraus(dokument, () -> wareneingang.pruefeEntfernen(dokument));
    }

    /**
     * @param vorDemLoeschen läuft nur, wenn das Dokument wirklich verschwindet
     * @return {@code false}, wenn nur die Verbindung zum Beleg gelöst wurde
     */
    private boolean nimmHeraus(LieferantDokument dokument, Runnable vorDemLoeschen) {
        if (bleibtStehen(dokument)) {
            dokument.setBeleg(null);
            dokumente.saveAndFlush(dokument);
            return false;
        }
        vorDemLoeschen.run();
        loeseKette(dokument);
        dokument.setBeleg(null);
        dokumente.saveAndFlush(dokument);
        dokumente.delete(dokument);
        dokumente.flush();
        return true;
    }

    /** Es kam auch per E-Mail. */
    private boolean bleibtStehen(LieferantDokument dokument) {
        return dokument.getAttachment() != null || dokument.getOriginalXmlDateiname() != null
                || !mailAnhaenge.findByLieferantDokumentId(dokument.getId()).isEmpty();
    }

    /** Löst alle Verknüpfungen zu Vorgängern und Nachfolgern. */
    static void loeseKette(LieferantDokument dokument) {
        dokument.getVerknuepfteDokumente().clear();
        for (LieferantDokument nachfolger : List.copyOf(dokument.getVerknuepftVon())) {
            nachfolger.getVerknuepfteDokumente().removeIf(d -> dokument.getId().equals(d.getId()));
        }
        dokument.getVerknuepftVon().clear();
    }
}
