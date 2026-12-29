package org.example.kalkulationsprogramm.service.dateistaende;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Dokument;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Schlägt einen Dateinamen aus dem Browser in der Datenbank nach. Weitergearbeitet wird nur mit dem Namen, der dort
 * steht, nie mit der Eingabe.
 */
@Component
@RequiredArgsConstructor
class Planungsdokumente {

    record Planungsdokument(String dateiname, String originalname) {
        private static Planungsdokument aus(Dokument dokument) {
            return new Planungsdokument(dokument.getGespeicherterDateiname(), dokument.getOriginalDateiname());
        }
    }

    private final ProjektDokumentRepository projektDokumente;
    private final AnfrageDokumentRepository anfrageDokumente;

    /** Dokument eines Projekts oder einer Anfrage, sonst 404. */
    Planungsdokument finde(String dateiname) {
        return suche(dateiname).orElseThrow(StaendeFehler::dateiUnbekannt);
    }

    boolean gibtEs(String dateiname) {
        return suche(dateiname).isPresent();
    }

    /** Kennt die Datenbank überhaupt kein Dokument, weder an einem Projekt noch an einer Anfrage? */
    boolean keineVorhanden() {
        return !anfrageDokumente.existsByIdIsNotNull() && !projektDokumente.existsByIdIsNotNull();
    }

    /**
     * Erst bei den Anfragen, dann bei den Projekten: Dokumente wandern nur in diese Richtung. Umgekehrt könnte eines,
     * das zwischen den beiden Abfragen übernommen wird, an beiden Stellen fehlen.
     */
    private Optional<Planungsdokument> suche(String dateiname) {
        return anfrageDokumente.findByGespeicherterDateinameIgnoreCase(dateiname).map(Planungsdokument::aus)
                .or(() -> projektDokumente.findByGespeicherterDateinameIgnoreCase(dateiname)
                        .map(Planungsdokument::aus));
    }
}
