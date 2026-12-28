package org.example.kalkulationsprogramm.repository;

import java.time.Instant;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AnfrageZugangMail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnfrageZugangMailRepository extends JpaRepository<AnfrageZugangMail, Long> {

    List<AnfrageZugangMail> findByAnfrageId(Long anfrageId);

    List<AnfrageZugangMail> findTop20ByNaechsterVersuchLessThanEqualOrderByNaechsterVersuchAscIdAsc(Instant jetzt);

    @Modifying
    @Query("DELETE FROM AnfrageZugangMail m WHERE m.anfrageId = :anfrageId AND lower(m.email) = lower(:email)")
    int loesche(@Param("anfrageId") Long anfrageId, @Param("email") String email);

    /** In allen Anfragen: Der Freigabe-Dienst kennt nur die Adresse, nicht die Anfrage. */
    @Modifying
    @Query("DELETE FROM AnfrageZugangMail m WHERE lower(m.email) = lower(:email)")
    int loescheAlleAn(@Param("email") String email);

    @Modifying
    @Query("DELETE FROM AnfrageZugangMail m WHERE m.anfrageId IN (SELECT a.id FROM Anfrage a WHERE a.kunde.id = :kundeId)")
    int loescheAlleVonKunde(@Param("kundeId") Long kundeId);
}
