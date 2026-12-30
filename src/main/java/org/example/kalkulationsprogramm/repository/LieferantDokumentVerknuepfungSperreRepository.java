package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LieferantDokumentVerknuepfungSperreRepository extends
        JpaRepository<LieferantDokumentVerknuepfungSperre, LieferantDokumentVerknuepfungSperre.Schluessel> {

    /**
     * Sperren, deren Nachfolger-Dokument zum Lieferanten gehört. Der Abgleich
     * vergleicht nur Dokumente desselben Lieferanten – mehr braucht er nicht.
     */
    @Query("SELECT s FROM LieferantDokumentVerknuepfungSperre s, LieferantDokument d "
            + "WHERE d.id = s.dokumentId AND d.lieferant.id = :lieferantId")
    List<LieferantDokumentVerknuepfungSperre> findByLieferantId(@Param("lieferantId") Long lieferantId);

    /** Alle Sperren, an denen das Dokument beteiligt ist – in beiden Richtungen. */
    @Query("SELECT s FROM LieferantDokumentVerknuepfungSperre s WHERE s.dokumentId = :id OR s.verknuepftId = :id")
    List<LieferantDokumentVerknuepfungSperre> findByBeteiligtemDokument(@Param("id") Long id);

    /** Von Hand gelöste Paare, bei denen beide Belege in der Liste stehen. */
    @Query("SELECT s FROM LieferantDokumentVerknuepfungSperre s WHERE s.dokumentId IN :ids AND s.verknuepftId IN :ids")
    List<LieferantDokumentVerknuepfungSperre> findeZwischen(@Param("ids") Collection<Long> ids);

    /** Von Hand gelöste Paare, an denen eines der Dokumente beteiligt ist, in beiden Richtungen. */
    @Query("SELECT s FROM LieferantDokumentVerknuepfungSperre s WHERE s.dokumentId IN :ids OR s.verknuepftId IN :ids")
    List<LieferantDokumentVerknuepfungSperre> findeZuDokumenten(@Param("ids") Collection<Long> ids);

    /** Hebt die Sperre eines Paares auf, egal in welcher Richtung sie gespeichert ist. */
    @Modifying
    @Query("DELETE FROM LieferantDokumentVerknuepfungSperre s "
            + "WHERE (s.dokumentId = :a AND s.verknuepftId = :b) OR (s.dokumentId = :b AND s.verknuepftId = :a)")
    int loeschePaar(@Param("a") Long a, @Param("b") Long b);
}
