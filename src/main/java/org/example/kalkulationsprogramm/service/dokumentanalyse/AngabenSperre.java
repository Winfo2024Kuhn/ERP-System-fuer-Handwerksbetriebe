package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/**
 * Hält Auslesen und Speichern von Hand auseinander: Wer Angaben eines Belegs schreibt, sperrt ihn zuerst und
 * arbeitet mit dem neuesten Stand. Das Auslesen dauert lange (KI); hat inzwischen jemand gespeichert, sieht es das
 * erst hier. Sperren deshalb nach dem Lesen und vor dem ersten Ändern, nie während eines KI-Aufrufs.
 */
@Component
@RequiredArgsConstructor
public class AngabenSperre {

    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final LieferungRepository dokumente;
    private final EntityManager em;

    /**
     * Sperrt den Beleg samt Geschäftsdaten bis zum Ende der laufenden Transaktion und lädt beide neu. Danach die
     * Geschäftsdaten neu vom Dokument holen, das bisherige Objekt gilt nicht mehr; inzwischen angelegte hängen dann
     * ebenfalls dort. Nicht gespeicherte Änderungen werden vorher geschrieben.
     *
     * <p>Reihenfolge wie bei {@link LieferantGeschaeftsdokumentRepository#sperreZumBereinigen}: erst Geschäftsdaten
     * nach ID, dann das Dokument. Ohne Geschäftsdaten hält allein die Sperre am Dokument den anderen davon ab,
     * ebenfalls welche anzulegen.
     *
     * @param weitere Geschäftsdaten anderer Belege, die derselbe Vorgang auch ändert; {@code null} wird übergangen
     * @throws jakarta.persistence.EntityNotFoundException wenn jemand den Beleg inzwischen gelöscht hat
     * @throws org.springframework.dao.PessimisticLockingFailureException wenn die Gegenseite zu lange speichert
     */
    public void sperreUndLadeNeu(LieferantDokument dokument, LieferantGeschaeftsdokument... weitere) {
        em.flush();
        LieferantGeschaeftsdokument eigene = dokument.getGeschaeftsdaten();
        List<LieferantGeschaeftsdokument> andere = Stream.of(weitere).filter(Objects::nonNull).toList();
        List<Long> ids = Stream.concat(Stream.ofNullable(eigene), andere.stream())
                .map(LieferantGeschaeftsdokument::getId).toList();
        if (!ids.isEmpty()) {
            geschaeftsdaten.sperreZumBereinigen(ids);
        }
        andere.forEach(em::refresh);
        if (eigene != null) {
            // Hibernate kann das Dokument nicht samt schon geladener Geschäftsdaten neu laden; die alten gehen heraus.
            dokument.setGeschaeftsdaten(null);
            em.detach(eigene);
        }
        // Erst sperren, dann laden: In einem Schritt liest Hibernate die Werte schon vor dem Warten.
        // FOR NO KEY UPDATE: Ein volles FOR UPDATE hielte jede neue Verknüpfung auf diesen Beleg auf (Deadlock).
        dokumente.sperreGeladenes(dokument.getId());
        em.refresh(dokument);
        if (eigene == null) {
            // Eigene Abfrage nach dem Warten: Was die Gegenseite eben erst angelegt hat, sieht das Neuladen noch nicht.
            geschaeftsdaten.sperreZumBereinigen(List.of(dokument.getId())).forEach(neue -> {
                em.refresh(neue);
                dokument.setGeschaeftsdaten(neue);
            });
        }
    }
}
