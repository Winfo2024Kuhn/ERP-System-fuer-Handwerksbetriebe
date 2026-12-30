package org.example.kalkulationsprogramm.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;

/**
 * Ein- und Ausgaben von {@code /api/wareneingang} (docs/WARENEINGANG.md). Nirgends Preise oder Beträge: Die
 * Mitarbeiter am Handy dürfen sie nicht sehen.
 */
public final class WareneingangDto {

    private WareneingangDto() {
    }

    /** @param offen nicht kontrollierte Lieferungen der letzten 60 Tage; 0, wenn eines der beiden Felder false ist */
    public record Stand(boolean erweitert, boolean darfKontrollieren, long offen) {
    }

    /** @param ausEmail der Lieferschein kam (auch) per E-Mail */
    public record Lieferung(Long id, String lieferantName, String nummer,
                            @JsonFormat(pattern = "yyyy-MM-dd") LocalDate datum,
                            @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime eingegangenAm,
                            boolean ausEmail) {
    }

    /**
     * @param bestellung {@code null}, wenn nicht genau eine Bestellung am Lieferschein hängt (mehrere Fassungen sind eine)
     * @param kontrolle  {@code null}, solange niemand kontrolliert hat
     * @param stand      Prüfwert über die Positionen, nie {@code null}; kommt als {@link Eingabe#stand} zurück
     * @param positionenWerdenGelesen die KI liest die Positionen gerade im Hintergrund nach
     */
    public record LieferungDetail(Lieferung lieferung, Bestellung bestellung, List<Position> positionen,
                                  Kontrolle kontrolle, String stand, boolean positionenWerdenGelesen) {
    }

    public record Bestellung(String nummer, @JsonFormat(pattern = "yyyy-MM-dd") LocalDate datum) {
    }

    /**
     * @param schluessel       „L…“ = Zeile des Lieferscheins, „B…“ = Zeile der Bestellung, die auf ihm fehlt
     * @param lautLieferschein {@code null}, wenn die Position auf dem Lieferschein fehlt oder ihre Menge nicht lesbar ist
     * @param schonGeliefert   Summe der anderen Lieferscheine zur selben Bestellung, in {@code bestelltEinheit}
     */
    public record Position(String schluessel, String bezeichnung, String artikelnummer, String werkstoff,
                           String abmessung, String charge, String einheit, BigDecimal bestellt,
                           String bestelltEinheit, BigDecimal lautLieferschein, BigDecimal schonGeliefert,
                           WareneingangHinweis hinweis) {
    }

    /** @param von Name des Mitarbeiters, der kontrolliert hat */
    public record Kontrolle(Long id, @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime am, String von,
                            WareneingangErgebnis ergebnis, Long reklamationId) {
    }

    /**
     * @param vorgangId  vom Handy vergeben; wiederholtes Senden ergibt keine zweite Kontrolle
     * @param stand      unverändert aus {@link LieferungDetail}; belegt, welche Positionen der Mitarbeiter gesehen hat
     * @param positionen nur abweichende, korrigierte und ergänzte Positionen; leer = alles passt
     */
    public record Eingabe(UUID vorgangId, String stand, List<PositionEingabe> positionen) {
    }

    /**
     * @param schluessel       {@code null} = vom Mitarbeiter ergänzt
     * @param lautLieferschein berichtigt eine falsch gelesene Menge
     */
    public record PositionEingabe(String schluessel, String bezeichnung, String einheit, BigDecimal lautLieferschein,
                                  BigDecimal angekommen, WareneingangMangel mangel, String bemerkung) {
    }

    /** @param positionen IDs der eingegebenen Positionen, damit das Handy die Fotos zuordnen kann */
    public record KontrolleErgebnis(Kontrolle kontrolle, List<PositionId> positionen) {
    }

    public record PositionId(int eingabeIndex, Long id) {
    }

    public record Foto(Long id) {
    }
}
