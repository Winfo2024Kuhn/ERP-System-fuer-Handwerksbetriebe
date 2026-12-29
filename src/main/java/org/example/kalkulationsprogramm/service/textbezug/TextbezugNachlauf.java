package org.example.kalkulationsprogramm.service.textbezug;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.repository.TextbezugRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Holt die Suche im PDF-Text ({@link RechnungTextbezug}) für die schon vorhandenen E-Rechnungen ohne
 * Bestell- und Referenznummer nach. Blockweise nach ID, je Rechnung eigene Transaktionen; eine
 * fehlerhafte Rechnung hält die übrigen nicht auf. Wiederholbar: Verknüpftes bleibt, von Hand Gelöstes
 * bleibt gelöst.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TextbezugNachlauf {

    static final int BLOCK = 50;

    private final TextbezugRepository repository;
    private final RechnungTextbezug textbezug;

    /**
     * E-Rechnungen ohne Nummern mit PDF des Lieferanten, gezählt nach Ergebnis.
     *
     * @param zugeordnet  jetzt mit mindestens einem neuen Beleg verknüpft
     * @param offen       PDF gelesen, keine passende Nummer gefunden
     * @param ohneBeleg   im Zeitraum gibt es nichts zu verknüpfen, das PDF blieb zu
     * @param dateiFehlt  PDF nicht im Upload-Ordner
     * @param nichtLesbar PDF defekt, mit Passwort geschützt oder zu groß
     * @param fehler      technischer Fehler, etwa Datenbank
     */
    public record Ergebnis(int zugeordnet, int offen, int ohneBeleg, int dateiFehlt, int nichtLesbar, int fehler) {

        public int geprueft() {
            return zugeordnet + offen + ohneBeleg + dateiFehlt + nichtLesbar + fehler;
        }

        /**
         * Ist der Lauf erledigt? Einzelne fehlende oder defekte PDFs werden auch beim nächsten Mal nicht
         * besser. Wiederholt wird nach einem technischen Fehler und wenn kein einziges gesuchtes PDF da
         * war: Dann fehlt eher der Upload-Ordner (Laufwerk nicht eingehängt) als jede Datei.
         */
        public boolean vollstaendig() {
            boolean ordnerFehlt = dateiFehlt > 0 && zugeordnet + offen + nichtLesbar == 0;
            return fehler == 0 && !ordnerFehlt;
        }
    }

    /** @throws RuntimeException wenn die Liste nicht geladen werden kann – der Lauf ist dann nicht fertig */
    public Ergebnis laufe() {
        Map<Pruefung, Integer> anzahl = new EnumMap<>(Pruefung.class);
        int fehler = 0;
        List<Long> ids = repository.findeERechnungenOhneNummern(0L, PageRequest.of(0, BLOCK));
        while (!ids.isEmpty()) {
            for (Long id : ids) {
                try {
                    anzahl.merge(textbezug.pruefeRechnung(id), 1, Integer::sum);
                } catch (RuntimeException e) {
                    fehler++;
                    // Nur ID und Fehlerart (DSGVO)
                    log.warn("[Textbezug-Nachlauf] Rechnung {} nicht geprüft: {}", id, e.getClass().getSimpleName());
                }
            }
            ids = repository.findeERechnungenOhneNummern(ids.getLast(), PageRequest.of(0, BLOCK));
        }
        return new Ergebnis(anzahl.getOrDefault(Pruefung.ZUGEORDNET, 0), anzahl.getOrDefault(Pruefung.OFFEN, 0),
                anzahl.getOrDefault(Pruefung.NICHTS_ZU_SUCHEN, 0), anzahl.getOrDefault(Pruefung.DATEI_FEHLT, 0),
                anzahl.getOrDefault(Pruefung.NICHT_LESBAR, 0), fehler);
    }
}
