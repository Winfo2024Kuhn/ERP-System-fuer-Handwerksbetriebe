package org.example.kalkulationsprogramm.dto.Bestellung;

import java.util.List;

/**
 * Eine Bestellung als Kette zusammenhängender Lieferanten-Dokumente.
 *
 * @param id                 kleinste Dokument-ID der sichtbaren Kette als Text – bleibt zwischen zwei Aufrufen gleich
 * @param verbindungen       alle Verknüpfungen innerhalb der Kette, jede Kante einmal
 * @param rechnungsVorschlag nur bei laufenden Bestellungen: die wahrscheinlichste Rechnung
 * @param abschluesse        nur bei vergangenen Bestellungen: warum sie vergangen ist, sonst leer
 */
public record DokumentenKette(
        String id,
        Long lieferantId,
        String lieferantName,
        List<DokumentRef> dokumente,
        List<Verbindung> verbindungen,
        RechnungsVorschlagDto rechnungsVorschlag,
        List<KettenAbschluss> abschluesse) {

    public DokumentenKette(String id, Long lieferantId, String lieferantName, List<DokumentRef> dokumente,
            List<Verbindung> verbindungen) {
        this(id, lieferantId, lieferantName, dokumente, verbindungen, null, List.of());
    }

    public DokumentenKette mitVorschlag(RechnungsVorschlagDto vorschlag) {
        return new DokumentenKette(id, lieferantId, lieferantName, dokumente, verbindungen, vorschlag, abschluesse);
    }

    public DokumentenKette mitAbschluessen(List<KettenAbschluss> gruende) {
        return new DokumentenKette(id, lieferantId, lieferantName, dokumente, verbindungen, rechnungsVorschlag, gruende);
    }
}
