package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.LangzeitkrankmeldungDto;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.UrlaubInKrankheitDto;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Angaben rund um den nächsten Schritt einer langen Krankheit: eingetragene Tage, Attest, Gespräch, Hinweise. */
@Component
@RequiredArgsConstructor
public class LangzeitkrankmeldungZusatz {

    private final KrankheitstageEintragen eintragen;
    private final UrlaubBeiKrankheit urlaub;

    /** @param dtos in derselben Reihenfolge wie {@code meldungen}; der Urlaub wird für alle auf einmal geladen */
    public void ergaenze(List<LangzeitkrankmeldungDto> dtos, List<Langzeitkrankmeldung> meldungen, boolean mitHinweisen) {
        Map<Long, UrlaubInKrankheitDto> urlaubJeMeldung = urlaub.wartetAufAttest(meldungen);
        for (int i = 0; i < dtos.size(); i++) {
            LangzeitkrankmeldungDto dto = dtos.get(i);
            Langzeitkrankmeldung meldung = meldungen.get(i);
            dto.setKrankheitstageBis(meldung.getKrankheitstageBis());
            dto.setBemFaellig(PhasenVerlauf.bemFaellig(meldung, eintragen.heute()));
            dto.setBemAngebotenAm(meldung.getBemAngebotenAm());
            dto.setAttestBestaetigtAm(meldung.getAttestBestaetigtAm());
            dto.setUrlaubInKrankheit(urlaubJeMeldung.get(meldung.getId()));
            dto.setHinweise(mitHinweisen ? eintragen.hinweise(meldung) : List.of());
        }
    }
}
