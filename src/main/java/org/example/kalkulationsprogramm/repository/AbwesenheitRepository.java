package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Repository für Abwesenheiten (Urlaub, Krankheit, Fortbildung).
 */
@Repository
public interface AbwesenheitRepository extends JpaRepository<Abwesenheit, Long> {

        /**
         * Findet alle Abwesenheiten eines Mitarbeiters.
         */
        List<Abwesenheit> findByMitarbeiterIdOrderByDatumDesc(Long mitarbeiterId);

        /**
         * Findet Abwesenheiten eines Mitarbeiters in einem Zeitraum.
         */
        @Query("SELECT a FROM Abwesenheit a WHERE a.mitarbeiter.id = :mitarbeiterId AND a.datum >= :von AND a.datum <= :bis ORDER BY a.datum ASC")
        List<Abwesenheit> findByMitarbeiterIdAndDatumBetween(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);

        @Query("SELECT a FROM Abwesenheit a WHERE a.mitarbeiter.id IN :mitarbeiterIds AND a.datum >= :von AND a.datum <= :bis ORDER BY a.datum ASC")
        List<Abwesenheit> findByMitarbeiterIdInAndDatumBetween(
                        @Param("mitarbeiterIds") Collection<Long> mitarbeiterIds,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);

        /**
         * Findet Abwesenheiten eines Mitarbeiters nach Typ.
         */
        List<Abwesenheit> findByMitarbeiterIdAndTypOrderByDatumDesc(Long mitarbeiterId, AbwesenheitsTyp typ);

        /**
         * Findet Abwesenheiten für einen Urlaubsantrag.
         */
        List<Abwesenheit> findByUrlaubsantragId(Long urlaubsantragId);

        /** Krankheitstage, für die dieser Krankheitsantrag Urlaub ersetzt hat, auch wenn der Tag selbst von Hand gebucht ist. */
        List<Abwesenheit> findByErsetztDurchAntragId(Long krankheitsantragId);

        /** Zum Sperren vor dem Laden: So wird danach der Tag gelesen, wie ihn ein gleichzeitiger Lauf hinterlassen hat. */
        @Query("SELECT a.mitarbeiter.id FROM Abwesenheit a WHERE a.id = :id")
        java.util.Optional<Long> findMitarbeiterId(@Param("id") Long id);

        /** Krankheitstage, die das Programm wegen einer langen Krankheit eingetragen oder mit Urlaub verrechnet hat. */
        @Query("SELECT a FROM Abwesenheit a LEFT JOIN FETCH a.ersetzterUrlaubsantrag WHERE a.mitarbeiter.id = :mitarbeiterId "
                        + "AND (a.automatisch = true OR a.ersetztWegenLangerKrankheit = true) "
                        + "ORDER BY a.datum ASC")
        List<Abwesenheit> findWegenLangerKrankheit(@Param("mitarbeiterId") Long mitarbeiterId);

        /** Ein Krankheitstag mit dem Namen des Mitarbeiters. */
        interface Krankheitstag {
                Long getMitarbeiterId();
                String getVorname();
                String getNachname();
                LocalDate getDatum();
        }

        /**
         * Krankheitstage aktiver Mitarbeiter ohne laufende Langzeitkrankmeldung; nur wer seit {@code zuletztAb} noch
         * krank war. Ältester Tag zuerst.
         */
        @Query("SELECT m.id AS mitarbeiterId, m.vorname AS vorname, m.nachname AS nachname, a.datum AS datum "
                        + "FROM Abwesenheit a JOIN a.mitarbeiter m WHERE a.typ = org.example.kalkulationsprogramm.domain.AbwesenheitsTyp.KRANKHEIT "
                        + "AND a.datum >= :von AND a.datum <= :heute AND m.aktiv = true "
                        + "AND EXISTS (SELECT 1 FROM Abwesenheit b WHERE b.mitarbeiter = m AND b.typ = a.typ "
                        + "AND b.datum >= :zuletztAb AND b.datum <= :heute) "
                        + "AND NOT EXISTS (SELECT 1 FROM Langzeitkrankmeldung l WHERE l.mitarbeiter = m "
                        + "AND l.status = org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus.LAUFEND) "
                        + "ORDER BY a.datum ASC")
        List<Krankheitstag> findKrankheitstageOhneLaufendeMeldung(@Param("von") LocalDate von,
                        @Param("zuletztAb") LocalDate zuletztAb, @Param("heute") LocalDate heute);

        /**
         * Löscht alle Abwesenheiten für einen Urlaubsantrag (z.B. bei Stornierung).
         */
        void deleteByUrlaubsantragId(Long urlaubsantragId);

        /**
         * Zählt Urlaubstage eines Mitarbeiters in einem Jahr.
         */
        @Query("SELECT COUNT(a) FROM Abwesenheit a WHERE a.mitarbeiter.id = :mitarbeiterId AND a.typ = :typ AND YEAR(a.datum) = :jahr")
        long countByMitarbeiterIdAndTypAndJahr(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("typ") AbwesenheitsTyp typ,
                        @Param("jahr") int jahr);

        /**
         * Ist-Gutschrift aus Abwesenheiten eines Mitarbeiters im Zeitraum: alle Typen mit
         * {@link AbwesenheitsTyp#zaehltInsIst()} (also ohne Zeitausgleich).
         * Zeitausgleich baut Überstunden ab und schreibt deshalb nichts gut (Stundenkonto, Mitarbeiter-Bericht).
         */
        default java.math.BigDecimal sumIstGutschriftStunden(Long mitarbeiterId, LocalDate von, LocalDate bis) {
                return sumStundenDerTypen(mitarbeiterId, AbwesenheitsTyp.mitIstGutschrift(), von, bis);
        }

        @Query("SELECT COALESCE(SUM(a.stunden), 0) FROM Abwesenheit a WHERE a.mitarbeiter.id = :mitarbeiterId "
                        + "AND a.typ IN :typen AND a.datum >= :von AND a.datum <= :bis")
        java.math.BigDecimal sumStundenDerTypen(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("typen") Collection<AbwesenheitsTyp> typen,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);

        /**
         * Summiert Stunden fuer Abwesenheiten eines Mitarbeiters nach Typ in einem
         * Zeitraum. Wird vom Verrechnungslohn-Rechner fuer Urlaub/Krankheit getrennt
         * benoetigt.
         */
        @Query("SELECT COALESCE(SUM(a.stunden), 0) FROM Abwesenheit a WHERE a.mitarbeiter.id = :mitarbeiterId AND a.typ = :typ AND a.datum >= :von AND a.datum <= :bis")
        java.math.BigDecimal sumStundenByMitarbeiterIdAndTypAndDatumBetween(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("typ") AbwesenheitsTyp typ,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);

        /**
         * Prüft ob für einen Mitarbeiter an einem Datum bereits eine Abwesenheit
         * existiert.
         */
        boolean existsByMitarbeiterIdAndDatumAndTyp(Long mitarbeiterId, LocalDate datum, AbwesenheitsTyp typ);

        /** Hat das Programm an diesem Tag wegen einer langen Krankheit schon Krankheit eingetragen? */
        boolean existsByMitarbeiterIdAndDatumAndAutomatischTrue(Long mitarbeiterId, LocalDate datum);

        /**
         * Alle Abwesenheiten aller Mitarbeiter in einem Zeitraum für den Team-Kalender,
         * Mitarbeiter und Urlaubsantrag gleich mitgeladen (kein N+1). Der Zeitraum ist
         * vom Kalender begrenzt (plus Polster, siehe {@code TeamAbwesenheiten}).
         */
        @Query("SELECT a FROM Abwesenheit a JOIN FETCH a.mitarbeiter LEFT JOIN FETCH a.urlaubsantrag "
                        + "WHERE a.datum >= :von AND a.datum <= :bis ORDER BY a.datum ASC, a.id ASC")
        List<Abwesenheit> findFuerTeamkalender(@Param("von") LocalDate von, @Param("bis") LocalDate bis);

        /**
         * Findet Abwesenheiten eines Mitarbeiters nach Typ in einem Zeitraum.
         */
        @Query("SELECT a FROM Abwesenheit a WHERE a.mitarbeiter.id = :mitarbeiterId AND a.typ = :typ "
                        + "AND a.datum >= :von AND a.datum <= :bis ORDER BY a.datum ASC")
        List<Abwesenheit> findByMitarbeiterIdAndTypAndDatumBetween(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("typ") AbwesenheitsTyp typ,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);

        /**
         * Summe wie sumStundenByMitarbeiterIdAndTypAndDatumBetween, aber ohne die
         * Tage, die an einer Phase der genannten Typen haengen (Verrechnungslohn,
         * Task 13).
         *
         * <p>Bewusst expliziter LEFT JOIN statt des impliziten Pfads
         * "a.langzeitkrankmeldungPhase.typ": Hibernate 6 uebersetzt einen
         * impliziten Pfad in einen INNER JOIN. Das wuerde jede Abwesenheit
         * OHNE Phasenbezug (der Normalfall) schon vor der "p IS NULL"-Bedingung
         * herausfiltern und still 0 statt der tatsaechlichen Summe liefern.
         */
        @Query("SELECT COALESCE(SUM(a.stunden), 0) FROM Abwesenheit a LEFT JOIN a.langzeitkrankmeldungPhase p "
                        + "WHERE a.mitarbeiter.id = :mitarbeiterId "
                        + "AND a.typ = :typ AND a.datum >= :von AND a.datum <= :bis "
                        + "AND (p IS NULL OR p.typ NOT IN :ausgeschlossen)")
        java.math.BigDecimal sumStundenOhnePhasenTypen(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("typ") AbwesenheitsTyp typ,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis,
                        @Param("ausgeschlossen") Collection<LangzeitkrankmeldungPhaseTyp> ausgeschlossen);
        /** Aggregierte Abschlussdetails; LEFT JOIN bewahrt Abwesenheiten ohne Krankheitsphase. */
        interface StundenNachTypUndPhase {
                AbwesenheitsTyp getTyp();
                LangzeitkrankmeldungPhaseTyp getPhaseTyp();
                java.math.BigDecimal getStunden();
        }

        @Query("SELECT a.typ AS typ, p.typ AS phaseTyp, SUM(a.stunden) AS stunden "
                        + "FROM Abwesenheit a LEFT JOIN a.langzeitkrankmeldungPhase p "
                        + "WHERE a.mitarbeiter.id = :mitarbeiterId AND a.datum >= :von AND a.datum <= :bis "
                        + "GROUP BY a.typ, p.typ")
        List<StundenNachTypUndPhase> sumStundenNachTypUndPhase(
                        @Param("mitarbeiterId") Long mitarbeiterId,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);

        /** Stunden je Mitarbeiter, Monat und Abwesenheitsart – für die Spalten der Monatsübersicht. */
        interface StundenNachMonatUndTyp {
                Long getMitarbeiterId();
                Integer getJahr();
                Integer getMonat();
                AbwesenheitsTyp getTyp();
                java.math.BigDecimal getStunden();
        }

        @Query("SELECT a.mitarbeiter.id AS mitarbeiterId, YEAR(a.datum) AS jahr, MONTH(a.datum) AS monat, "
                        + "a.typ AS typ, SUM(a.stunden) AS stunden "
                        + "FROM Abwesenheit a WHERE a.mitarbeiter.id IN :ids AND a.datum >= :von AND a.datum <= :bis "
                        + "GROUP BY a.mitarbeiter.id, YEAR(a.datum), MONTH(a.datum), a.typ")
        List<StundenNachMonatUndTyp> sumStundenNachMonatUndTyp(
                        @Param("ids") Collection<Long> ids,
                        @Param("von") LocalDate von,
                        @Param("bis") LocalDate bis);
}
