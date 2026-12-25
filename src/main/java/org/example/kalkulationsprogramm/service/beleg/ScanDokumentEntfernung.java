package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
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

    /**
     * @throws org.springframework.web.server.ResponseStatusException 409, siehe {@link ScanDokumentSperren}
     */
    void entferne(LieferantDokument dokument) {
        sperren.pruefeEntfernen(dokument);
        nimmHeraus(dokument);
    }

    /**
     * Beim Storno des Belegs: Das nur aus dem Scan entstandene Dokument geht samt Zuordnung der Kosten.
     *
     * @return {@code false}, wenn es auch per E-Mail kam und deshalb stehen bleibt
     * @throws org.springframework.web.server.ResponseStatusException 409, wenn genehmigt oder reklamiert
     */
    boolean entferneBeiStorno(LieferantDokument dokument) {
        sperren.pruefeStorno(dokument);
        return nimmHeraus(dokument);
    }

    /** @return {@code false}, wenn nur die Verbindung zum Beleg gelöst wurde */
    private boolean nimmHeraus(LieferantDokument dokument) {
        if (dokument.getAttachment() != null || dokument.getOriginalXmlDateiname() != null
                || !mailAnhaenge.findByLieferantDokumentId(dokument.getId()).isEmpty()) {
            dokument.setBeleg(null);
            dokumente.saveAndFlush(dokument);
            return false;
        }
        loeseKette(dokument);
        dokument.setBeleg(null);
        dokumente.saveAndFlush(dokument);
        dokumente.delete(dokument);
        dokumente.flush();
        return true;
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
