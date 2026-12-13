package org.example.kalkulationsprogramm.repository;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Ungelesene Mails der Ordner Spam und Newsletter für die Glocke – gezählt in der Datenbank, geladen
 * werden nur die jüngsten. Diese Ordner wachsen, weil nichts mehr gelöscht wird; die Glocke darf sie
 * deshalb nicht ganz laden.
 *
 * <p>Regeln wie bisher in Java: Ordner wie {@code findSpamOrdner}/{@code findNewsletterOrdner}
 * (nicht im Papierkorb, nicht zugeordnet), nur eingehende Mails, ungelesen für den Benutzer (ohne
 * Benutzer: das gemeinsame Feld) und sichtbar – eine Mail ist verborgen, wenn sie nur in
 * Postfächern liegt, die der Benutzer nicht sieht (wie
 * {@code EmailPostfachZuordnungRepository.findEmailIdsNurInAnderenPostfaechern}).</p>
 */
public interface MailGlockenAbfragen extends Repository<Email, Long> {

    /** Platzhalter, damit {@code IN} nie leer ist und kein {@code NULL}-Parameter nötig wird. */
    long KEINE_ID = -1L;

    String UNGELESEN_IM_ORDNER = " FROM Email e WHERE e.einordnung.kategorie = :kategorie AND e.deletedAt IS NULL"
            + " AND e.direction = 'IN'"
            + " AND e.zuordnungTyp = 'KEINE' AND e.projekt IS NULL AND e.anfrage IS NULL AND e.lieferant IS NULL"
            + " AND ((:proBenutzer = false AND e.isRead = false)"
            + "   OR (:proBenutzer = true AND NOT EXISTS (SELECT 1 FROM EmailGelesen g"
            + "        WHERE g.benutzer.id = :benutzerId AND g.email = e)))"
            + " AND (:alles = true"
            + "   OR NOT EXISTS (SELECT 1 FROM EmailPostfachZuordnung z"
            + "        WHERE z.email = e AND z.postfach.id NOT IN :sichtbar)"
            + "   OR EXISTS (SELECT 1 FROM EmailPostfachZuordnung s"
            + "        WHERE s.email = e AND s.postfach.id IN :sichtbar))";

    @Query("SELECT COUNT(e)" + UNGELESEN_IM_ORDNER)
    long zaehleUngelesene(@Param("kategorie") EinordnungKategorie kategorie,
            @Param("proBenutzer") boolean proBenutzer, @Param("benutzerId") long benutzerId,
            @Param("alles") boolean alles, @Param("sichtbar") Collection<Long> sichtbarePostfachIds);

    @Query("SELECT e" + UNGELESEN_IM_ORDNER + " ORDER BY e.sentAt DESC NULLS LAST, e.id DESC")
    List<Email> findeUngelesene(@Param("kategorie") EinordnungKategorie kategorie,
            @Param("proBenutzer") boolean proBenutzer, @Param("benutzerId") long benutzerId,
            @Param("alles") boolean alles, @Param("sichtbar") Collection<Long> sichtbarePostfachIds,
            Pageable seite);

    /**
     * Anzahl und die jüngsten {@code limit} ungelesenen Mails des Ordners.
     *
     * @param benutzerId           angemeldeter Benutzer; {@code null} = gemeinsames „gelesen“-Feld
     * @param sichtbarePostfachIds Postfächer, die der Benutzer sieht; {@code null} = alle (Admin)
     */
    default Ergebnis ungelesene(EinordnungKategorie kategorie, Long benutzerId,
            Collection<Long> sichtbarePostfachIds, int limit) {
        boolean proBenutzer = benutzerId != null;
        long benutzer = proBenutzer ? benutzerId : KEINE_ID;
        boolean alles = sichtbarePostfachIds == null;
        Collection<Long> sichtbar = alles || sichtbarePostfachIds.isEmpty() ? Set.of(KEINE_ID) : sichtbarePostfachIds;
        long anzahl = zaehleUngelesene(kategorie, proBenutzer, benutzer, alles, sichtbar);
        if (anzahl == 0) {
            return new Ergebnis(0, List.of());
        }
        return new Ergebnis(anzahl,
                findeUngelesene(kategorie, proBenutzer, benutzer, alles, sichtbar, PageRequest.of(0, limit)));
    }

    /** Alle ungelesenen Mails des Ordners – nur für „ganze Spalte als gelesen markieren“. */
    default List<Email> alleUngelesenen(EinordnungKategorie kategorie, Long benutzerId,
            Collection<Long> sichtbarePostfachIds) {
        boolean proBenutzer = benutzerId != null;
        boolean alles = sichtbarePostfachIds == null;
        Collection<Long> sichtbar = alles || sichtbarePostfachIds.isEmpty() ? Set.of(KEINE_ID) : sichtbarePostfachIds;
        return findeUngelesene(kategorie, proBenutzer, proBenutzer ? benutzerId : KEINE_ID, alles, sichtbar,
                Pageable.unpaged());
    }

    /** Anzahl aller passenden Mails und die jüngsten davon. */
    record Ergebnis(long anzahl, List<Email> juengste) {
    }
}
