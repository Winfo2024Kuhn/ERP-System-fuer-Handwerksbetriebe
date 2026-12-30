package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Eine Wareneingangskontrolle geht nie still verloren: Wer einen Lieferschein löscht, umwandelt oder als Doppel
 * zusammenführt, fragt hier. Beim Zusammenführen zieht die Kontrolle um, sonst bleibt der Lieferschein, wie er ist.
 *
 * <p>Alles außer {@link #kontrollierte} sperrt den Lieferschein bis zum Ende der Transaktion des Aufrufers. Sonst
 * könnte zwischen Prüfung und Änderung noch jemand am Handy speichern. Deshalb gehört die Änderung in dieselbe
 * Transaktion. Dauert das Warten zu lange, kommt 409.
 */
@Component
@RequiredArgsConstructor
public class WareneingangSchutz {

    private final WareneingangKontrolleRepository kontrollen;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final LieferungRepository lieferungen;
    private final WareneingangVerlaufBuch verlauf;

    /** Vor dem Löschen. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean istKontrolliert(LieferantDokument dokument) {
        if (dokument.getTyp() != LieferantDokumentTyp.LIEFERSCHEIN) {
            return false;
        }
        sperre(dokument);
        return kontrollen.existsByLieferscheinId(dokument.getId());
    }

    /** Welche dieser Dokumente schon kontrolliert sind. Ohne Sperre, nur für die Vorauswahl. */
    public Set<Long> kontrollierte(Collection<Long> dokumentIds) {
        return dokumentIds.isEmpty() ? Set.of() : Set.copyOf(kontrollen.findeKontrollierte(dokumentIds));
    }

    /** @throws ResponseStatusException 409, wenn schon kontrolliert */
    @Transactional(propagation = Propagation.MANDATORY)
    public void pruefeEntfernen(LieferantDokument dokument) {
        if (istKontrolliert(dokument)) {
            throw konflikt("Diese Lieferung wurde am Handy schon kontrolliert. Der Lieferschein "
                    + "muss deshalb in den Bestellungen bleiben.");
        }
    }

    /** @throws ResponseStatusException 409, wenn schon kontrolliert */
    @Transactional(propagation = Propagation.MANDATORY)
    public void pruefeArtwechsel(LieferantDokument dokument, LieferantDokumentTyp neueArt) {
        if (dokument.getTyp() != neueArt && istKontrolliert(dokument)) {
            throw konflikt("Diese Lieferung wurde am Handy schon kontrolliert. Das Dokument muss "
                    + "deshalb ein Lieferschein bleiben.");
        }
    }

    /**
     * {@code von} verschwindet als Doppel von {@code nach}. Vor dem Löschen aufrufen.
     *
     * @throws ResponseStatusException 409, wenn beide kontrolliert sind oder das bleibende Dokument kein Lieferschein ist
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void zieheUm(LieferantDokument von, LieferantDokument nach) {
        if (von.getTyp() != LieferantDokumentTyp.LIEFERSCHEIN) {
            return;
        }
        sperre(von, nach);
        if (!kontrollen.existsByLieferscheinId(von.getId())) {
            return;
        }
        if (nach.getTyp() != LieferantDokumentTyp.LIEFERSCHEIN || kontrollen.existsByLieferscheinId(nach.getId())) {
            throw konflikt("Diese Lieferung wurde am Handy schon kontrolliert, und das gleiche "
                    + "Papier gibt es beim Lieferanten noch einmal. Bitte prüfe im Büro, welches bleiben soll.");
        }
        kontrollen.haengeUm(von.getId(), nach);
        verlauf.schreibeUmzug(kontrollen.findeZuLieferschein(nach.getId()).orElseThrow(),
                "Doppelter Lieferschein zusammengeführt. Die Kontrolle gehört jetzt zu " + name(nach) + ", vorher zu "
                        + name(von) + ".");
    }

    /** Beide tragen meist dieselbe Nummer; auseinanderhalten lassen sie sich nur an der ID. */
    private static String name(LieferantDokument lieferschein) {
        String nummer = lieferschein.getGeschaeftsdaten() == null ? null
                : lieferschein.getGeschaeftsdaten().getDokumentNummer();
        return "Lieferschein " + (nummer == null || nummer.isBlank() ? "ohne Nummer" : MengenText.einzeilig(nummer))
                + " (Dokument " + lieferschein.getId() + ")";
    }

    /** Reihenfolge wie überall: erst Geschäftsdaten, dann Dokumente, siehe {@code sperreZumBereinigen}. */
    private void sperre(LieferantDokument... dokumente) {
        List<Long> ids = Arrays.stream(dokumente).map(LieferantDokument::getId).toList();
        try {
            geschaeftsdaten.sperreZumBereinigen(ids);
            lieferungen.sperreAlle(ids);
        } catch (PessimisticLockingFailureException e) {
            throw konflikt("Der Lieferschein wird gerade gespeichert. Bitte versuche es gleich noch einmal.");
        }
    }

    private static ResponseStatusException konflikt(String meldung) {
        return new ResponseStatusException(HttpStatus.CONFLICT, meldung);
    }
}
