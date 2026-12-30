package org.example.kalkulationsprogramm.dto.Bestellung;

import java.util.List;

/** Eine Seite älterer Auftragsbestätigungen, die eine neue ersetzen könnte („Neue Version festlegen“). */
public record FassungKandidaten(List<Kandidat> eintraege, long gesamt, int seite, int groesse) {

    /**
     * @param dokument     die ältere Auftragsbestätigung
     * @param unterschiede was sich von ihr zur neuen geändert hat, für die gesucht wird
     */
    public record Kandidat(DokumentRef dokument, List<String> unterschiede) {
    }
}
