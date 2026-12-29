package org.example.kalkulationsprogramm.service.scan;

import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Prüft, was das Handy zu einem Scan schickt. Falsche Eingaben ergeben 400, fehlende Rechte 403. */
final class ScanEingabe {

    static final String ART_FEHLT = "Bitte wähle aus, was du gescannt hast.";

    private ScanEingabe() {
    }

    static LieferantDokumentTyp erlaubteArt(String art, ScanRechte rechte) {
        LieferantDokumentTyp typ = art(art);
        if (!rechte.darf(typ)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ScanArt.von(typ).mehrzahl()
                    + " darfst du nicht scannen. Wende dich an deinen Administrator.");
        }
        return typ;
    }

    static LieferantDokumentTyp art(String art) {
        if (art == null || art.isBlank()) {
            throw new UngueltigeEingabeException(ART_FEHLT);
        }
        try {
            return LieferantDokumentTyp.valueOf(art.trim());
        } catch (IllegalArgumentException e) {
            throw new UngueltigeEingabeException("Diese Art gibt es nicht. Bitte wähle sie neu aus.");
        }
    }

    /**
     * Ein Lieferschein ist immer ganz für die Firma. War der Scan vorher aufgeteilt, zeigt das Handy die Auswahl nicht
     * mehr und schickt den alten Wert mit; das ist kein Fehler.
     */
    static BelegAufteilungsModus aufteilung(ScanDto.Aendern eingabe, BelegAufteilungsModus bisher) {
        BelegAufteilungsModus modus;
        try {
            modus = BelegAufteilungsModus.valueOf(String.valueOf(eingabe.aufteilung()));
        } catch (IllegalArgumentException e) {
            throw new UngueltigeEingabeException("Bitte wähle aus, ob alles oder nur ein Teil für die Firma ist.");
        }
        if (modus == BelegAufteilungsModus.TEILWEISE && art(eingabe.art()) == LieferantDokumentTyp.LIEFERSCHEIN) {
            if (bisher == BelegAufteilungsModus.TEILWEISE) {
                return BelegAufteilungsModus.VOLLSTAENDIG;
            }
            throw new UngueltigeEingabeException("Ein Lieferschein ist immer ganz für die Firma.");
        }
        return modus;
    }

    static void pruefeVersion(Long version) {
        if (version == null) {
            throw new UngueltigeEingabeException("Die App ist nicht auf dem neuesten Stand. Bitte lade die Seite neu.");
        }
    }

    static void pruefeLieferant(Long lieferantId) {
        if (lieferantId != null && lieferantId <= 0) {
            throw new UngueltigeEingabeException("Diesen Lieferanten gibt es nicht. Bitte wähle ihn neu aus.");
        }
    }
}
