package org.example.kalkulationsprogramm.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.scan.ScanStand;

/** Ein- und Ausgaben von {@code /api/scans} („Dokumente scannen“ in der Handy-App). */
public final class ScanDto {

    private ScanDto() {
    }

    /**
     * @param arten           was der Mitarbeiter als Art wählen darf
     * @param darfAufteilen   darf „nur Teile für die Firma“ wählen
     * @param nichtAngenommen eigene nicht angenommene Scans, deren Meldung noch nicht weggetippt ist
     */
    public record Rechte(boolean darfScannen, List<Art> arten, boolean darfAufteilen, long nichtAngenommen) {
    }

    public record Art(LieferantDokumentTyp typ, String name) {
    }

    public record Lieferant(Long id, String name) {
    }

    public record Liste(List<Scan> eintraege, boolean hatMehr) {
    }

    /**
     * @param gelesenerLieferant so stand der Name auf dem Papier
     * @param betragBrutto       {@code null} ohne das Recht „Belege sehen“
     * @param meldung            fertiger Satz, nur bei {@code NICHT_ERLAUBT}; Inhalte des Papiers fehlen dann
     * @param nachtraeglichErlaubt nicht angenommen, inzwischen darf der Mitarbeiter diese Art aber scannen
     * @param positionenGelesen  nur bei {@code TEILWEISE}: Es gibt Posten zum Anhaken
     * @param lieferungId        Lieferschein, den noch jemand am Handy kontrollieren muss (auch das schon vorhandene
     *                           aus einer E-Mail); {@code null}, wenn die Kontrolle ausgeschaltet oder schon erledigt ist
     * @param version            beim Ändern mitschicken; so überschreibt das Handy nichts, was es noch nicht kennt
     */
    public record Scan(Long id, ScanStand stand,
                       @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime uploadDatum,
                       LieferantDokumentTyp art, String artName, String nummer,
                       @JsonFormat(pattern = "yyyy-MM-dd") LocalDate datum,
                       Long lieferantId, String lieferantName, String gelesenerLieferant,
                       List<Lieferant> lieferantVorschlaege, BigDecimal betragBrutto,
                       BelegAufteilungsModus aufteilung, String meldung, boolean aenderbar, boolean hatVorschau,
                       boolean nachtraeglichErlaubt, boolean positionenGelesen, Long lieferungId, Long version) {
    }

    /**
     * Texte statt Enums, damit eine unbekannte Art eine verständliche Meldung ergibt.
     *
     * @param lieferantId {@code null} = keiner
     * @param version     aus {@link Scan#version()}, Pflicht
     */
    public record Aendern(String art, Long lieferantId, String aufteilung, Long version) {
    }
}
