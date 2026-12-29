package org.example.kalkulationsprogramm.service.dateistaende;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.dto.dateistaende.DokumentMitStaenden;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Frühere Stände in den Dokumentlisten von Projekt und Anfrage: anzeigen und beim Hochladen einschalten. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DokumentStaende {

    private final StaendeVerwaltung verwaltung;
    private final DateiStaendeRepository koepfe;

    /** Trägt ein, wo Stände möglich und eingeschaltet sind, mit einer Abfrage für die ganze Liste. */
    public void ergaenze(Collection<? extends DokumentMitStaenden> dokumente) {
        dokumente.forEach(d -> d.setStaendeMoeglich(Dateiart.hatStaende(d.getGespeicherterDateiname())));
        List<String> passende = dokumente.stream().map(DokumentMitStaenden::getGespeicherterDateiname)
                .filter(Dateiart::hatStaende).toList();
        Set<String> eingeschaltet = passende.isEmpty() ? Set.of() : koepfe.findEingeschaltete(passende);
        for (DokumentMitStaenden dokument : dokumente) {
            String name = dokument.getGespeicherterDateiname();
            dokument.setStaendeAktiv(name != null && eingeschaltet.contains(name));
        }
    }

    /** Schaltet auf Wunsch bei allen passenden Dateien ein. Ein Fehler dabei macht das Hochladen nicht rückgängig. */
    public void nachHochladen(boolean einschalten, Collection<? extends DokumentMitStaenden> dokumente) {
        if (einschalten) {
            dokumente.stream().map(DokumentMitStaenden::getGespeicherterDateiname).filter(Dateiart::hatStaende)
                    .forEach(this::schalteEin);
        }
        try {
            ergaenze(dokumente);
        } catch (RuntimeException e) {
            log.warn("Frühere Stände nach dem Hochladen nicht nachgesehen: {}", e.getClass().getSimpleName());
        }
    }

    private void schalteEin(String dateiname) {
        try {
            verwaltung.schalte(dateiname, true);
        } catch (RuntimeException e) {
            String grund = e instanceof ResponseStatusException r ? r.getReason() : e.getClass().getSimpleName();
            log.warn("Frühere Stände nach dem Hochladen nicht eingeschaltet: {}", grund);
        }
    }
}
