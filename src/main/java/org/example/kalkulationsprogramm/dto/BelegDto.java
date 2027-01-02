package org.example.kalkulationsprogramm.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs für das Beleg-Modul (Buchhaltung).
 */
public class BelegDto {

    private BelegDto() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Response {
        private Long id;
        private String belegKategorie;
        private String dokumentTyp;          // KI-Klassifikation: RECHNUNG, GUTSCHRIFT, ...
        private Boolean istUmbuchung;        // belegfreie Buchung (Privatentnahme, Kasse->Bank etc.)
        private String status;
        private String kiAnalyseStatus;
        private LocalDate belegDatum;
        private String belegNummer;
        private String beschreibung;
        private BigDecimal betragNetto;
        private BigDecimal betragBrutto;
        private BigDecimal mwstSatz;
        private String zahlungsart;
        private Long lieferantId;
        private String lieferantName;
        private Long sachkontoId;
        private String sachkontoBezeichnung;
        private String sachkontoNummer;
        private String sachkontoTyp;
        private String kiVorgeschlagenerLieferant;
        private BigDecimal kiConfidence;
        // KI-Agent-Vorschlag fuer das Sachkonto (aus DB-Liste gewaehlt)
        private Long kiVorgeschlagenerSachkontoId;
        private String kiVorgeschlagenerSachkontoBezeichnung;
        private BigDecimal kiKostenkontoConfidence;
        private String kiKostenkontoBegruendung;
        private String kiFehlerText;
        private String originalDateiname;
        private String mimeType;
        private LocalDateTime uploadDatum;
        private Long uploadedById;
        private String uploadedByName;
        private LocalDateTime validiertAm;
        private Long validiertVonId;
        private String validiertVonName;
        private String notiz;
        // Falls aus dem Beleg automatisch ein Eingangsrechnungs-Datensatz erzeugt wurde,
        // verweist dieses Feld auf die Eingangsrechnungs-ID (LieferantGeschaeftsdokument.id).
        private Long eingangsrechnungId;
        // Beleg-Aufteilung (VOLLSTAENDIG / TEILWEISE) und die per Checkbox-Auswahl
        // berechneten Firma-Summen. Bei VOLLSTAENDIG sind die betragFirma*-Felder null
        // und der Buchhalter liest die Standard-Betraege.
        private String aufteilungsModus;
        private BigDecimal betragFirmaNetto;
        private BigDecimal betragFirmaBrutto;
        private BigDecimal betragFirmaMwst;
        private List<PositionResponse> positionen;
        // Festschreibung (GoBD): sobald festgeschrieben, sperrt das Frontend
        // Datum, Betrag, MwSt, Art der Buchung, Zahlungsart, Verwendungszweck
        // und Belegnummer. Die Kontierung bleibt bedienbar.
        private Long laufendeNummer;
        private Boolean festgeschrieben;
        private LocalDateTime festgeschriebenAm;
        // Storno-Verweise in beide Richtungen, damit das Frontend an beiden
        // Zeilen zeigen kann, dass sie zusammengehoeren.
        private Long stornoFuerBelegId;
        private Long storniertDurchBelegId;
        private LocalDateTime storniertAm;
        private String stornoGrund;
        /** SHA-256 der Belegdatei – Nachweis, dass das Bild nicht ausgetauscht wurde. */
        private String dateiHash;
        // Kasse & Belege (V372): Herkunft, Gegenpartei und KI-Rohwerte der
        // Zahlungsart-/Betrags-/Datums-Erkennung, plus Bezahlt-Status der
        // verknuepften Ausgangsrechnung und Kontier-Vorschlaege
        // (Historie/Lieferant-Standard). Gefuellt wird das in Task 5.
        private String quelle;
        private String gegenpartei;
        private Long ausgangsrechnungId;
        private String kiZahlungsart;
        private LocalDate kiBelegdatum;
        private BigDecimal kiBetragBrutto;
        private String kiKostenkontoHinweis;
        /**
         * Zahlstand der eigenen Eingangsrechnung. Hat der Beleg keine, steht hier, was im Prüf-Fenster gewählt wurde;
         * null = dort wurde noch nichts gewählt. {@code eingangsrechnungId} ist dann null.
         */
        private Boolean eingangsrechnungBezahlt;
        private LocalDate eingangsrechnungBezahltAm;
        /** Vorbelegung für eine ungeprüfte Rechnung, die nicht bar ist; null, wenn offen, unbekannt oder schon gewählt. */
        private ZahlstandVorschlag zahlstandVorschlag;
        /** Papier, das es beim Lieferanten schon gab; null, wenn der Beleg kein Doppel ist, und in Listen. */
        private VorhandenesDokument vorhandenesDokument;
        private VorschlagDto vorschlagSachkonto;
        /**
         * Nur in der Antwort auf das Speichern (PUT), sonst null: OFFENE_POSTEN, BESTELLUNGEN, SCHON_VORHANDEN oder
         * UNVERAENDERT, siehe {@code service/beleg/BelegUebernahme}.
         */
        private String uebernahme;
        /** Nur in der Antwort auf das Storno: was danach zu prüfen ist, sonst null. */
        private String hinweis;
        /** Auf welcher Seite der Beleg liegt: KASSE (bar) oder BELEGE. */
        private String seite;
        /** Wohin er nach dem Prüfen gehört bzw. wo er steht, siehe {@code service/beleg/BelegPlatz}. */
        private String platz;
        /** Projekt oder Kostenstelle, egal ob am Beleg oder an seinem Lieferanten-Dokument; null = nicht zugeordnet. */
        private Zuordnung zuordnung;
        /** Später dazugekommene Dateien (unterschriebene Quittung); in Listen leer. */
        private List<Anhang> anhaenge;
    }

    /** @param anzahl Zahl der Anteile; bei mehr als einem sind die vier Felder davor {@code null} */
    public record Zuordnung(Long projektId, String projektName, Long kostenstelleId, String kostenstelleName,
                            int anzahl) {
    }

    /**
     * @param dokumentTyp Name aus {@code LieferantDokumentTyp}
     * @param bezahlt     Zahlstand dieses Dokuments; null bei Arten ohne Zahlung (z. B. Lieferschein)
     * @param bezahltAm   sein Zahldatum; null, wenn offen, unbekannt oder ohne Zahlung
     * @param offenWeil   warum es offen ist, obwohl der geprüfte Beleg bezahlt zeigt: BETRAG_WEICHT_AB, TEILS_PRIVAT
     *                    oder WIEDER_GEOEFFNET; null, wenn das nicht zutrifft oder der Grund nicht sicher ist
     */
    public record VorhandenesDokument(String dokumentTyp, String dokumentNummer, Boolean bezahlt, LocalDate bezahltAm,
                                      String offenWeil) {
    }

    /**
     * Mit diesem Zahlstand entstünde die Rechnung beim Prüfen, wenn niemand etwas anderes wählt.
     *
     * @param grund VORAUSKASSE (Lieferant mit „Zahlung im Voraus“) oder LAUT_RECHNUNG (Zahlungsart oder „bereits
     *              gezahlt“ auf der Rechnung)
     */
    public record ZahlstandVorschlag(boolean bezahlt, String grund) {
    }

    public record Anhang(Long id, String dateiname, String mimeType, LocalDateTime hochgeladenAm) {
    }

    /** Wie viele Belege noch zu prüfen sind; {@code bar} gehört zur Kasse, der Rest zu den Belegen. */
    public record AnzahlEingang(long bar, BigDecimal barSumme, long rechnungen, long bons) {
    }

    /** Projekt oder Kostenstelle mit 100 %. Beides leer nimmt die Zuordnung weg. */
    public record KostenZuordnung(Long projektId, Long kostenstelleId) {
    }

    /**
     * Ein Kontier-Vorschlag (Sachkonto oder Kostenstelle) fuer einen Beleg --
     * z.B. aus der KI-Analyse, aus der Buchungshistorie desselben Lieferanten
     * oder aus dem hinterlegten Standard-Sachkonto des Lieferanten.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VorschlagDto {
        private Long id;              // Sachkonto- bzw. Kostenstellen-ID
        private String nummer;        // nur beim Sachkonto gefuellt
        private String bezeichnung;
        private String quelle;        // "KI" | "HISTORIE" | "LIEFERANT_STANDARD"
        private String begruendung;   // ein Satz in Handwerker-Sprache
    }

    /**
     * Eine einzelne KI-extrahierte Beleg-Position fuer das Checkbox-UI am Handy.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PositionResponse {
        private Long id;
        private int sortierung;
        private String beschreibung;
        private BigDecimal menge;
        private String einheit;
        private BigDecimal einzelpreis;
        private BigDecimal betragNetto;
        private BigDecimal betragBrutto;
        private BigDecimal mwstSatz;
        private boolean istFuerFirma;
    }

    /**
     * Request des Mobile-Clients zum Speichern der Checkbox-Auswahl.
     * {@code firmaPositionIds} ist die vollstaendige Ist-Liste — alle nicht
     * enthaltenen Positionen werden auf {@code istFuerFirma=false} gesetzt.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PositionAuswahlRequest {
        private List<Long> firmaPositionIds;
    }

    /**
     * Request fuer den MwSt-Rechner ({@code POST /api/buchhaltung/mwst-rechner}).
     * Genau eines der drei Felder darf null sein — der Service rechnet es aus.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MwstRechnerRequest {
        private BigDecimal netto;
        private BigDecimal brutto;
        private BigDecimal satzProzent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MwstRechnerResponse {
        private BigDecimal netto;
        private BigDecimal brutto;
        private BigDecimal satzProzent;
        private BigDecimal mwstBetrag;
    }

    /**
     * Request-Body für die Validierung am PC. Alle Felder optional — nur das, was
     * der Buchhalter geändert hat, wird gesendet.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateRequest {
        // Zaehlt nur ohne zahlungsart: Sonst leitet der Server die Kategorie daraus ab.
        private String belegKategorie;
        private String status;
        private LocalDate belegDatum;
        private String belegNummer;
        private String beschreibung;
        private BigDecimal betragNetto;
        private BigDecimal betragBrutto;
        private BigDecimal mwstSatz;
        private String zahlungsart;
        // null = unveraendert, 0 oder negativ = Lieferant entfernen
        private Long lieferantId;
        // RECHNUNG, GUTSCHRIFT, LIEFERSCHEIN, ANGEBOT, AUFTRAGSBESTAETIGUNG, BELEG (Kassenbon) oder SONSTIG;
        // null = unveraendert
        private String dokumentTyp;
        private Long sachkontoId;
        private String notiz;
        // Wechsel zwischen VOLLSTAENDIG <-> TEILWEISE am PC moeglich, falls der
        // Buchhalter nachtraeglich umschwenkt (z.B. urspruenglich VOLLSTAENDIG
        // gescannt, jetzt doch nur Teile fuer Firma).
        private String aufteilungsModus;
        // "BEZAHLT"/"OFFEN" + Datum aus dem Pruef-Fenster; schlaegt immer die KI.
        // OFFEN braucht einen Lieferanten.
        private String zahlungsstatus;
        private LocalDate bezahltAm;
        // Nur bei Barausgaben. null = unveraendert, leeres Objekt = Zuordnung entfernen.
        private KostenZuordnung kostenZuordnung;
    }

    /**
     * Antwort von /api/buchhaltung/me/permissions — sagt dem Frontend, ob der
     * eingeloggte Mitarbeiter Belege scannen / sehen darf.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PermissionResponse {
        private boolean darfScannen;
        private boolean darfSehen;
    }

    /**
     * Eintrag im Kassenbuch (chronologisch). Saldo ist der laufende Bestand
     * NACH dieser Bewegung.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class KassenBewegung {
        private Long belegId;
        private LocalDate datum;
        private String kategorie;
        private String beschreibung;
        private String lieferantName;
        private BigDecimal betrag;          // signiert: + Einnahme, - Ausgabe/Privatentnahme
        private BigDecimal saldoNachher;
        /**
         * Dauerhafte, lückenlose Belegnummer aus dem Monatsabschluss. null =
         * der Monat ist noch offen. Ersetzt die früher im Frontend gezählte
         * Zeilennummer, die sich mit jedem Zeitraumwechsel verschoben hat.
         */
        private Long laufendeNummer;
        private Boolean festgeschrieben;
        private String sachkontoNummer;
        private String sachkontoBezeichnung;
        private String zahlungsart;
        private BigDecimal mwstSatz;
        private BigDecimal mwstBetrag;
        /** Diese Zeile ist die Gegenbuchung zu jener Beleg-ID. */
        private Long stornoFuerBelegId;
        /** Diese Zeile wurde durch jene Beleg-ID aufgehoben. */
        private Long storniertDurchBelegId;
    }

    /**
     * Eine Zeile fuer den Steuerberater-Beleg-Export (Issue #58).
     *
     * Pro Beleg ein Eintrag — bei {@code aufteilungsModus=TEILWEISE} stehen in
     * {@code betragNetto/Brutto/Mwst} die Firma-Anteile, nicht die Gesamt-
     * Belegsummen. Das Frontend rendert daraus eine HTML-Tabelle, die der
     * Buchhalter im E-Mail-Modal noch editieren kann. Beleg-PDFs werden NICHT
     * mitgeschickt — der Steuerberater hat die physischen Belege bereits;
     * Spalte {@code belegNummer} ist die Referenz dafuer.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SteuerberaterExportEntry {
        private Long belegId;
        private LocalDate belegDatum;
        private String belegNummer;
        private String lieferantName;
        private String belegKategorie;
        private String dokumentTyp;
        private String sachkontoNummer;
        private String sachkontoBezeichnung;
        // Bei TEILWEISE: Firma-Anteil. Bei VOLLSTAENDIG: Gesamtsumme.
        private BigDecimal betragNetto;
        private BigDecimal betragBrutto;
        private BigDecimal betragMwst;
        private BigDecimal mwstSatz;
        private String notiz;
        private String beschreibung;
        // Nur gesetzt bei TEILWEISE — gibt dem Steuerberater den Hinweis, dass
        // hier nur ein Teil betrieblich war + die Gesamt-Brutto-Summe des
        // Original-Belegs zum Abgleich mit dem physisch vorliegenden Beleg.
        private String aufteilungsModus;
        private BigDecimal gesamtBruttoOriginal;
        private Integer anzahlPositionenGesamt;
        private Integer anzahlPositionenFirma;
        // Kurztext mit den gewaehlten Position-Beschreibungen (max ~3),
        // damit der Steuerberater nicht jeden Beleg manuell aufschluesseln muss.
        private String positionenHinweis;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class KassenbuchResponse {
        private BigDecimal saldoStart;
        private BigDecimal saldoEnde;
        private BigDecimal summeEinnahmen;
        private BigDecimal summeAusgaben;
        private BigDecimal summePrivatentnahmen;
        private BigDecimal summePrivateinlagen;
        private List<KassenBewegung> bewegungen;
        /**
         * Letzter abgeschlossener Monat als "JJJJ-MM" – bis hierhin ist alles
         * festgeschrieben. null = es wurde noch nie ein Monat abgeschlossen.
         */
        private String letzterAbschluss;
        /** Wie viele Bewegungen im Zeitraum noch offen (änderbar) sind. */
        private int offeneBewegungen;
    }

    /**
     * Request zur Erfassung einer Umbuchung OHNE Beleg-Datei.
     *
     * Use-Cases:
     *  - Privatentnahme (Bargeld aus Kasse, kein Beleg vorhanden)
     *  - Umbuchung Kasse -> Bank
     *  - Privat -> Firma
     *  - Geldeingang auf Konto (ohne Bankauszug-Scan)
     *
     * Pflichtfelder: belegKategorie + betragBrutto + belegDatum.
     * Die Kategorie muss eine Kassen-Bewegungskategorie sein
     * (KASSE_EINNAHME|KASSE_AUSGABE|PRIVATENTNAHME|PRIVATEINLAGE|BANK|KREDITKARTE) — eine
     * Eingangsrechnung kann nicht als Umbuchung erfasst werden, weil das
     * weder GoBD- noch DSGVO-konform waere (es waere dann eine Buchung ohne
     * Originalbeleg, die als Rechnung in die Buchhaltung einfliesst).
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UmbuchungCreateRequest {
        private String belegKategorie;
        private LocalDate belegDatum;
        private BigDecimal betragBrutto;
        private String beschreibung;
        private String zahlungsart;
        private Long sachkontoId;
        private String notiz;
    }
}
