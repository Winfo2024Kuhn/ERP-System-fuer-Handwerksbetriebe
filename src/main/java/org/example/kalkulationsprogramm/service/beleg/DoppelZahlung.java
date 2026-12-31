package org.example.kalkulationsprogramm.service.beleg;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Der geprüfte Beleg wiederholt eine Rechnung, die es beim Lieferanten schon gibt (meist aus einer E-Mail), und zeigt,
 * dass sie bezahlt ist: Dann gilt auch die vorhandene als bezahlt, sonst bezahlt sie jemand ein zweites Mal. Das gilt
 * auch bei einer genehmigten Rechnung; geändert wird nur der Zahlstand.
 *
 * <p>Nur wenn der volle Betrag übereinstimmt und der Beleg ganz auf die Firma geht. Und nur, wenn der Beleg das durch
 * genau dieses Speichern neu belegt: Hat jemand die Rechnung von Hand wieder geöffnet, bezahlt sie eine neue Notiz
 * nicht noch einmal. Auf „offen“ zurückgesetzt wird nie, auch nicht bei einer Korrektur oder beim Storno des Belegs.
 */
@Component
@RequiredArgsConstructor
public class DoppelZahlung {

    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final EntityManager em;

    /**
     * Sperrt Rechnungen und Gutschriften bis zum Ende der Transaktion und lädt ihren neuesten Stand. Vor jeder
     * Änderung an ihnen oder ihren Kosten aufrufen, alle zusammen (Reihenfolge der Sperren siehe
     * {@code sperreZumBereinigen}).
     *
     * @throws ResponseStatusException 409, wenn gerade jemand anderes eine davon speichert oder gelöscht hat
     */
    void sperre(LieferantDokument... dokumente) {
        List<Long> ids = Stream.of(dokumente).filter(DoppelZahlung::istZahlbar).map(LieferantDokument::getId).toList();
        if (ids.isEmpty()) {
            return;
        }
        try {
            List<LieferantGeschaeftsdokument> gesperrt = geschaeftsdaten.sperreZumBereinigen(ids);
            if (gesperrt.size() < ids.size()) {
                throw konflikt();
            }
            // Beim Suchen schon geladen: Ohne Neuladen bliebe der Stand von vor der Sperre stehen.
            gesperrt.forEach(em::refresh);
        } catch (PessimisticLockingFailureException e) {
            throw konflikt();
        }
    }

    /**
     * Vorher {@link #sperre} aufrufen und den Zahlstand am Beleg festhalten ({@link BelegZahlstand#halteFest}).
     *
     * @param vorher Stand des Belegs vor der Änderung; {@code null}, wenn gerade sein eigenes Dokument gewichen ist
     * @param eigene Geschäftsdaten dieses gewichenen Dokuments, sonst {@code null}
     */
    void uebertrage(Beleg beleg, KettenStand vorher, LieferantDokument vorhandenes,
                    LieferantGeschaeftsdokument eigene, BelegAenderungen aenderungen) {
        KettenStand jetzt = KettenStand.von(beleg);
        if (vorher != null && istZahlbar(vorhandenes)) {
            aenderungen.merke("Bezahlt laut Beleg", vorher.zahlstand().bezahlt(), jetzt.zahlstand().bezahlt());
        }
        if (!belegtZahlung(jetzt, vorhandenes)) {
            beleg.setBezahltDokumentId(null);
            return;
        }
        boolean geradeErst = vorher == null || !belegtZahlung(vorher, vorhandenes);
        if (geradeErst && !istBezahlt(vorhandenes)) {
            aenderungen.vermerke("Schon vorhandene Rechnung vom Lieferanten auf bezahlt gesetzt");
            new Zahlungswahl(true, beleg.getBezahltAm()).wendeAn(beleg, vorhandenes, aenderungen);
            uebernimmGezahlt(eigene, vorhandenes.getGeschaeftsdaten());
        }
        if (istBezahlt(vorhandenes)) {
            beleg.setBezahltDokumentId(vorhandenes.getId());
        }
    }

    /** Was am eigenen Dokument als gezahlt stand (z. B. mit Skonto), gilt weiter, wenn es dieselbe Summe war. */
    private static void uebernimmGezahlt(LieferantGeschaeftsdokument eigene, LieferantGeschaeftsdokument vorhandene) {
        if (eigene != null && Boolean.TRUE.equals(eigene.getBezahlt()) && eigene.getTatsaechlichGezahlt() != null
                && DokumentMerkmale.gleicherBetrag(eigene.getBetragBrutto(), vorhandene.getBetragBrutto())) {
            vorhandene.aendereGezahlt(eigene.getTatsaechlichGezahlt());
            vorhandene.setGezahltBestaetigen(eigene.getGezahltBestaetigen());
        }
    }

    /** Geprüft, ganz für die Firma bezahlt und wirklich dieses Papier mit diesem Betrag? */
    private static boolean belegtZahlung(KettenStand stand, LieferantDokument dokument) {
        if (!stand.geprueft() || !stand.gehoertInKette() || !stand.zahlstand().istBezahlt()
                || stand.zahlstand().teilsPrivat() || !istZahlbar(dokument)) {
            return false;
        }
        DokumentMerkmale papier = DokumentMerkmale.von(dokument);
        return stand.typ() == papier.typ() && Objects.equals(stand.lieferant().getId(), papier.lieferantId())
                && stand.nummer() != null && stand.nummer().equalsIgnoreCase(papier.nummer())
                && DokumentMerkmale.gleicherBetrag(stand.bruttoVoll(), papier.brutto());
    }

    static boolean istBezahlt(LieferantDokument dokument) {
        return istZahlbar(dokument) && Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getBezahlt());
    }

    /**
     * Kann dieses Dokument bezahlt oder offen sein? Es zählt die Art, wie sie am Dokument steht: Ohne erkannte Art
     * steht es nie in den Offenen Posten.
     */
    static boolean istZahlbar(LieferantDokument dokument) {
        return KettenStand.istZahlbar(dokument.getTyp()) && dokument.getGeschaeftsdaten() != null;
    }

    private static ResponseStatusException konflikt() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Die Rechnung wird gerade gespeichert. Bitte versuche es gleich noch einmal.");
    }
}
