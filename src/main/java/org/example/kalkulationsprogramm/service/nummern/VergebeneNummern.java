package org.example.kalkulationsprogramm.service.nummern;

import java.util.List;
import java.util.function.Predicate;

import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentAuditRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Ist eine Nummer schon vergeben? Dokumentnummern gelten auch dann als vergeben, wenn der Entwurf
 * gelöscht ist: Sein Eintrag im Prüfprotokoll bleibt, und dieselbe Nummer darf nie für zwei Dokumente
 * stehen (GoBD).
 */
@Component
@RequiredArgsConstructor
class VergebeneNummern {

    private final ProjektRepository projektRepository;
    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    private final AusgangsGeschaeftsDokumentAuditRepository auditRepository;
    private final AnfrageRepository anfrageRepository;

    /** Prüfung zu einer Basis (ausgefülltes Muster ohne Präfix und Suffix) nach dieser Regel. */
    Predicate<String> nach(NummernRegelWerte regel) {
        return switch (regel.bereich()) {
            case AUFTRAG -> basis -> projektRepository.existsByAuftragsnummer(regel.praefix() + basis + regel.suffix());
            case ANFRAGE -> basis -> anfrageRepository.existsByAnfragenummer(regel.praefix() + basis + regel.suffix());
            // Alle Dokumenttypen zählen gemeinsam: Eine Zahl ist weg, sobald sie irgendein Typ trägt.
            case DOKUMENT -> basis -> dokumentRepository.existsByNummerBasis(basis)
                    || dokumentVergeben(regel.dokumentPraefixe().values().stream().distinct()
                            .map(praefix -> praefix + basis + regel.suffix()).toList());
        };
    }

    boolean dokumentVergeben(List<String> nummern) {
        return dokumentRepository.existsByDokumentNummerIn(nummern) || auditRepository.existsByDokumentNummerIn(nummern);
    }
}
