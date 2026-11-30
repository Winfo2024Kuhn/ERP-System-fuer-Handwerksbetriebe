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

    boolean existsByJahrAndMonatAndDokumentArt(Integer jahr, Integer monat, BwaDokumentArt dokumentArt);

    boolean existsByJahrAndMonatIsNullAndDokumentArt(Integer jahr, BwaDokumentArt dokumentArt);

    boolean existsByJahrAndMonatAndDokumentArtAndIdNot(Integer jahr, Integer monat, BwaDokumentArt dokumentArt, Long id);

    boolean existsByJahrAndMonatIsNullAndDokumentArtAndIdNot(Integer jahr, BwaDokumentArt dokumentArt, Long id);

    boolean existsBySourceEmailIdAndOriginalDateiname(Long emailId, String originalDateiname);

    /** Altbestand: noch nie gelesene BWAs mit Datei (Nachlauf beim Start, nur lokal). */
    @Query("SELECT b.id FROM BwaUpload b WHERE b.leseQuelle IS NULL AND b.analyseDatum IS NULL "
            + "AND b.herkunft <> org.example.kalkulationsprogramm.domain.BwaHerkunft.HAND ORDER BY b.id ASC")
    List<Long> findIdsZumNachlesen(Pageable seite);
}
