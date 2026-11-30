package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.StundensatzGemeinkostenEigen;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StundensatzGemeinkostenEigenRepository extends JpaRepository<StundensatzGemeinkostenEigen, Long> {

    List<StundensatzGemeinkostenEigen> findByJahr(Integer jahr);

    Optional<StundensatzGemeinkostenEigen> findByJahrAndSchluessel(Integer jahr, String schluessel);
}
