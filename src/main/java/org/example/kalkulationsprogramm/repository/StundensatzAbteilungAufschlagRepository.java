package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.StundensatzAbteilungAufschlag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StundensatzAbteilungAufschlagRepository extends JpaRepository<StundensatzAbteilungAufschlag, Long> {

    @Query("SELECT a FROM StundensatzAbteilungAufschlag a JOIN FETCH a.abteilung WHERE a.jahr = :jahr")
    List<StundensatzAbteilungAufschlag> findByJahr(@Param("jahr") Integer jahr);

    @Modifying
    @Query("DELETE FROM StundensatzAbteilungAufschlag a WHERE a.jahr = :jahr")
    void loescheJahr(@Param("jahr") Integer jahr);
}
