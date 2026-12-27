package org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung;

import lombok.Data;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ansicht einer {@link org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung}
 * fuer die Desktop-Oberflaeche. {@code stufenplanTage} wird nur auf der
 * Detailseite befuellt (teure Berechnung ueber den ganzen
 * Wiedereingliederungs-Zeitraum), {@code phasen} immer.
 */
@Data
public class LangzeitkrankmeldungDto {
    private Long id;
    private Long mitarbeiterId;
    private String mitarbeiterName;
    private LocalDate beginn;
    private LocalDate ende;
    private LangzeitkrankmeldungStatus status;
    private String statusLabel;
    private LocalDate lohnfortzahlungBis;
    private String notiz;
    private Long version;
    private LangzeitkrankmeldungPhaseTyp aktuellePhaseTyp;
    private String aktuellePhaseLabel;
    /**
     * Die Lohnfortzahlung ist vorbei, aber das Büro hat noch keine Folgephase angelegt. Dann sind
     * {@code aktuellePhaseTyp} und {@code aktuellePhaseLabel} immer {@code null}.
     */
    private boolean umstellungFaellig;
    /** Negativ = die Lohnfortzahlung ist bereits ueberschritten. */
    private Integer restTageLohnfortzahlung;
    /** Nur bei laufender Wiedereingliederung befuellt, sonst {@code null}. */
    private BigDecimal heuteGeplanteStunden;
    private LocalDate geplanteRueckkehr;
    private List<LangzeitkrankmeldungPhaseDto> phasen;
    private List<StufenplanTagDto> stufenplanTage;
    /** Bis zu diesem Tag hat das Programm Krankheitstage geprüft und eingetragen. */
    private LocalDate krankheitstageBis;
    /** Seit über sechs Wochen krank und noch kein Gespräch zur Rückkehr angeboten. */
    private boolean bemFaellig;
    private LocalDate bemAngebotenAm;
    private LocalDate attestBestaetigtAm;
    /** Urlaub, der auf das Attest wartet; {@code null}, wenn es keinen gibt oder das Attest schon bestätigt ist. */
    private UrlaubInKrankheitDto urlaubInKrankheit;
    /** Sätze zu abgeschlossenen Monaten, in denen Krankheitstage fehlen; nur auf der Detailseite, sonst leer. */
    private List<String> hinweise = List.of();
}
