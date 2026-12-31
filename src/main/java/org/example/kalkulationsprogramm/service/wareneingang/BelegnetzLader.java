package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.BelegnetzRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.springframework.stereotype.Component;

/**
 * Lädt zu vielen Rechnungen oder Lieferungen die Verknüpfungen, eine Stufe nach der anderen. Die Zahl der Abfragen
 * hängt nur davon ab, wie oft eine Bestellung geändert wurde, nicht davon, wie viele Belege die Liste hat.
 */
@Component
@RequiredArgsConstructor
class BelegnetzLader {

    private final BelegnetzRepository verknuepfungen;
    private final LieferantDokumentErsetzungRepository ersetzungen;

    /** Mit den Lieferungen dieser Rechnungen und ihrer Bestellung und den anderen Rechnungen darüber. */
    Belegnetz zuRechnungen(Collection<Long> rechnungIds) {
        Belegnetz netz = beginne(rechnungIds);
        ladeLieferungenUndRechnungen(netz);
        return mitErsetzungen(netz);
    }

    /** Mit den Lieferungen, Bestellungen und Rechnungen dieser Werkstoffzeugnisse. */
    Belegnetz zuZeugnissen(Collection<Long> zeugnisIds) {
        return zuRechnungen(zeugnisIds);
    }

    /** Wie {@link #zuRechnungen}, dazu die Werkstoffzeugnisse daran mit allen ihren Belegen. */
    Belegnetz zeugnisseZuRechnungen(Collection<Long> rechnungIds) {
        Belegnetz netz = beginne(rechnungIds);
        ladeLieferungenUndRechnungen(netz);
        erweitere(netz, LieferantDokumentTyp.WERKSTOFFZEUGNIS);
        ladeLieferungenUndRechnungen(netz);
        return mitErsetzungen(netz);
    }

    private void ladeLieferungenUndRechnungen(Belegnetz netz) {
        erweitere(netz, LieferantDokumentTyp.LIEFERSCHEIN);
        ladeBestellungen(netz);
        erweitere(netz, LieferantDokumentTyp.LIEFERSCHEIN);
        erweitere(netz, LieferantDokumentTyp.RECHNUNG);
        // Die anderen Rechnungen können eigene Lieferscheine haben, die nicht an dieser Bestellung hängen.
        erweitere(netz, LieferantDokumentTyp.LIEFERSCHEIN);
    }

    /** Mit den Rechnungen, die zu diesen Lieferungen gehören können. */
    Belegnetz zuLieferungen(Collection<Long> lieferungIds) {
        Belegnetz netz = beginne(lieferungIds);
        ladeBestellungen(netz);
        // Die Rechnung kann an einem anderen Exemplar desselben Lieferscheins hängen.
        erweitere(netz, LieferantDokumentTyp.LIEFERSCHEIN);
        erweitere(netz, LieferantDokumentTyp.RECHNUNG);
        return mitErsetzungen(netz);
    }

    private Belegnetz beginne(Collection<Long> ids) {
        Belegnetz netz = new Belegnetz();
        netz.nimmAuf(InBloecken.lade(ids, verknuepfungen::findeKnoten));
        lade(netz, ids);
        return netz;
    }

    /** Auftragsbestätigungen hängen aneinander, wenn eine die andere ersetzt; deshalb bis zum Ende der Reihe. */
    private void ladeBestellungen(Belegnetz netz) {
        while (erweitere(netz, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG)) {
            // Jede Runde lädt nur, was die vorige gefunden hat.
        }
    }

    /** @return {@code false}, wenn von dieser Art schon alles geladen war */
    private boolean erweitere(Belegnetz netz, LieferantDokumentTyp typ) {
        Set<Long> neu = netz.alle(typ).stream().filter(id -> !netz.istGeladen(id)).collect(Collectors.toSet());
        lade(netz, neu);
        return !neu.isEmpty();
    }

    private void lade(Belegnetz netz, Collection<Long> ids) {
        netz.nimmAuf(ids, InBloecken.lade(ids, verknuepfungen::findeZiele));
        netz.nimmAuf(ids, InBloecken.lade(ids, verknuepfungen::findeVerweisende));
    }

    private Belegnetz mitErsetzungen(Belegnetz netz) {
        List<LieferantDokumentErsetzung> bestaetigte = InBloecken.lade(
                netz.alle(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG), ersetzungen::findeBestaetigte);
        netz.merkeErsetzungen(LieferantDokumentErsetzungRepository.altZuNeu(bestaetigte));
        return netz;
    }
}
