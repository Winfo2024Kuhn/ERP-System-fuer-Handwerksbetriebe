package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BwaUploadRepository extends JpaRepository<BwaUpload, Long> {

    @Query("SELECT DISTINCT b.jahr FROM BwaUpload b ORDER BY b.jahr DESC")
    List<Integer> findJahre();

    /**
     * BWAs eines Jahres: neuester Monat zuerst (Jahreswerte ohne Monat zuletzt), je Monat die
     * Summen- und Saldenliste vor der Auswertung, dann die neueste zuerst. Höchstens eine Handvoll
     * je Jahr (2 Dateien × 12 Monate + Jahresabschluss), deshalb ohne Seitenschnitt.
     */
    @Query("SELECT b FROM BwaUpload b LEFT JOIN FETCH b.steuerberater WHERE b.jahr = :jahr "
            + "ORDER BY b.monat DESC NULLS LAST, "
            + "CASE WHEN b.dokumentArt = org.example.kalkulationsprogramm.domain.BwaDokumentArt.SUMMEN_SALDEN "
            + "THEN 0 ELSE 1 END, b.id DESC")
    List<BwaUpload> findByJahrSortiert(@Param("jahr") Integer jahr);

    @Query("SELECT b FROM BwaUpload b LEFT JOIN FETCH b.steuerberater LEFT JOIN FETCH b.positionen WHERE b.id = :id")
    Optional<BwaUpload> findMitPositionen(@Param("id") Long id);

    /** Zählende BWAs (Summen- und Saldenliste mit mindestens einer Zeile) eines Jahres, neueste zuerst. */
    @Query("SELECT b FROM BwaUpload b WHERE b.jahr = :jahr "
            + "AND b.dokumentArt = org.example.kalkulationsprogramm.domain.BwaDokumentArt.SUMMEN_SALDEN "
            + "AND EXISTS (SELECT 1 FROM BwaPosition p WHERE p.bwaUpload = b) "
            + "ORDER BY b.id DESC")
    List<BwaUpload> findZaehlendeMitZeilen(@Param("jahr") Integer jahr);

    /**
     * Neueste Auswertung eines Jahres mit gelesenem Ergebnis vor Steuern: höchster Monat
     * (Jahreswerte ohne Monat zählen als Dezember), dann die neueste. Aufruf mit {@code PageRequest.of(0, 1)}.
     */
    @Query("SELECT b FROM BwaUpload b WHERE b.jahr = :jahr "
            + "AND b.dokumentArt = org.example.kalkulationsprogramm.domain.BwaDokumentArt.AUSWERTUNG "
            + "AND b.ergebnisVorSteuernKumuliert IS NOT NULL "
            + "ORDER BY COALESCE(b.monat, 12) DESC, b.id DESC")
    List<BwaUpload> findNeuesteAuswertungMitErgebnis(@Param("jahr") Integer jahr, Pageable seite);

    boolean existsByJahrAndMonatAndDokumentArt(Integer jahr, Integer monat, BwaDokumentArt dokumentArt);

    boolean existsByJahrAndMonatIsNullAndDokumentArt(Integer jahr, BwaDokumentArt dokumentArt);

    boolean existsByJahrAndMonatAndDokumentArtAndIdNot(Integer jahr, Integer monat, BwaDokumentArt dokumentArt, Long id);

    boolean existsByJahrAndMonatIsNullAndDokumentArtAndIdNot(Integer jahr, BwaDokumentArt dokumentArt, Long id);

    boolean existsBySourceEmailIdAndOriginalDateiname(Long emailId, String originalDateiname);

    /**
     * Altbestand: noch nie gelesene BWAs mit Datei (Nachlauf beim Start, nur lokal). Auswertungen
     * gehören auch dazu, wenn sie schon gelesen sind, aber {@code analyseDatum} zurückgesetzt wurde
     * (V462: Ergebnis vor Steuern einmal nachlesen).
     */
    @Query("SELECT b.id FROM BwaUpload b WHERE b.analyseDatum IS NULL "
            + "AND b.herkunft <> org.example.kalkulationsprogramm.domain.BwaHerkunft.HAND "
            + "AND (b.leseQuelle IS NULL "
            + "OR b.dokumentArt = org.example.kalkulationsprogramm.domain.BwaDokumentArt.AUSWERTUNG) "
            + "ORDER BY b.id ASC")
    List<Long> findIdsZumNachlesen(Pageable seite);
}
