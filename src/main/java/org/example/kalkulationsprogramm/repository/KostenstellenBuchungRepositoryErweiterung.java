package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/**
 * Buchungen einer Kostenstelle aus allen drei Quellen in einer Abfrage: Anteile von
 * Lieferanten-Dokumenten, aufgeteilte Belege und direkt zugeordnete Belege. Filter, Sortierung,
 * Seitenschnitt und Summen laufen in der Datenbank ({@link KostenstellenBuchungSql}).
 *
 * <p><b>Zeitraum-Regel</b> (gilt für Übersicht und Detailseite gleich): Eine Buchung zählt im Jahr
 * J, wenn J im Fenster {@code [startJahr, startJahr + streckungJahre)} liegt – {@code startJahr}
 * ist das gespeicherte Startjahr, sonst das Jahr des Dokumentdatums; {@code streckungJahre} ist
 * mindestens 1. Gezählt wird der Jahresanteil (Betrag / Jahre, kaufmännisch auf Cent gerundet). Ein
 * Monat grenzt zusätzlich auf den Monat des Dokumentdatums ein. Buchungen ohne Datum oder ohne
 * Betrag zählen in keinem Jahr.</p>
 */
public interface KostenstellenBuchungRepositoryErweiterung {

    /** Eine Seite Buchungen; ohne Jahr im Filter alle Jahre samt Buchungen ohne Datum. */
    List<Zeile> findeBuchungen(Sicht sicht, Filter filter, Sortierung sortierung, int offset, int limit);

    /** Anzahl und Summe (Betrag im Zeitraum) aller Treffer des Filters. */
    Summe summiereBuchungen(Sicht sicht, Filter filter);

    /** Summen je Monat des Dokumentdatums für das Jahr und das Vorjahr; nur Monate mit Buchungen. */
    List<MonatsSumme> monatsSummen(Sicht sicht, long kostenstelleId, int jahr);

    /** Lieferanten mit den höchsten Kosten im Zeitraum des Filters (Jahr ist Pflicht), größte zuerst. */
    List<LieferantSumme> groessteLieferanten(Sicht sicht, Filter filter, int anzahl);

    /** Buchungen ohne Dokumentdatum – sie tauchen in keiner Jahresauswertung auf. */
    long zaehleBuchungenOhneDatum(Sicht sicht, long kostenstelleId);

    /** Jahr und Vorjahr für alle Kostenstellen auf einmal; Kostenstellen ohne Buchung fehlen. */
    List<JahresSumme> jahresSummenJeKostenstelle(Sicht sicht, int jahr, Integer monat);

    /** Was der Aufrufer sehen darf: Dokumenttypen der Lieferanten-Dokumente und ob Belege dazugehören. */
    record Sicht(Set<LieferantDokumentTyp> typen, boolean mitBelegen) {
    }

    /**
     * @param jahr   {@code null} = alle Jahre samt Buchungen ohne Datum
     * @param monat  nur zusammen mit {@code jahr}
     * @param suche  Suchwort (Lieferant, Nummer, Beschreibung) oder {@code null}
     * @param quelle {@code null} = alle Arten
     */
    record Filter(long kostenstelleId, Integer jahr, Integer monat, String suche, Long lieferantId, Quelle quelle) {

        public static Filter zeitraum(long kostenstelleId, int jahr, Integer monat) {
            return new Filter(kostenstelleId, jahr, monat, null, null, null);
        }
    }

    /** Art der Buchung, wie sie der Nutzer auswählt. */
    enum Quelle {
        /** Anteile von Lieferanten-Dokumenten. */
        LIEFERANTENRECHNUNG,
        /** Aufgeteilte und direkt zugeordnete Belege. */
        BELEG
    }

    enum Sortierung {
        DATUM_AB, DATUM_AUF, BETRAG_AB, BETRAG_AUF
    }

    /**
     * @param quelle             {@code LIEFERANT_DOKUMENT}, {@code BELEG_SPLIT} oder {@code BELEG_DIREKT}
     * @param id                 Id des Anteils bzw. des direkt zugeordneten Belegs
     * @param betrag             ganzer dieser Kostenstelle zugeordneter Nettobetrag (ohne Betrag: 0)
     * @param betragImZeitraum   Jahresanteil, wenn ein Jahr gefiltert ist, sonst der ganze Betrag
     * @param prozent            {@code null} = fester Betrag
     * @param streckungJahre     mindestens 1
     * @param streckungStartJahr gespeichertes Startjahr, sonst Jahr des Dokumentdatums
     * @param hatDatei           ob zur Buchung eine Datei abgelegt ist
     */
    record Zeile(String quelle, long id, LocalDate datum, Long lieferantId, String lieferantName, String nummer,
            String beschreibung, BigDecimal betrag, BigDecimal betragImZeitraum, Integer prozent,
            int streckungJahre, Integer streckungStartJahr, String dokumentTyp, Long dokumentId, Long belegId,
            String dateiName, String mimeType, boolean hatDatei) {
    }

    record Summe(long anzahl, BigDecimal summe) {
    }

    record MonatsSumme(int monat, BigDecimal summe, BigDecimal summeVorjahr) {
    }

    /** {@code lieferantId} und {@code name} sind {@code null} für Buchungen ohne Lieferant. */
    record LieferantSumme(Long lieferantId, String name, BigDecimal summe, long anzahl) {
    }

    record JahresSumme(long kostenstelleId, BigDecimal summe, BigDecimal summeVorjahr, long anzahl) {
    }
}
