package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.MinijobGrenze;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MinijobGrenzeRepository extends JpaRepository<MinijobGrenze, Long> {

    /** Alle Grenzen, neueste zuerst (wenige Zeilen: eine je Gesetzesänderung). */
    List<MinijobGrenze> findAllByOrderByGueltigAbDesc();

    /** Die am Stichtag gültige Grenze: jüngster Eintrag mit gueltig_ab &lt;= stichtag. */
    Optional<MinijobGrenze> findFirstByGueltigAbLessThanEqualOrderByGueltigAbDesc(LocalDate stichtag);

    Optional<MinijobGrenze> findByGueltigAb(LocalDate gueltigAb);
}
