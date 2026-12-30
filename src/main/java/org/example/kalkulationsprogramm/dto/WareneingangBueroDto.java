package org.example.kalkulationsprogramm.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.example.kalkulationsprogramm.domain.KlaerungErgebnis;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.domain.WareneingangVerlaufArt;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;

/**
 * Ein- und Ausgaben von {@code /api/bestellungen-uebersicht/wareneingang} (docs/WARENEINGANG_BUERO.md). Nirgends Preise
 * oder Beträge.
 */
public final class WareneingangBueroDto {

    private static final String ZEITPUNKT = "yyyy-MM-dd'T'HH:mm:ss";
    private static final String TAG = "yyyy-MM-dd";

    private WareneingangBueroDto() {
    }

    /** @param zuTun offene Reklamationen und, wenn {@code erweitert}, neue Lieferungen ohne Kontrolle */
    public record Zahl(long zuTun, boolean erweitert) {
    }

    /**
     * @param stand    {@code null} nur im Nachweis: niemand hat kontrolliert, und der Betrieb will das auch nicht
     * @param projekte denen eine Rechnung dieser Lieferung zugeordnet ist
     */
    public record Zeile(Long id, Long lieferantId, String lieferantName, String nummer,
                        @JsonFormat(pattern = TAG) LocalDate datum,
                        @JsonFormat(pattern = ZEITPUNKT) LocalDateTime eingegangenAm, LieferungStand stand,
                        @JsonFormat(pattern = ZEITPUNKT) LocalDateTime kontrolliertAm, String kontrolliertVon,
                        List<Projekt> projekte, long anzahlFotos) {
    }

    public record Projekt(Long id, String name) {
    }

    /**
     * @param verlauf        die erste Seite, höchstens 100 Einträge
     * @param verlaufGesamt  alle Einträge, auch „KONTROLLIERT“
     * @param darfBearbeiten dem Angemeldeten ist ein Mitarbeiter zugeordnet, der im Verlauf stehen kann
     * @param nurTeil        {@code positionen} enthält nur die Ware des gewünschten Projekts
     */
    public record Nachweis(Zeile lieferung, WareneingangDto.Bestellung bestellung, Kontrolle kontrolle,
                           List<Position> positionen, List<Foto> fotos, List<Dokument> dokumente,
                           List<Eintrag> verlauf, long verlaufGesamt, boolean darfBearbeiten, boolean nurTeil) {
    }

    /** @param klaerung nur, solange die Reklamation geschlossen ist */
    public record Kontrolle(Long id, long version, @JsonFormat(pattern = ZEITPUNKT) LocalDateTime am, String von,
                            WareneingangErgebnis ergebnis, Reklamation reklamation, Klaerung klaerung) {
    }

    public record Reklamation(Long id, ReklamationStatus status, String beschreibung) {
    }

    public record Klaerung(KlaerungErgebnis ergebnis, @JsonFormat(pattern = ZEITPUNKT) LocalDateTime am, String von,
                           String bemerkung) {
    }

    /**
     * @param id            {@code null}, solange niemand kontrolliert hat
     * @param schonGeliefert Summe der anderen Lieferscheine zum Zeitpunkt der Kontrolle; ohne Kontrolle die von heute
     * @param mangelOffen   die offene Reklamation meldet ihn; {@code false} ohne Mangel und sobald er geklärt ist
     */
    public record Position(Long id, String bezeichnung, String artikelnummer, String werkstoff, String abmessung,
                           String charge, BigDecimal bestellt, String bestelltEinheit, BigDecimal lautLieferschein,
                           BigDecimal schonGeliefert, BigDecimal angekommen, String einheit,
                           WareneingangHinweis hinweis, WareneingangMangel mangel, boolean mangelOffen,
                           String bemerkung) {
    }

    public record Foto(Long id, Long positionId, String url, String vorschauUrl) {
    }

    /**
     * @param zurueckgestellt   wie in den Offenen Posten; {@code null}, wenn es keine Rechnung ist
     * @param zurueckgestelltGrund dasselbe wie in den Offenen Posten; {@code null}, wenn nicht zurückgestellt
     * @param freiNachKlaerung  die Rechnung ist frei, sobald die Reklamation dieser Lieferung geschlossen ist;
     *                          {@code null}, wenn es keine Rechnung ist
     */
    public record Dokument(Long id, LieferantDokumentTyp typ, String nummer,
                           @JsonFormat(pattern = TAG) LocalDate datum, String pdfUrl, Boolean zurueckgestellt,
                           ZurueckgestelltDto zurueckgestelltGrund, Boolean freiNachKlaerung) {
    }

    /** @param id 0 beim Eintrag KONTROLLIERT, der nicht gespeichert ist */
    public record Eintrag(Long id, @JsonFormat(pattern = ZEITPUNKT) LocalDateTime am, String von,
                          WareneingangVerlaufArt art, String text) {
    }

    /** @param ergebnis Name aus {@link KlaerungErgebnis}; als Text, damit ein falscher Wert einen klaren Satz ergibt */
    public record KlaerungEingabe(Long version, String ergebnis, String bemerkung) {
    }

    /** @param positionen nur geänderte, jede mit allen drei Feldern */
    public record BerichtigungEingabe(Long version, String grund, List<PositionBerichtigung> positionen) {
    }

    /** @param mangel Name aus {@link WareneingangMangel}; {@code null} = in Ordnung */
    public record PositionBerichtigung(Long id, BigDecimal angekommen, String mangel, String bemerkung) {
    }
}
