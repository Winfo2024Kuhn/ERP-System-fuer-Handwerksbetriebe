package org.example.kalkulationsprogramm.service.mahnwesen;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.dto.mahnwesen.MahnEinstellungDto;
import org.example.kalkulationsprogramm.dto.mahnwesen.MahnEinstellungEingabe;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Liest und speichert, ob und mit welchen Fristen automatisch gemahnt wird. Eigener Weg neben den Firmendaten, damit
 * deren Speichern die Fristen nie anfasst. Das Datum auf einem schon verschickten oder gedruckten Schreiben bleibt.
 * Eine verlängerte Frist schiebt aber auch dort die nächste Stufe hinaus, eine verkürzte zieht sie nicht vor.
 */
@Service
@RequiredArgsConstructor
public class MahnEinstellungService {

    public static final String TAGE_UNGUELTIG = "Trag bei jedem Schritt 1 bis 365 Tage ein.";
    static final String AKTIV_FEHLT = "Wähl aus, ob automatisch gemahnt werden soll.";

    private static final BigDecimal MAX_TAGE = BigDecimal.valueOf(365);

    private final FirmeninformationRepository firmeninformationen;

    @Transactional(readOnly = true)
    public MahnEinstellungDto lese() {
        return alsDto(firmeninformationen.findFirmeninformation().orElseGet(Firmeninformation::new));
    }

    /** @throws ResponseStatusException 400, wenn eine Zahl oder der Schalter fehlt oder eine Zahl nicht passt */
    @Transactional
    public MahnEinstellungDto speichere(MahnEinstellungEingabe eingabe) {
        int bisErinnerung = tage(eingabe.tageBisZahlungserinnerung());
        int erinnerung = tage(eingabe.fristZahlungserinnerung());
        int ersteMahnung = tage(eingabe.fristErsteMahnung());
        int zweiteMahnung = tage(eingabe.fristZweiteMahnung());
        if (eingabe.aktiv() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, AKTIV_FEHLT);
        }
        Firmeninformation firma = firmeninformationen.getOrCreate();
        firma.setMahnverfahrenAktiv(eingabe.aktiv());
        firma.setTageBisZahlungserinnerung(bisErinnerung);
        firma.setzeMahnfristen(erinnerung, ersteMahnung, zweiteMahnung);
        return alsDto(firmeninformationen.save(firma));
    }

    private static MahnEinstellungDto alsDto(Firmeninformation firma) {
        return new MahnEinstellungDto(firma.isMahnverfahrenAktiv(), firma.getTageBisZahlungserinnerung(),
                firma.mahnfristTage(Mahnstufe.ZAHLUNGSERINNERUNG), firma.mahnfristTage(Mahnstufe.ERSTE_MAHNUNG),
                firma.mahnfristTage(Mahnstufe.ZWEITE_MAHNUNG));
    }

    /** Erst der Bereich, dann die Nachkommastellen: So wird eine riesige Zahl wie 1e999999 nie ausgerechnet. */
    private static int tage(BigDecimal wert) {
        if (wert == null || wert.compareTo(BigDecimal.ONE) < 0 || wert.compareTo(MAX_TAGE) > 0
                || wert.stripTrailingZeros().scale() > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, TAGE_UNGUELTIG);
        }
        return wert.intValueExact();
    }
}
