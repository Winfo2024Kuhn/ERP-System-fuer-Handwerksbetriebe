package org.example.kalkulationsprogramm.service.kasse;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.KasseUebersichtDto;
import org.example.kalkulationsprogramm.repository.KasseEinstellungRepository;
import org.example.kalkulationsprogramm.repository.KassenzaehlungRepository;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.beleg.BelegListe;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Sammelt, was die Seite „Kasse“ oben zeigt: Bestand, letzte Zählung, wartende Barbelege und das Ehegattengehalt. */
@Service
@RequiredArgsConstructor
public class KasseUebersicht {

    private final KasseSaldoService saldo;
    private final KassenzaehlungRepository zaehlungen;
    private final BelegListe belege;
    private final KasseEinstellungRepository einstellungen;
    private final EhegattengehaltFaelligkeit faelligkeit;
    private final EhegattengehaltKonfiguration konfiguration;
    private final EhegattengehaltAuszahlung auszahlung;

    @Transactional(readOnly = true)
    public KasseUebersichtDto lade() {
        BigDecimal bestand = saldo.berechneAktuellenSaldo();
        BigDecimal mindestbestand = saldo.getMindestbestand();
        BelegDto.AnzahlEingang wartend = belege.anzahlEingang();
        return new KasseUebersichtDto(bestand, mindestbestand, bestand.compareTo(mindestbestand) < 0,
                zaehlungen.findFirstByOrderByStichtagDescIdDesc()
                        .map(z -> new KasseUebersichtDto.Zaehlung(z.getStichtag(), z.getDifferenz())).orElse(null),
                new KasseUebersichtDto.BarOffen(wartend.bar(), wartend.barSumme()),
                einstellungen.findSingleton().map(this::ehegattengehalt).orElse(null));
    }

    private KasseUebersichtDto.Ehegattengehalt ehegattengehalt(KasseEinstellung einstellung) {
        List<YearMonth> offen = faelligkeit.offeneMonate(einstellung);
        if (offen.isEmpty()) {
            return null;
        }
        YearMonth monat = offen.getFirst();
        EhegattengehaltKonfiguration.Pruefung pruefung = konfiguration.pruefe(einstellung, monat);
        return new KasseUebersichtDto.Ehegattengehalt(monat.toString(),
                pruefung.person() == null ? null : EhegattengehaltKonfiguration.name(pruefung.person()),
                pruefung.betrag(), EhegattengehaltFaelligkeit.faelligAm(einstellung, monat),
                einstellung.getEhegattengehaltZahlweg().name(),
                pruefung.betrag() == null ? BigDecimal.ZERO : auszahlung.fehlbetrag(pruefung.betrag()),
                pruefung.kannBuchen() ? null : EhegattengehaltKonfiguration.text(pruefung), offen.size() - 1);
    }
}
