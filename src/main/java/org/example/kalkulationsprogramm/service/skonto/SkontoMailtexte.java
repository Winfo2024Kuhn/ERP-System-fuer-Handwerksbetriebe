package org.example.kalkulationsprogramm.service.skonto;

import java.time.LocalDate;
import java.util.Map;

import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** Skonto-Platzhalter für die Mail zu einem gespeicherten Dokument, mit denselben Werten wie im PDF. */
@Service
@RequiredArgsConstructor
public class SkontoMailtexte {

    private final AusgangsGeschaeftsDokumentRepository dokumente;
    private final AusgangsGeschaeftsDokumentService dokumentService;

    /**
     * @param mailart Dokumentart der Mail; eine Mahnung zu einer Rechnung nennt kein Skonto
     * @param nummer Nummer aus der Anfrage; passt sie nicht zur ID, bleibt alles leer (die ID kann auch ein
     *               hochgeladenes Dokument meinen)
     * @param datum  Datum, mit dem die Rechnung verschickt wird; {@code null} = gespeichertes Datum
     */
    @Transactional(readOnly = true)
    public Map<String, String> fuer(String mailart, Long dokumentId, String nummer, LocalDate datum) {
        if (SkontoAnlass.fuer(mailart) == SkontoAnlass.KEINER || dokumentId == null || nummer == null
                || nummer.isBlank()) {
            return SkontoTexte.leer();
        }
        return dokumente.findById(dokumentId).filter(d -> nummer.equals(d.getDokumentNummer()))
                .map(d -> SkontoTexte.platzhalter(d.skonto(), SkontoAnlass.fuer(d.getTyp()),
                        datum != null ? datum : d.getDatum(), dokumentService.angezeigterBrutto(d)))
                .orElseGet(SkontoTexte::leer);
    }
}
