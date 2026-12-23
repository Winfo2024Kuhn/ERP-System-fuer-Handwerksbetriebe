package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Kategorie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface KategorieRepository extends JpaRepository<Kategorie, Integer> {

    List<Kategorie> findByParentKategorieIsNull();

    List<Kategorie> findByParentKategorie_Id(Integer parentId);

    boolean existsByParentKategorie_Id(Integer parentId);

    /** Alle Kategorien, je mit ihrem eigenen Aufschlag (leer = keiner) in einer Abfrage; {@code findAll()} würde die typischen Rollen je Kategorie einzeln nachladen. */
    @Query("SELECT new org.example.kalkulationsprogramm.repository.KategorieAufschlagZeile("
            + "k.id, eltern.id, k.beschreibung, k.verkaufsaufschlagProzent) FROM Kategorie k LEFT JOIN k.parentKategorie eltern")
    List<KategorieAufschlagZeile> findAlleAufschlagZeilen();
}
