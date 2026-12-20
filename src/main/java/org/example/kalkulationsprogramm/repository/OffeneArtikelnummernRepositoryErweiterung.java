package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/**
 * „Neue Artikelnummern“ eines Lieferanten: Nummern aus Rechnungen, Angeboten und Auftragsbestätigungen,
 * zu denen der Lieferant keinen aktuellen Preisstand führt und die nicht ausgeblendet sind. Filter,
 * Gruppierung je Nummer, Sortierung und Seitenschnitt laufen in der Datenbank (natives SQL wegen
 * {@code ROW_NUMBER()}), alle Werte als Named-Params.
 *
 * <p>„Offen“ heißt: Warenposition ({@code positions_art = 'WARE'}) eines Belegs dieses Lieferanten vom Typ
 * RECHNUNG, ANGEBOT oder AUFTRAGSBESTAETIGUNG, Nummer nicht leer, Einzelpreis über 0, keine aktuelle
 * {@code lieferanten_artikel_preise}-Zeile dieses Lieferanten mit derselben Nummer und kein Eintrag in
 * {@code lieferant_artikelnummer_ignoriert}. Verglichen wird getrimmt und in Großbuchstaben – derselbe
 * Schlüssel wie beim Preisabgleich ({@code PreisUebernahmeService}).
 *
 * <p><b>Rechte:</b> {@code typen} sind die Belegarten, die der Aufrufer sehen darf; gezählt wird nur deren
 * Schnittmenge mit den Preis-Belegarten ({@code PreisQuellen.PREIS_TYPEN}). Leer = nichts offen.
 */
public interface OffeneArtikelnummernRepositoryErweiterung {

    /** Eine Seite, neuestes Belegdatum zuerst (ohne Datum zuletzt), dann Nummer aufsteigend. */
    List<OffeneArtikelnummerZeile> offeneSeite(Long lieferantId, Set<LieferantDokumentTyp> typen, int ab, int anzahl);

    /** Anzahl offener Nummern (gleiche Bedingung wie {@link #offeneSeite}). */
    long anzahlOffene(Long lieferantId, Set<LieferantDokumentTyp> typen);

    /** @param schluessel Nummer getrimmt und in Großbuchstaben */
    boolean istOffen(Long lieferantId, Set<LieferantDokumentTyp> typen, String schluessel);

    /**
     * Blendet die Nummer aus; idempotent (ein zweiter Aufruf ändert nichts).
     *
     * @param schluessel Nummer getrimmt und in Großbuchstaben
     */
    void ignoriere(Long lieferantId, String schluessel, LocalDateTime jetzt);
}
