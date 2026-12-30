package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LieferantDokumentErsetzungRepository extends JpaRepository<LieferantDokumentErsetzung, Long> {

    Optional<LieferantDokumentErsetzung> findByAltDokumentIdAndEntscheidung(Long altDokumentId,
            ErsetzungsEntscheidung entscheidung);

    Optional<LieferantDokumentErsetzung> findByNeuDokumentIdAndAltDokumentId(Long neuDokumentId, Long altDokumentId);

    /** Alle Antworten, bei denen einer der Belege der ältere ist, auch „beide gelten“. */
    List<LieferantDokumentErsetzung> findByAltDokumentIdIn(Collection<Long> altDokumentIds);

    /** Alle Antworten, an denen einer der Belege beteiligt ist. */
    @Query("SELECT e FROM LieferantDokumentErsetzung e "
            + "WHERE e.altDokumentId IN :ids OR e.neuDokumentId IN :ids")
    List<LieferantDokumentErsetzung> findeZuDokumenten(@Param("ids") Collection<Long> ids);

    @Query("SELECT e FROM LieferantDokumentErsetzung e WHERE e.altDokumentId IN :ids "
            + "AND e.entscheidung = org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung.NEUE_VERSION")
    List<LieferantDokumentErsetzung> findeBestaetigte(@Param("ids") Collection<Long> ids);

    /** Bestätigte Ersetzungen dieser Belege, alt → neu, in einer Abfrage. */
    default Map<Long, Long> bestaetigte(Collection<Long> altDokumentIds) {
        return altDokumentIds.isEmpty() ? Map.of() : altZuNeu(findeBestaetigte(altDokumentIds));
    }

    /** Nur die bestätigten aus einer schon geladenen Liste, alt → neu. */
    static Map<Long, Long> altZuNeu(Collection<LieferantDokumentErsetzung> antworten) {
        return antworten.stream().filter(e -> e.getEntscheidung() == ErsetzungsEntscheidung.NEUE_VERSION)
                .collect(Collectors.toMap(LieferantDokumentErsetzung::getAltDokumentId,
                        LieferantDokumentErsetzung::getNeuDokumentId, (a, b) -> a));
    }

    /** Löscht die bestätigte Ersetzung eines Paars, egal in welcher Richtung. Ein „beide gelten“ bleibt. */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("DELETE FROM LieferantDokumentErsetzung e "
            + "WHERE e.entscheidung = org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung.NEUE_VERSION "
            + "AND ((e.neuDokumentId = :a AND e.altDokumentId = :b) OR (e.neuDokumentId = :b AND e.altDokumentId = :a))")
    int loescheBestaetigung(@Param("a") Long a, @Param("b") Long b);
}
