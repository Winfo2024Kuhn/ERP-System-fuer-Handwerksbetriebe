package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailAbsenderRepository extends JpaRepository<EmailAbsender, Long> {

    List<EmailAbsender> findAllByOrderBySortierungAscIdAsc();

    /** Nur die Adressen aller eigenen Postfächer (auch inaktiver) – für {@code EigeneMailDomains}. */
    @Query("SELECT p.emailAdresse FROM EmailAbsender p")
    List<String> findeAlleAdressen();

    List<EmailAbsender> findByAktivTrueOrderBySortierungAscIdAsc();

    Optional<EmailAbsender> findFirstByAktivTrueOrderBySortierungAscIdAsc();

    Optional<EmailAbsender> findByEmailAdresseIgnoreCase(String emailAdresse);

    /** Wie {@link #findByEmailAdresseIgnoreCase}, aber robust gegen Adressen, die sich nur in Groß-/Kleinschreibung unterscheiden. */
    boolean existsByEmailAdresseIgnoreCase(String emailAdresse);

    /** Ist die Adresse der Login (Benutzername) eines Postfachs? */
    boolean existsByBenutzernameIgnoreCase(String benutzername);

    Optional<EmailAbsender> findFirstByHauptpostfachTrueOrderByIdAsc();

    Optional<EmailAbsender> findFirstByFuerGeschaeftsdokumenteTrueAndAktivTrueOrderByIdAsc();

    List<EmailAbsender> findByHauptpostfachTrue();

    List<EmailAbsender> findByFuerGeschaeftsdokumenteTrue();

    /** Nur die beiden Anzeige-Spalten des Spam-Abgleichs – überschreibt keine gleichzeitige Änderung im Dialog. */
    @Modifying
    @Query("UPDATE EmailAbsender p SET p.spamOrdnerErkannt = :ordner, p.spamAbgleichFehler = :fehler WHERE p.id = :id")
    int merkeSpamAbgleich(@Param("id") Long id, @Param("ordner") String ordner, @Param("fehler") String fehler);

    /** Postfächer, die dem Benutzer einzeln freigegeben sind (unabhängig von „für alle sichtbar“). */
    @Query("SELECT DISTINCT p.id FROM EmailAbsender p JOIN p.sichtbarFuerBenutzer b WHERE b.id = :benutzerId")
    List<Long> findIdsFreigegebenFuerBenutzer(@Param("benutzerId") Long benutzerId);

    /** Postfächer, die mindestens einer der Abteilungen freigegeben sind. */
    @Query("SELECT DISTINCT p.id FROM EmailAbsender p JOIN p.sichtbarFuerAbteilungen a WHERE a.id IN :abteilungIds")
    List<Long> findIdsFreigegebenFuerAbteilungen(@Param("abteilungIds") Collection<Long> abteilungIds);
}
