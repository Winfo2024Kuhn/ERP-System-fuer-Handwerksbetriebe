package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.KettenAbschluss;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Vergangene Dokumenten-Ketten der Bestellübersicht (Reiter „Vergangene“), in der Datenbank gebildet, eingeordnet,
 * gefiltert, sortiert und geschnitten ({@link VergangeneKettenSql}).
 *
 * <p>Eine Kette sind alle Lieferanten-Dokumente, die über Verknüpfungen (egal welcher Richtung) zusammenhängen, auch
 * über Dokumente, die der Aufrufer nicht sehen darf. Angezeigt und eingeordnet wird nur nach den sichtbaren Arten.</p>
 */
public interface VergangeneKettenRepositoryErweiterung {

    /**
     * Eine Seite vergangener Ketten, neueste zuerst (Belegdatum, sonst Eingangsdatum; dann ID absteigend).
     *
     * @param seite nur Versatz und Größe zählen, die Sortierung steht fest
     */
    Page<Kette> findeVergangeneKetten(Filter filter, Pageable seite);

    /**
     * Die sichtbaren Dokumente mehrerer Ketten auf einmal.
     *
     * @param kettenIds IDs aus {@link Kette#id()}
     */
    List<Mitglied> findeKettenMitglieder(Collection<Long> kettenIds, Set<LieferantDokumentTyp> sichtbareTypen);

    /** Alle gespeicherten Verknüpfungen, deren beide Enden in {@code dokumentIds} liegen (in jeder Richtung). */
    List<Verknuepfung> findeVerknuepfungenZwischen(Collection<Long> dokumentIds);

    /**
     * @param sichtbareTypen Dokumentarten, die der Aufrufer sehen darf
     * @param von            neuestes Datum der Kette ab (einschließlich), {@code null} = offen
     * @param bis            neuestes Datum der Kette bis (einschließlich), {@code null} = offen
     * @param lieferantId    Lieferant, unter dem die Kette angezeigt wird, {@code null} = alle
     * @param abschluss      {@code null} = alle
     * @param woerter        jedes Wort muss irgendwo in der Kette vorkommen; leer = ohne Suche
     */
    record Filter(Set<LieferantDokumentTyp> sichtbareTypen, LocalDate von, LocalDate bis, Long lieferantId,
            KettenAbschluss abschluss, List<Suchwort> woerter) {
    }

    /**
     * @param muster fertiges, maskiertes LIKE-Muster in Kleinbuchstaben ({@code LikeMuster.enthaelt})
     * @param typen  Dokumentarten, deren Bezeichnung das Wort enthält („rechn“ passt auf jede Rechnung)
     */
    record Suchwort(String muster, Set<LieferantDokumentTyp> typen) {
    }

    /** @param id kleinste Dokument-ID der sichtbaren Kette */
    record Kette(long id, boolean bezahlt, boolean zugeordnet) {
    }

    record Mitglied(long kettenId, long dokumentId) {
    }

    /** @param dokumentId Nachfolger, z. B. die Rechnung; {@code verknuepftId} Vorgänger, z. B. der Lieferschein */
    record Verknuepfung(long dokumentId, long verknuepftId) {
    }
}
