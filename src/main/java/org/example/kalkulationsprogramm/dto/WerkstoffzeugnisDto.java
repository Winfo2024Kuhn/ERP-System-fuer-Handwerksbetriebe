package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;

import com.fasterxml.jackson.annotation.JsonFormat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Antworten und Eingaben unter {@code /api/werkstoffzeugnisse} (docs/WERKSTOFFZEUGNISSE.md). Nirgends Preise. */
public final class WerkstoffzeugnisDto {

    public static final int MAX_TEILE = 60;
    public static final int MAX_ZEILEN = 300;
    public static final int MAX_POSITIONEN_JE_ZEILE = 50;
    private static final String ZEITPUNKT = "yyyy-MM-dd'T'HH:mm:ss";

    private WerkstoffzeugnisDto() {
    }

    /**
     * @param seitenGesamt         {@code null} = keine PDF, z. B. ein Foto
     * @param nichtAufteilbarGrund fertiger Satz, {@code null} wenn aufteilbar
     * @param offeneSeiten         Seiten, die in keinem Teil stehen
     */
    public record Zeugnis(Long dokumentId, long version, Integer seitenGesamt, ZeugnisStand stand, boolean vonHand,
            String bearbeitetVon, @JsonFormat(pattern = ZEITPUNKT) LocalDateTime bearbeitetAm, boolean aufteilbar,
            String nichtAufteilbarGrund, List<Integer> offeneSeiten, String originalUrl, boolean darfBearbeiten,
            List<Teil> teile) {
    }

    /** @param seiten „1-2,4“, {@code null} = alle */
    public record Teil(Long id, int nr, String seiten, String bezeichnung, String art, boolean unsicher,
            String pdfUrl, List<Zeile> zeilen) {
    }

    /**
     * @param vonHand     von Hand eingetragen; nur dann lassen sich die Angaben ändern und löschen
     * @param platzhalter kein Material, nur der Name des Teils, damit er sich zuordnen lässt
     */
    public record Zeile(Long id, String bezeichnung, String werkstoff, String charge, String abmessung,
            String artikelnummer, BigDecimal menge, String einheit, boolean vonHand, boolean platzhalter, Zuordnung zuordnung) {
    }

    /**
     * @param stand       ZUGEORDNET, VORSCHLAG, OFFEN oder KEINE (von Hand gelöst)
     * @param herkunft    AUTOMATISCH, HAND oder {@code null}
     * @param vorschlaege nur bei VORSCHLAG, höchstens zehn, beste zuerst
     */
    public record Zuordnung(String stand, String herkunft, String von,
            @JsonFormat(pattern = ZEITPUNKT) LocalDateTime am, List<PositionRef> positionen,
            List<PositionRef> vorschlaege) {
    }

    public record PositionRef(Long positionId, Long dokumentId, LieferantDokumentTyp dokumentTyp,
            String dokumentNummer, int positionNr, String bezeichnung, String artikelnummer, String werkstoff,
            String abmessung, String charge, BigDecimal menge, String einheit) {
    }

    public record AufteilungEingabe(@NotNull Long version,
            @NotNull @Size(min = 1, max = MAX_TEILE, message = "Ein Zeugnis braucht zwischen einem und 60 Teilen.")
            List<@Valid @NotNull TeilEingabe> teile) {
    }

    /** @param id {@code null} = neuer Teil */
    public record TeilEingabe(@Positive Long id, String seiten,
            @Size(max = ZeugnisTeil.MAX_BEZEICHNUNG, message = "Der Name darf höchstens 500 Zeichen haben.")
            String bezeichnung,
            @Size(max = ZeugnisTeil.MAX_ART, message = "Die Art darf höchstens 20 Zeichen haben.") String art,
            @NotNull @Size(max = MAX_ZEILEN, message = "Ein Zeugnis hat höchstens 300 Zeilen.")
            List<@NotNull @Positive Long> zeilenIds) {
    }

    /** Material von Hand; die Längen folgen den Spalten von {@code zeugnis_zeile}. */
    public record ZeileEingabe(
            @NotBlank(message = "Bitte gib an, welches Material es ist.")
            @Size(max = 500, message = "Das Material darf höchstens 500 Zeichen haben.") String bezeichnung,
            @Size(max = 100, message = "Der Werkstoff darf höchstens 100 Zeichen haben.") String werkstoff,
            @Size(max = 100, message = "Die Charge darf höchstens 100 Zeichen haben.") String charge,
            @Size(max = 100, message = "Die Abmessung darf höchstens 100 Zeichen haben.") String abmessung,
            @Size(max = 64, message = "Die Artikelnummer darf höchstens 64 Zeichen haben.") String artikelnummer,
            @Positive(message = "Die Menge muss größer als 0 sein.")
            @Digits(integer = 12, fraction = 3, message = "Die Menge darf höchstens drei Nachkommastellen haben.")
            BigDecimal menge,
            @Size(max = 20, message = "Die Einheit darf höchstens 20 Zeichen haben.") String einheit) {
    }

    /** @param positionIds leer = gehört zu keiner Position */
    public record ZuordnungEingabe(@NotNull @Size(max = MAX_POSITIONEN_JE_ZEILE,
            message = "Eine Zeile kann zu höchstens 50 Positionen gehören.")
            List<@NotNull @Positive Long> positionIds) {
    }

    /**
     * @param offeneVorschlaege    Zeilen, die noch jemand bestätigen muss
     * @param positionenOhneZeugnis Warenpositionen dieses Projekts ohne Zeugnis; {@code null} ohne das Recht,
     *                              Rechnungen zu sehen
     * @param rechnungenNeuAufteilen Rechnungen dieses Projekts, deren Aufteilung nach erneutem Auslesen noch jemand
     *                              nachsehen muss
     */
    public record ProjektZeugnisse(Seite<ProjektZeugnis> zeugnisse, long offeneVorschlaege,
            Integer positionenOhneZeugnis, long rechnungenNeuAufteilen, boolean darfBearbeiten) {
    }

    /** Ein Teil, wie ihn der Projektordner zeigt; verschiedene Werte mehrerer Zeilen mit Komma verbunden. */
    public record ProjektZeugnis(Long teilId, Long dokumentId, String material, String werkstoff, String charge,
            String abmessung, String art, Long lieferantId, String lieferantName, BelegRef lieferschein,
            BelegRef rechnung, LocalDate datum, boolean vonHandHinzugefuegt, String hinzugefuegtVon,
            @JsonFormat(pattern = ZEITPUNKT) LocalDateTime hinzugefuegtAm, String pdfUrl) {
    }

    public record BelegRef(Long id, String nummer) {
    }

    public record OffenerVorschlag(Long dokumentId, Long lieferantId, String lieferantName, Zeile zeile) {
    }

    public record PositionOhneZeugnis(PositionRef position, String lieferantName) {
    }

    public record Suchtreffer(ProjektZeugnis zeugnis, boolean schonImProjekt) {
    }

    public record TeilHinzufuegen(@NotNull @Positive Long teilId) {
    }
}
