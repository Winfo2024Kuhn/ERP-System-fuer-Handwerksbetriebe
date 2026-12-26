package org.example.kalkulationsprogramm.service.signatur;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturHtmlDto;
import org.springframework.stereotype.Service;

/** Reine Umwandlungen für die Gestaltung: Vorschau, Prüfung und Vorlage. Liest und schreibt keine Datenbank. */
@Service
public class EigenesHtmlService {

    /** Fertiges HTML zu beliebigen Angaben; leeres eigenes HTML ergibt eine leere Vorschau. */
    public String vorschau(SignaturDaten daten) {
        return SignaturHtmlErzeuger.fertig(SignaturDatenPruefung.grenzen(daten));
    }

    public SignaturHtmlDto.Geprueft pruefen(String html) {
        EigenesHtmlPruefung.Ergebnis ergebnis = EigenesHtmlPruefung.pruefe(html);
        return new SignaturHtmlDto.Geprueft(ergebnis.html(), ergebnis.hinweise());
    }

    public String ausAufbau(SignaturDaten daten) {
        return SignaturHtmlErzeuger.alsVorlage(SignaturDatenPruefung.grenzen(daten));
    }
}
