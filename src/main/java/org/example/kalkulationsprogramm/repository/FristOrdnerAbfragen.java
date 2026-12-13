package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailOrdner;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;

/**
 * Die Ordner Spam, Newsletter und Papierkorb mit Frist: Sie zeigen nur Mails, die seit {@code ab}
 * dort liegen – Spam und Newsletter ab {@code eingeordnet_am}, der Papierkorb ab {@code deleted_at}.
 * Ältere Mails bleiben gespeichert, die Suche ({@link EmailOrdnerSql}) findet sie weiter.
 *
 * <p>Ordner-Regel, Frist, Postfach-Sichtbarkeit, „ungelesen“ (je Benutzer bzw. das gemeinsame Feld),
 * Sortierung und Seitenschnitt laufen in einer JPQL-Abfrage – nie ganze Listen laden. Ordnerliste,
 * Zähler ({@code /stats}) und „alle gelesen“ nutzen dieselbe Bedingung und meinen so dieselben Mails.
 * Sichtbar ist eine Mail ohne Postfach oder in mindestens einem sichtbaren Postfach (wie
 * {@code PostfachSichtbarkeit.siehtEmail}). Gesendete Mails gelten immer als gelesen (wie
 * {@code GelesenStand}).</p>
 *
 * <p>Die SQL-Texte sind feste Bausteine, alle Werte benannte Parameter.</p>
 */
@Repository
@RequiredArgsConstructor
public class FristOrdnerAbfragen {

    /** Platzhalter, damit {@code IN} nie leer ist. */
    private static final long KEINE_ID = -1L;

    private static final String OHNE_ZUORDNUNG = " AND e.zuordnungTyp = 'KEINE' AND e.projekt IS NULL"
            + " AND e.anfrage IS NULL AND e.lieferant IS NULL";

    /** Spam/Newsletter: wie {@code EmailOrdnerSql} (nicht gelöscht, nicht zugeordnet) plus Frist. */
    private static final String KATEGORIE_ORDNER = " FROM Email e WHERE e.einordnung.kategorie = :kategorie"
            + " AND e.einordnung.eingeordnetAm >= :ab AND e.deletedAt IS NULL" + OHNE_ZUORDNUNG;

    /** Papierkorb: alle gelöschten Mails, egal welcher Kategorie, plus Frist. */
    private static final String PAPIERKORB = " FROM Email e WHERE e.deletedAt >= :ab";

    private static final String UNGELESEN = " AND (:nurUngelesen = false OR (e.direction = 'IN'"
            + " AND ((:proBenutzer = false AND e.isRead = false)"
            + "   OR (:proBenutzer = true AND NOT EXISTS (SELECT 1 FROM EmailGelesen g"
            + "        WHERE g.benutzer.id = :benutzerId AND g.email = e)))))";

    private static final String SICHTBAR = " AND (:alles = true"
            + " OR NOT EXISTS (SELECT 1 FROM EmailPostfachZuordnung z WHERE z.email = e)"
            + " OR EXISTS (SELECT 1 FROM EmailPostfachZuordnung s WHERE s.email = e AND s.postfach.id IN :sichtbar))";

    private static final String KATEGORIE_SORTIERUNG = " ORDER BY e.sentAt DESC NULLS LAST, e.id DESC";
    private static final String PAPIERKORB_SORTIERUNG = " ORDER BY e.deletedAt DESC, e.id DESC";

    private final EntityManager entityManager;

    /**
     * Wer liest.
     *
     * @param benutzerId           angemeldeter Benutzer; {@code null} = gemeinsames „gelesen“-Feld
     * @param sichtbarePostfachIds Postfächer, die er sieht; {@code null} = alle (Admin)
     */
    public record Leser(Long benutzerId, Collection<Long> sichtbarePostfachIds) {
    }

    /** Hat dieser Ordner eine Frist (Spam, Newsletter, Papierkorb)? */
    public static boolean hatFrist(EmailOrdner ordner) {
        return ordner == EmailOrdner.SPAM || ordner == EmailOrdner.NEWSLETTER || ordner == EmailOrdner.TRASH;
    }

    /** Eine Seite des Ordners, neueste zuerst (Spam/Newsletter nach Sendedatum, Papierkorb nach Löschdatum). */
    public List<Email> seite(EmailOrdner ordner, LocalDateTime ab, Leser leser, boolean nurUngelesen,
            int offset, int limit) {
        TypedQuery<Email> abfrage = mails(ordner, ab, leser, nurUngelesen);
        abfrage.setFirstResult(offset);
        abfrage.setMaxResults(limit);
        return abfrage.getResultList();
    }

    /** Anzahl der Mails im Ordner (bzw. der ungelesenen). */
    public long zaehle(EmailOrdner ordner, LocalDateTime ab, Leser leser, boolean nurUngelesen) {
        TypedQuery<Long> abfrage = entityManager.createQuery("SELECT COUNT(e)" + bedingung(ordner), Long.class);
        setzeParameter(abfrage, ordner, ab, leser, nurUngelesen);
        return abfrage.getSingleResult();
    }

    /** Alle ungelesenen Mails des Ordners – nur für „alle als gelesen markieren“ (durch die Frist begrenzt). */
    public List<Email> alleUngelesenen(EmailOrdner ordner, LocalDateTime ab, Leser leser) {
        return mails(ordner, ab, leser, true).getResultList();
    }

    private TypedQuery<Email> mails(EmailOrdner ordner, LocalDateTime ab, Leser leser, boolean nurUngelesen) {
        String sortierung = ordner == EmailOrdner.TRASH ? PAPIERKORB_SORTIERUNG : KATEGORIE_SORTIERUNG;
        TypedQuery<Email> abfrage = entityManager.createQuery("SELECT e" + bedingung(ordner) + sortierung,
                Email.class);
        setzeParameter(abfrage, ordner, ab, leser, nurUngelesen);
        return abfrage;
    }

    private static String bedingung(EmailOrdner ordner) {
        if (!hatFrist(ordner)) {
            throw new IllegalArgumentException("Ordner ohne Frist: " + ordner);
        }
        return (ordner == EmailOrdner.TRASH ? PAPIERKORB : KATEGORIE_ORDNER) + UNGELESEN + SICHTBAR;
    }

    private static void setzeParameter(TypedQuery<?> abfrage, EmailOrdner ordner, LocalDateTime ab, Leser leser,
            boolean nurUngelesen) {
        if (ordner != EmailOrdner.TRASH) {
            abfrage.setParameter("kategorie", ordner == EmailOrdner.SPAM
                    ? EinordnungKategorie.SPAM : EinordnungKategorie.NEWSLETTER);
        }
        boolean proBenutzer = leser.benutzerId() != null;
        boolean alles = leser.sichtbarePostfachIds() == null;
        abfrage.setParameter("ab", ab);
        abfrage.setParameter("nurUngelesen", nurUngelesen);
        abfrage.setParameter("proBenutzer", proBenutzer);
        abfrage.setParameter("benutzerId", proBenutzer ? leser.benutzerId() : KEINE_ID);
        abfrage.setParameter("alles", alles);
        abfrage.setParameter("sichtbar", alles || leser.sichtbarePostfachIds().isEmpty()
                ? Set.of(KEINE_ID) : leser.sichtbarePostfachIds());
    }
}
