package org.example.kalkulationsprogramm.dto.Bestellung;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * DTOs rund um die Positionen eines Lieferanten-Dokuments und die
 * Projektaufteilung nach Positionen.
 */
public final class DokumentPositionenDto {

    private DokumentPositionenDto() {
    }

    /**
     * Eine gespeicherte Position mit ihrem aktuellen Ziel.
     *
     * @param projektAuftragsnummer Auftragsnummer des Ziel-Projekts, sonst {@code null}
     * @param projektKunde          Kundenname des Ziel-Projekts, sonst {@code null}
     * @param bezugPositionIds nur bei Nebenkosten/Rabatten: die Warenpositionen, zu denen die
     *                         Zeile gehört; leer = gilt für alle Positionen
     * @param aufteilung       die Ziele mit ihrer Menge, wenn die Position geteilt ist, sonst leer; Projekt und
     *                         Kostenstelle der Position selbst sind dann {@code null}
     */
    public record Position(
            Long id,
            int positionNr,
            String positionsArt,
            String externeArtikelnummer,
            String bezeichnung,
            BigDecimal menge,
            String mengeneinheit,
            BigDecimal einzelpreis,
            String preiseinheit,
            BigDecimal gesamtpreisNetto,
            Long projektId,
            String projektName,
            String projektAuftragsnummer,
            String projektKunde,
            Long kostenstelleId,
            String kostenstelleName,
            String werkstoff,
            String charge,
            String abmessung,
            List<Long> bezugPositionIds,
            List<PositionsAnteil> aufteilung) {
    }

    /** Teilmenge einer Position mit den Angaben ihres Projekts oder ihrer Kostenstelle. */
    public record PositionsAnteil(
            Long projektId,
            String projektName,
            String projektAuftragsnummer,
            String projektKunde,
            Long kostenstelleId,
            String kostenstelleName,
            BigDecimal menge) {
    }

    /**
     * Alle Positionen eines Dokuments.
     *
     * @param auslesbar        der Dokumenttyp kann Positionen haben (Knopf "Positionen auslesen")
     * @param summePositionen  Summe aller Positionen netto
     * @param abweichung       Belegnetto minus Positionssumme; {@code null} ohne Belegnetto
     * @param abweichungAuffaellig Abweichung über 1 % bzw. 1 € – Hinweis im Dialog
     * @param nachPositionenAufgeteilt die gespeicherte Projektaufteilung stammt aus den Positionen
     * @param neuAufteilenHinweis fertiger Satz, wenn beim erneuten Auslesen etwas von der Aufteilung verloren ging und
     *                        noch niemand sie neu gespeichert hat; sonst {@code null}
     */
    public record Uebersicht(
            Long geschaeftsdokumentId,
            String dokumentTyp,
            boolean auslesbar,
            BigDecimal betragNetto,
            BigDecimal betragBrutto,
            BigDecimal summePositionen,
            BigDecimal abweichung,
            boolean abweichungAuffaellig,
            boolean nachPositionenAufgeteilt,
            String neuAufteilenHinweis,
            List<Position> positionen) {
    }

    /**
     * Ziel einer Position: Projekt ODER Kostenstelle (beides leer = nicht zugeordnet).
     *
     * @param bezugPositionIds nur bei Nebenkosten/Rabatten: {@code null} = gespeicherten Bezug
     *                         behalten, leer = auf alle verteilen, sonst nur auf die Ziele dieser
     *                         Warenpositionen
     * @param aufteilung       Teilmengen für mehrere Ziele, zusammen genau die Menge der Position; Projekt und
     *                         Kostenstelle sind dann leer
     */
    public record PositionsZiel(
            @NotNull @Positive Long positionId,
            @Positive Long projektId,
            @Positive Long kostenstelleId,
            @Size(max = 2000) List<@NotNull @Positive Long> bezugPositionIds,
            @Size(max = 200) List<@Valid @NotNull Teilmenge> aufteilung) {

        /** Eine Position mit höchstens einem Ziel. */
        public PositionsZiel(Long positionId, Long projektId, Long kostenstelleId, List<Long> bezugPositionIds) {
            this(positionId, projektId, kostenstelleId, bezugPositionIds, null);
        }

        public boolean istGeteilt() {
            return aufteilung != null && !aufteilung.isEmpty();
        }
    }

    /** So viel einer Position geht an ein Projekt ODER eine Kostenstelle. */
    public record Teilmenge(
            @Positive Long projektId,
            @Positive Long kostenstelleId,
            @NotNull BigDecimal menge) {
    }

    /** Zusatzangaben je Ziel (wie bei der Prozent-/Betragsaufteilung). */
    public record ZielDetail(
            @Positive Long projektId,
            @Positive Long kostenstelleId,
            @Size(max = 255) String beschreibung,
            Integer streckungJahre) {
    }

    public record AufteilungRequest(
            @NotNull @Size(max = 2000) List<@Valid @NotNull PositionsZiel> positionen,
            @Size(max = 200) List<@Valid @NotNull ZielDetail> ziele) {
    }

    /**
     * Ergebnis je Ziel.
     *
     * @param anteilProzent       Anteil am Warenwert in Prozent
     * @param betrag              verbuchter Betrag: brutto bei Projekten, netto bei Kostenstellen
     * @param nebenkostenMitBezug Nebenkosten/Rabatte netto, die über ihren Bezug bei diesem Ziel landen
     */
    public record ZielBetrag(
            Long projektId,
            Long kostenstelleId,
            BigDecimal warenwert,
            BigDecimal anteilProzent,
            BigDecimal betragNetto,
            BigDecimal betragBrutto,
            BigDecimal betrag,
            BigDecimal nebenkostenMitBezug) {
    }

    /**
     * Vorschau der Aufteilung.
     *
     * @param nichtZugeordnet Warenpositionen ohne Ziel – Speichern erst bei 0
     * @param nebenkosten     alle Nebenkosten und Rabatte
     * @param nebenkostenMitBezug davon die, die nur bei den Zielen ihrer Positionen landen;
     *                        der Rest wird anteilig verteilt
     * @param abweichung      Belegnetto minus Positionssumme, anteilig verteilt
     */
    public record Vorschau(
            List<ZielBetrag> ziele,
            int nichtZugeordnet,
            BigDecimal warenwert,
            BigDecimal nebenkosten,
            BigDecimal nebenkostenMitBezug,
            BigDecimal abweichung,
            boolean speicherbar,
            String hinweis) {
    }
}
