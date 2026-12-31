package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

public interface ZeugnisAufteilungRepository extends JpaRepository<ZeugnisAufteilung, Long> {

    /**
     * Sperrt das Zeugnis für jede Änderung an Teilen, Zeilen und Entscheidungen, immer als letzte Sperre. Wartet
     * höchstens fünf Sekunden, sonst {@code PessimisticLockingFailureException}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT a FROM ZeugnisAufteilung a WHERE a.dokumentId = :dokumentId")
    Optional<ZeugnisAufteilung> sperre(@Param("dokumentId") Long dokumentId);

    /**
     * Sperrt das Dokument, bevor seine erste Aufteilung angelegt wird: Legen zwei gleichzeitig an, wartet der zweite
     * und findet die des ersten. Immer vor {@link #sperre}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT d FROM LieferantDokument d WHERE d.id = :dokumentId "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS")
    Optional<LieferantDokument> sperreZeugnisDokument(@Param("dokumentId") Long dokumentId);

    /** Mit Dokument, Lieferant und Bearbeiter; leer, wenn das Dokument kein Werkstoffzeugnis (mehr) ist. */
    @Query("SELECT a FROM ZeugnisAufteilung a JOIN FETCH a.dokument d JOIN FETCH d.lieferant "
            + "LEFT JOIN FETCH d.geschaeftsdaten LEFT JOIN FETCH a.bearbeitetVon WHERE a.dokumentId = :dokumentId "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS")
    Optional<ZeugnisAufteilung> findeZeugnis(@Param("dokumentId") Long dokumentId);

    String ZU_PRUEFEN = "WHERE a.vonHand = false AND d.zeugnisAufteilen = true AND d.ausgeblendet = false "
            + "AND d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS "
            + "AND (a.stand IN (org.example.kalkulationsprogramm.domain.ZeugnisStand.NICHT_GELESEN, "
            + "org.example.kalkulationsprogramm.domain.ZeugnisStand.PRUEFEN) "
            + "OR (a.stand = org.example.kalkulationsprogramm.domain.ZeugnisStand.WIRD_GELESEN "
            + "AND a.laufSeit < :abgebrochenVor))";

    /**
     * Neue Zeugnisse, bei denen Auslesen oder Aufteilen nicht geklappt hat und die noch niemand von Hand bearbeitet
     * hat, neueste zuerst.
     *
     * @param abgebrochenVor ein früher begonnener Lauf gilt als gescheitert ({@code ZeugnisAufteilung.geltenderStand})
     */
    @Query(value = "SELECT a FROM ZeugnisAufteilung a JOIN FETCH a.dokument d JOIN FETCH d.lieferant "
            + "LEFT JOIN FETCH d.geschaeftsdaten LEFT JOIN FETCH d.attachment " + ZU_PRUEFEN
            + " ORDER BY COALESCE(a.laufSeit, d.uploadDatum) DESC, a.dokumentId DESC",
            countQuery = "SELECT COUNT(a) FROM ZeugnisAufteilung a JOIN a.dokument d " + ZU_PRUEFEN)
    Page<ZeugnisAufteilung> findeZuPruefende(@Param("abgebrochenVor") LocalDateTime abgebrochenVor, Pageable seite);

    /** Angeforderte Läufe, die noch nicht begonnen haben, älteste zuerst. */
    @Query("SELECT a FROM ZeugnisAufteilung a WHERE a.vonHand = false AND a.laufSeit IS NULL "
            + "AND a.stand = org.example.kalkulationsprogramm.domain.ZeugnisStand.WIRD_GELESEN ORDER BY a.dokumentId")
    List<ZeugnisAufteilung> findeWartende(Limit hoechstens);

    /**
     * Zeugnisse, bei denen nach dem Auslesen etwas ausgeblieben ist: Es gibt neuere Positionen als übernommen, oder
     * ein neues Zeugnis hat seit dem Hochladen noch keinen Lauf bekommen.
     *
     * @param hochgeladenVor danach Hochgeladenes wird vielleicht noch ausgelesen
     */
    @Query("SELECT d.id FROM LieferantDokument d LEFT JOIN ZeugnisAufteilung a ON a.dokumentId = d.id "
            + "WHERE d.typ = org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.WERKSTOFFZEUGNIS "
            + "AND ((d.zeugnisAufteilen = true AND (a.dokumentId IS NULL OR (a.vonHand = false AND a.version = 0)) "
            + "AND (d.uploadDatum IS NULL OR d.uploadDatum < :hochgeladenVor)) "
            + "OR (a.vonHand = false AND EXISTS (SELECT p.id FROM LieferantDokumentPosition p "
            + "WHERE p.geschaeftsdokument.id = d.id AND p.id > COALESCE(a.positionenBis, 0)))) ORDER BY d.id DESC")
    List<Long> findeLiegengebliebene(@Param("hochgeladenVor") LocalDateTime hochgeladenVor, Limit hoechstens);

    /** Hat jemand von Hand aufgeteilt, zugeordnet oder etwas zu einem Projekt hinzugefügt? */
    @Query("SELECT COUNT(a) > 0 FROM ZeugnisAufteilung a WHERE a.dokumentId = :dokumentId AND (a.vonHand = true "
            + "OR EXISTS (SELECT z.id FROM ZeugnisZeile z WHERE z.teil.aufteilung = a AND z.entscheidung IS NOT NULL) "
            + "OR EXISTS (SELECT p.id FROM ZeugnisProjekt p WHERE p.teil.aufteilung = a))")
    boolean istVonHandGepflegt(@Param("dokumentId") Long dokumentId);
}
