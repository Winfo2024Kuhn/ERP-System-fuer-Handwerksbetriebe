package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Gespeicherte Belege und Positionen fuer die Preisuebernahme ohne neue Analyse
 * ({@code service/preisuebernahme/}): Nachlauf ab einem Stichtag und die Belege zu einer neu
 * zugeordneten Artikelnummer. Immer aelteste Belege zuerst (Belegdatum, dann ID), damit am Ende der
 * neueste Preis stehen bleibt. Belege ohne Belegdatum fehlen, die Preisuebernahme wuerde sie ohnehin
 * ueberspringen. Ebenso fehlen Angebote und Auftragsbestaetigungen, die eine neuere Fassung ersetzt.
 */
public interface PreisUebernahmeBelegRepository extends Repository<LieferantDokument, Long> {

    /** Belege der Typen {@code typen}, eingegangen ab {@code ab}, seitenweise. */
    default List<Long> findeBelegeAb(Collection<LieferantDokumentTyp> typen, LocalDateTime ab, Pageable seite) {
        return findeIdsAb(namen(typen), ab, seite);
    }

    @NativeQuery("SELECT d.id FROM lieferant_dokument d JOIN lieferant_geschaeftsdokument gd ON gd.id = d.id "
            + "WHERE d.typ IN (:typen) AND d.upload_datum >= :ab AND gd.dokument_datum IS NOT NULL "
            + "AND " + UeberholteBelege.GILT_NOCH_SQL + "ORDER BY gd.dokument_datum ASC, d.id ASC")
    List<Long> findeIdsAb(@Param("typen") Collection<String> typen, @Param("ab") LocalDateTime ab, Pageable seite);

    /**
     * Belege eines Lieferanten, die eine Position mit dieser Artikelnummer fuehren.
     *
     * @param schluessel Artikelnummer getrimmt und in Grossbuchstaben (wie {@code PreisUebernahmeService})
     */
    default List<Long> findeBelegeMitArtikelnummer(Long lieferantId, Collection<LieferantDokumentTyp> typen,
            String schluessel, Pageable seite) {
        return findeIdsMitArtikelnummer(lieferantId, namen(typen), schluessel, seite);
    }

    @NativeQuery("SELECT d.id FROM lieferant_dokument d JOIN lieferant_geschaeftsdokument gd ON gd.id = d.id "
            + "WHERE d.lieferant_id = :lieferantId AND d.typ IN (:typen) AND gd.dokument_datum IS NOT NULL "
            + "AND EXISTS (SELECT 1 FROM lieferant_dokument_position p WHERE p.geschaeftsdokument_id = gd.id "
            + "AND UPPER(TRIM(p.externe_artikelnummer)) = :schluessel) "
            + "AND " + UeberholteBelege.GILT_NOCH_SQL + "ORDER BY gd.dokument_datum ASC, d.id ASC")
    List<Long> findeIdsMitArtikelnummer(@Param("lieferantId") Long lieferantId,
            @Param("typen") Collection<String> typen, @Param("schluessel") String schluessel, Pageable seite);

    private static List<String> namen(Collection<LieferantDokumentTyp> typen) {
        return typen.stream().map(Enum::name).toList();
    }

    /** Positionen eines Belegs in Belegreihenfolge, ohne Projekt- und Bezugsdaten. */
    @Query("SELECT p FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id = :dokumentId "
            + "ORDER BY p.positionNr")
    List<LieferantDokumentPosition> findePositionen(@Param("dokumentId") Long dokumentId);
}
