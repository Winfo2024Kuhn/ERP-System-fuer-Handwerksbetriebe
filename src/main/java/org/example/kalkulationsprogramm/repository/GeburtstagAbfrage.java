package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.service.terminkalender.geburtstag.GeburtstagArt;
import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Geburtstage von Mitarbeitern, Kunden und Ansprechpartnern (Kunden, Lieferanten), gesucht nach Monat und Tag
 * ({@code MMTT} als Zahl, z. B. 1217) direkt in der Datenbank – es wird nie die ganze Tabelle geladen.
 * Den Jahreswechsel teilt der Aufrufer in zwei Bereiche.
 *
 * <ul>
 *   <li>Mitarbeiter: nur aktive Menschen (keine System-Mitarbeiter).</li>
 *   <li>Kunden und ihre Ansprechpartner: nie von gesperrten oder anonymisierten Kunden.</li>
 *   <li>Ansprechpartner von Lieferanten: nur von aktiven.</li>
 * </ul>
 */
@Repository
public class GeburtstagAbfrage {

    // Die JPQL-Texte werden nur aus diesen Konstanten zusammengesetzt; Werte kommen ausschließlich als
    // Named Parameter (:von, :bis) hinein, nie per String-Verkettung.
    private static final String SCHLUESSEL = "(extract(month from %1$s.geburtstag) * 100 + extract(day from %1$s.geburtstag))";
    private static final String IM_BEREICH = " BETWEEN :von AND :bis";

    @PersistenceContext
    private EntityManager em;

    /** Ein Treffer mit echtem Geburtsdatum – das Jahr verlässt den Server nie. */
    public record Treffer(GeburtstagArt art, LocalDate geburtstag, String name, String firma,
            Long mitarbeiterId, Long kundeId, Long lieferantId) {
    }

    /** Alle Geburtstage mit {@code von <= MMTT <= bis} (beide Grenzen im selben Jahr, {@code von <= bis}). */
    public List<Treffer> zwischen(int von, int bis) {
        List<Treffer> treffer = new ArrayList<>();
        for (Object[] z : liste("""
                SELECT m.id, m.vorname, m.nachname, m.geburtstag FROM Mitarbeiter m
                WHERE m.aktiv = true
                  AND m.art = org.example.kalkulationsprogramm.domain.MitarbeiterArt.MENSCH
                  AND m.geburtstag IS NOT NULL""" + " AND " + SCHLUESSEL.formatted("m") + IM_BEREICH, von, bis)) {
            treffer.add(new Treffer(GeburtstagArt.MITARBEITER, (LocalDate) z[3], name(z[1], z[2]), null,
                    (Long) z[0], null, null));
        }
        for (Object[] z : liste("""
                SELECT k.id, k.name, k.geburtstag FROM Kunde k
                WHERE k.gesperrtAm IS NULL AND k.anonymisiertAm IS NULL
                  AND k.geburtstag IS NOT NULL""" + " AND " + SCHLUESSEL.formatted("k") + IM_BEREICH, von, bis)) {
            treffer.add(new Treffer(GeburtstagArt.KUNDE, (LocalDate) z[2], text(z[1]), null, null, (Long) z[0], null));
        }
        for (Object[] z : liste("""
                SELECT k.id, k.name, a.vorname, a.nachname, a.geburtstag
                FROM KundeAnsprechpartner a JOIN a.kunde k
                WHERE k.gesperrtAm IS NULL AND k.anonymisiertAm IS NULL
                  AND a.geburtstag IS NOT NULL""" + " AND " + SCHLUESSEL.formatted("a") + IM_BEREICH, von, bis)) {
            treffer.add(new Treffer(GeburtstagArt.KUNDE_ANSPRECHPARTNER, (LocalDate) z[4], name(z[2], z[3]),
                    text(z[1]).isEmpty() ? null : text(z[1]), null, (Long) z[0], null));
        }
        for (Object[] z : liste("""
                SELECT l.id, l.lieferantenname, a.vorname, a.nachname, a.geburtstag
                FROM LieferantAnsprechpartner a JOIN a.lieferant l
                WHERE (l.istAktiv IS NULL OR l.istAktiv = true)
                  AND a.geburtstag IS NOT NULL""" + " AND " + SCHLUESSEL.formatted("a") + IM_BEREICH, von, bis)) {
            treffer.add(new Treffer(GeburtstagArt.LIEFERANT_ANSPRECHPARTNER, (LocalDate) z[4], name(z[2], z[3]),
                    text(z[1]).isEmpty() ? null : text(z[1]), null, null, (Long) z[0]));
        }
        return treffer;
    }

    private List<Object[]> liste(String jpql, int von, int bis) {
        return em.createQuery(jpql, Object[].class)
                .setParameter("von", von)
                .setParameter("bis", bis)
                .getResultList();
    }

    private static String name(Object vorname, Object nachname) {
        return (text(vorname) + " " + text(nachname)).strip();
    }

    private static String text(Object wert) {
        return wert == null ? "" : wert.toString().strip();
    }
}
