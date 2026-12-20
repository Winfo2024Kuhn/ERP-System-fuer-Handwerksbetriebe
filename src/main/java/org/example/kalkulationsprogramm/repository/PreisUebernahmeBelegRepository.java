package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Gespeicherte Belege und Positionen fuer die Preisuebernahme ohne neue Analyse
 * ({@code service/preisuebernahme/}): Nachlauf ab einem Stichtag und die Belege zu einer neu
 * zugeordneten Artikelnummer. Immer aelteste Belege zuerst (Belegdatum, dann ID), damit am Ende der
 * neueste Preis stehen bleibt. Belege ohne Belegdatum fehlen, die Preisuebernahme wuerde sie ohnehin
 * ueberspringen.
 */
public interface PreisUebernahmeBelegRepository extends Repository<LieferantDokument, Long> {

    /** Belege der Typen {@code typen}, eingegangen ab {@code ab}, seitenweise. */
    @Query("SELECT d.id FROM LieferantDokument d JOIN d.geschaeftsdaten gd "
            + "WHERE d.typ IN :typen AND d.uploadDatum >= :ab AND gd.dokumentDatum IS NOT NULL "
            + "ORDER BY gd.dokumentDatum ASC NULLS FIRST, d.id ASC")
    List<Long> findeBelegeAb(@Param("typen") Collection<LieferantDokumentTyp> typen,
            @Param("ab") LocalDateTime ab, Pageable seite);

    /**
     * Belege eines Lieferanten, die eine Position mit dieser Artikelnummer fuehren.
     *
     * @param schluessel Artikelnummer getrimmt und in Grossbuchstaben (wie {@code PreisUebernahmeService})
     */
    @Query("SELECT d.id FROM LieferantDokument d JOIN d.geschaeftsdaten gd "
            + "WHERE d.lieferant.id = :lieferantId AND d.typ IN :typen AND gd.dokumentDatum IS NOT NULL "
            + "AND EXISTS (SELECT p.id FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument = gd "
            + "AND UPPER(TRIM(p.externeArtikelnummer)) = :schluessel) "
            + "ORDER BY gd.dokumentDatum ASC NULLS FIRST, d.id ASC")
    List<Long> findeBelegeMitArtikelnummer(@Param("lieferantId") Long lieferantId,
            @Param("typen") Collection<LieferantDokumentTyp> typen, @Param("schluessel") String schluessel,
            Pageable seite);

    /** Positionen eines Belegs in Belegreihenfolge, ohne Projekt- und Bezugsdaten. */
    @Query("SELECT p FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id = :dokumentId "
            + "ORDER BY p.positionNr")
    List<LieferantDokumentPosition> findePositionen(@Param("dokumentId") Long dokumentId);
}
