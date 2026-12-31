package org.example.kalkulationsprogramm.service.fassung;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.beleg.DoppelSuche;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * Ein Dokument kommt per E-Mail oder Import: Hat der Lieferant genau dieses Papier schon geschickt? Gemeinsame Regel
 * beider Wege. {@link DoppelSuche#nummerVergeben} trennt verschiedene Papiere, {@link FassungsVergleich} lässt
 * geänderte Angebote und Auftragsbestätigungen mit gleicher Nummer durch. Auch ein geprüfter Kassenbon zählt, er hat
 * nur kein Lieferanten-Dokument ({@link DoppelSuche#istAlsKassenbonGebucht}).
 */
@Component
@RequiredArgsConstructor
public class NummernPruefung {

    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumente;
    private final LieferantDokumentPositionRepository positionRepository;
    private final DoppelSuche doppel;

    /**
     * @param neu das neue Dokument; die Art ist {@code null}, wenn sie unbekannt ist
     * @return {@code true} = Doppel, nicht noch einmal anlegen. Leere Nummern sind nie vergeben
     */
    public boolean istVergeben(Long lieferantId, String nummer, FassungsVergleich.Stand neu) {
        return StringUtils.hasText(nummer) && (hatDokument(lieferantId, nummer, neu)
                || doppel.istAlsKassenbonGebucht(lieferantId, nummer, neu.typ(), neu.brutto()));
    }

    private boolean hatDokument(Long lieferantId, String nummer, FassungsVergleich.Stand neu) {
        if (!geschaeftsdokumente.existsByLieferantIdAndDokumentNummer(lieferantId, nummer)) {
            return false;
        }
        List<LieferantGeschaeftsdokument> vorhandene = geschaeftsdokumente
                .findByLieferantIdAndDokumentNummer(lieferantId, nummer);
        if (Fassungen.moeglich(neu.typ()) && !vorhandene.isEmpty()) {
            Map<Long, List<AusgelesenePosition>> artikel = positionen(vorhandene.stream()
                    .map(LieferantGeschaeftsdokument::getId).toList());
            vorhandene = vorhandene.stream().filter(v -> v.getDokument() == null || !FassungsVergleich.istAndereFassung(
                    neu, FassungsVergleich.Stand.von(v.getDokument().getTyp(), v, artikel.get(v.getId())))).toList();
            if (vorhandene.isEmpty()) {
                return false;
            }
        }
        return DoppelSuche.nummerVergeben(vorhandene, neu.typ(), neu.brutto());
    }

    /** Gespeicherte Artikel vieler Belege in einer Abfrage, nach ID des Belegs. */
    public Map<Long, List<AusgelesenePosition>> positionen(Collection<Long> dokumentIds) {
        Map<Long, List<AusgelesenePosition>> ergebnis = new HashMap<>();
        if (!dokumentIds.isEmpty()) {
            positionRepository.findeFuerVergleich(dokumentIds).forEach(p -> ergebnis
                    .computeIfAbsent(p.geschaeftsdokumentId(), id -> new ArrayList<>())
                    .add(p.alsAusgelesen()));
        }
        return ergebnis;
    }
}
