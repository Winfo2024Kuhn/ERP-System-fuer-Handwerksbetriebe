package org.example.kalkulationsprogramm.service.terminkalender;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.example.kalkulationsprogramm.dto.kalender.AnfrageFristDto;
import org.example.kalkulationsprogramm.dto.kalender.AnfrageFristVorschauDto;
import org.example.kalkulationsprogramm.dto.kalender.KalenderEinstellungenDto;
import org.example.kalkulationsprogramm.dto.kalender.KalenderSichtregelDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.sichtregel.SichtregelVerwaltung;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Einstellungen → Kalender (nur Admins, das prüft die {@code SecurityConfig}): Antwortfrist für Website-Anfragen
 * und „Wer sieht was“ je {@link KalenderSichtArt}. Erst wird alles geprüft, dann alles in einer Transaktion
 * gespeichert.
 */
@Service
@RequiredArgsConstructor
public class KalenderEinstellungService {

    static final String UNBEKANNTE_ART = "Unbekannte Art im Kalender.";
    private static final List<SichtBereich> BEREICHE = Arrays.stream(KalenderSichtArt.values())
            .map(KalenderSichtArt::bereich)
            .toList();

    private final AnfrageAntwortFrist antwortFrist;
    private final SichtregelVerwaltung sichtregelVerwaltung;
    private final Clock clock;

    @Transactional(readOnly = true)
    public KalenderEinstellungenDto lese() {
        AnfrageFristEinstellung frist = antwortFrist.einstellung();
        Map<SichtBereich, Sichtregel> regeln = sichtregelVerwaltung.lade(BEREICHE);
        List<KalenderSichtregelDto> sichtregeln = Arrays.stream(KalenderSichtArt.values())
                .map(art -> alsDto(art, regeln.get(art.bereich())))
                .toList();
        return new KalenderEinstellungenDto(
                new AnfrageFristDto(frist.aktiv(), frist.vonWerktage(), frist.bisWerktage()), sichtregeln);
    }

    /** Speichert Frist und Regeln; fehlende Arten bleiben unverändert. Antwort = gespeicherter Stand. */
    @Transactional
    public KalenderEinstellungenDto speichere(KalenderEinstellungenDto eingabe) {
        AnfrageFristEinstellung frist = frist(eingabe.anfrageFrist());
        Map<KalenderSichtArt, KalenderSichtregelDto> regeln = regeln(eingabe.sichtregeln());
        if (frist != null) {
            antwortFrist.speichere(frist);
        }
        regeln.forEach((art, regel) -> sichtregelVerwaltung.speichere(art.bereich(),
                Boolean.TRUE.equals(regel.nurAbteilungen()), regel.abteilungIds()));
        return lese();
    }

    /** Datum des Rückmelde-Termins für eine heute eingehende Anfrage; ohne Wert mit der gespeicherten Frist. */
    public AnfrageFristVorschauDto vorschau(Integer bisWerktage) {
        LocalDate heute = LocalDate.now(clock);
        return new AnfrageFristVorschauDto(bisWerktage == null
                ? antwortFrist.datumFuer(heute)
                : antwortFrist.datumFuer(heute, bisWerktage));
    }

    private static AnfrageFristEinstellung frist(AnfrageFristDto dto) {
        if (dto == null) {
            return null;
        }
        if (dto.vonWerktage() == null || dto.bisWerktage() == null) {
            throw new UngueltigeEingabeException(AnfrageAntwortFrist.MELDUNG_GRENZEN);
        }
        AnfrageAntwortFrist.pruefeWerktage(dto.vonWerktage());
        AnfrageAntwortFrist.pruefeWerktage(dto.bisWerktage());
        if (dto.vonWerktage() > dto.bisWerktage()) {
            throw new UngueltigeEingabeException(AnfrageAntwortFrist.MELDUNG_REIHENFOLGE);
        }
        return new AnfrageFristEinstellung(Boolean.TRUE.equals(dto.aktiv()), dto.vonWerktage(), dto.bisWerktage());
    }

    private static Map<KalenderSichtArt, KalenderSichtregelDto> regeln(List<KalenderSichtregelDto> eingabe) {
        Map<KalenderSichtArt, KalenderSichtregelDto> regeln = new LinkedHashMap<>();
        if (eingabe == null) {
            return regeln;
        }
        for (KalenderSichtregelDto regel : eingabe) {
            if (regel == null) {
                continue;
            }
            regeln.put(art(regel.art()), regel);
        }
        return regeln;
    }

    private static KalenderSichtArt art(String text) {
        if (text != null) {
            for (KalenderSichtArt art : KalenderSichtArt.values()) {
                if (art.name().equals(text.trim())) {
                    return art;
                }
            }
        }
        throw new UngueltigeEingabeException(UNBEKANNTE_ART);
    }

    private static KalenderSichtregelDto alsDto(KalenderSichtArt art, Sichtregel regel) {
        boolean nur = regel != null && regel.isNurAbteilungen();
        List<Long> ids = new ArrayList<>(nur ? regel.getAbteilungIds() : Set.of());
        ids.sort(Long::compareTo);
        return new KalenderSichtregelDto(art.name(), nur, ids);
    }
}
