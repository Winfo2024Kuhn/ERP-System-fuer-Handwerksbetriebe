package org.example.kalkulationsprogramm.service.skonto;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.FreigabeQuellTyp;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Findet, was dem Kunden in einem Vorgang zuletzt an Skonto zugesagt wurde (Issue #472). */
@Component
@RequiredArgsConstructor
public class SkontoZusagen {

    private final DokumentFreigabeRepository freigaben;

    /**
     * Sucht das nächste nicht stornierte Dokument der Vorgängerkette, das Skonto tragen kann. Ob es gedruckt,
     * übergeben oder verschickt wurde, zählt nicht: Auf Papier übergeben hinterlässt es keine Spur, und der Kunde kennt
     * es trotzdem. Lädt die Kette Schritt für Schritt nach, deshalb nicht für Listen.
     *
     * @return leer ohne solches Dokument oder wenn dort kein Skonto steht
     */
    public Optional<SkontoZusage> fuer(AusgangsGeschaeftsDokument dokument) {
        if (SkontoAnlass.fuer(dokument.getTyp()) == SkontoAnlass.KEINER) {
            return Optional.empty();
        }
        return naechstes(dokument, d -> !d.isStorniert()).filter(d -> skonto(d).istVorhanden())
                .map(d -> SkontoZusage.aus(d, skonto(d)));
    }

    /** Der Vorgänger, dessen Skonto ein neues Dokument übernimmt; Gutschrift und Storno werden übersprungen. */
    Optional<AusgangsGeschaeftsDokument> vorgaenger(AusgangsGeschaeftsDokument dokument) {
        return naechstes(dokument, d -> true);
    }

    private static Optional<AusgangsGeschaeftsDokument> naechstes(AusgangsGeschaeftsDokument dokument,
            Predicate<AusgangsGeschaeftsDokument> passt) {
        Set<AusgangsGeschaeftsDokument> besucht = new HashSet<>();
        besucht.add(dokument);
        for (AusgangsGeschaeftsDokument d = dokument.getVorgaenger(); d != null && besucht.add(d);
                d = d.getVorgaenger()) {
            if (SkontoAnlass.fuer(d.getTyp()) != SkontoAnlass.KEINER && passt.test(d)) {
                return Optional.of(d);
            }
        }
        return Optional.empty();
    }

    /**
     * Skonto eines Dokuments, auch {@link Skonto#KEINES}. Hat der Kunde online angenommen, zählt, was er dabei gesehen
     * hat, auch wenn das Dokument zwischen Versand und Annahme geändert wurde.
     */
    Skonto skonto(AusgangsGeschaeftsDokument dokument) {
        return angenommen(dokument).orElseGet(dokument::skonto);
    }

    private Optional<Skonto> angenommen(AusgangsGeschaeftsDokument dokument) {
        if (!dokument.isDigitalAngenommen() || dokument.getId() == null) {
            return Optional.empty();
        }
        return freigaben.findByQuelle(FreigabeQuellTyp.AUSGANGS_DOKUMENT, List.of(dokument.getId())).stream()
                .filter(f -> f.getStatus() == FreigabeStatus.ACCEPTED)
                .max(Comparator.comparing(DokumentFreigabe::getAkzeptiertAm,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(DokumentFreigabe::skonto);
    }
}
