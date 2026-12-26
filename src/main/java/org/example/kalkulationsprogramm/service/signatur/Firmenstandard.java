package org.example.kalkulationsprogramm.service.signatur;

import org.example.kalkulationsprogramm.domain.SignaturFirmenstandard;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;

/** Der Firmenstandard, fertig eingelesen. */
record Firmenstandard(SignaturDaten daten, boolean handyAusMitarbeiter, boolean festnetzAusMitarbeiter) {

    static Firmenstandard aus(SignaturFirmenstandard zeile) {
        return new Firmenstandard(SignaturDatenJson.lese(zeile.getDaten()).orElseGet(SignaturDaten::leer),
                zeile.isHandyAusMitarbeiter(), zeile.isFestnetzAusMitarbeiter());
    }

    boolean zeigtFoto() {
        return SignaturAufbau.ausId(daten.vorlage()).zeigtFoto(daten.eigenesHtml());
    }
}
