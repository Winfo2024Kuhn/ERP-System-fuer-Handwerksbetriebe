package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Ansprechpartner der Kunden. Gesperrte und anonymisierte Kunden haben keine mehr; die Suchen und
 * Verzeichnisse schließen sie zusätzlich ausdrücklich aus.
 */
public interface KundeAnsprechpartnerRepository extends JpaRepository<KundeAnsprechpartner, Long> {

    /**
     * Ansprechpartner eines Kunden: Hauptansprechpartner zuerst, dann Nachname, Vorname (leer zuerst) ohne
     * Groß-/Kleinschreibung, zuletzt ID; die Obergrenze kommt über {@code seite}.
     */
    @Query("SELECT a FROM KundeAnsprechpartner a WHERE a.kunde.id = :kundeId "
            + "ORDER BY a.hauptansprechpartner DESC, lower(a.nachname) ASC, lower(a.vorname) ASC NULLS FIRST, a.id ASC")
    List<KundeAnsprechpartner> findeFuerKunde(@Param("kundeId") Long kundeId, Pageable seite);

    /**
     * Ansprechpartner mehrerer Kunden in einer Abfrage. Die Obergrenze aus {@code seite} gilt für alle Kunden
     * zusammen; die Hauptansprechpartner kommen deshalb zuerst, damit weitere Personen sie nie verdrängen.
     */
    @Query("SELECT a FROM KundeAnsprechpartner a WHERE a.kunde.id IN :kundeIds "
            + "ORDER BY a.hauptansprechpartner DESC, a.kunde.id ASC, a.id ASC")
    List<KundeAnsprechpartner> findeFuerKunden(@Param("kundeIds") Collection<Long> kundeIds, Pageable seite);

    Optional<KundeAnsprechpartner> findByIdAndKundeId(Long id, Long kundeId);

    /** Höchstens einer (Teilindex {@code uk_kunde_hauptansprechpartner}). */
    List<KundeAnsprechpartner> findByKundeIdAndHauptansprechpartnerTrue(Long kundeId);

    long countByKundeId(Long kundeId);

    @Modifying
    @Query("DELETE FROM KundeAnsprechpartner a WHERE a.kunde.id = :kundeId")
    int loescheAlleVonKunde(@Param("kundeId") Long kundeId);

    /**
     * Empfänger-Vorschläge im E-Mail-Center: Ansprechpartner mit E-Mail, deren Vorname, Nachname,
     * „Vorname Nachname“, E-Mail, Aufgabe, Kundenname oder Kundennummer das Muster enthält (ohne Groß/Klein,
     * Muster aus {@code LikeMuster.enthaelt}). Sortiert nach Kunde, dann Person; die Obergrenze kommt über {@code seite}.
     */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.AnsprechpartnerTreffer("
            + "a.id, a.vorname, a.nachname, a.aufgabe, a.email, k.name) "
            + "FROM KundeAnsprechpartner a JOIN a.kunde k "
            + "WHERE k.gesperrtAm IS NULL AND k.anonymisiertAm IS NULL AND a.email IS NOT NULL AND trim(a.email) <> '' "
            + "AND (lower(a.vorname) LIKE :muster ESCAPE '\\' OR lower(a.nachname) LIKE :muster ESCAPE '\\' "
            + "OR lower(concat(coalesce(a.vorname, ''), ' ', a.nachname)) LIKE :muster ESCAPE '\\' "
            + "OR lower(a.email) LIKE :muster ESCAPE '\\' OR lower(a.aufgabe) LIKE :muster ESCAPE '\\' "
            + "OR lower(k.name) LIKE :muster ESCAPE '\\' OR lower(k.kundennummer) LIKE :muster ESCAPE '\\') "
            + "ORDER BY lower(k.name) ASC, k.id ASC, a.hauptansprechpartner DESC, lower(a.nachname) ASC, "
            + "lower(a.vorname) ASC NULLS FIRST, a.id ASC")
    List<AnsprechpartnerTreffer> sucheKontakte(@Param("muster") String muster, Pageable seite);

    /**
     * Nummern für die Anruferkennung – sie zählen zum Kunden: je Zeile
     * {@code [kundeId, name, kundennummer, ort, telefon, mobiltelefon, vorname, nachname]}.
     */
    @Query("SELECT k.id, k.name, k.kundennummer, k.ort, a.telefon, a.mobiltelefon, a.vorname, a.nachname "
            + "FROM KundeAnsprechpartner a JOIN a.kunde k WHERE k.gesperrtAm IS NULL AND k.anonymisiertAm IS NULL "
            + "AND ((a.telefon IS NOT NULL AND a.telefon <> '') OR (a.mobiltelefon IS NOT NULL AND a.mobiltelefon <> ''))")
    List<Object[]> findeTelefonverzeichnis();

    /**
     * Ansprechpartner mit Nummer für das FRITZ!Box-Telefonbuch: je Zeile
     * {@code [id, vorname, nachname, telefon, mobiltelefon, kundenname]}.
     */
    @Query("SELECT a.id, a.vorname, a.nachname, a.telefon, a.mobiltelefon, k.name "
            + "FROM KundeAnsprechpartner a JOIN a.kunde k WHERE k.gesperrtAm IS NULL AND k.anonymisiertAm IS NULL "
            + "AND ((a.telefon IS NOT NULL AND a.telefon <> '') OR (a.mobiltelefon IS NOT NULL AND a.mobiltelefon <> ''))")
    List<Object[]> findeFuerTelefonbuch();
}
