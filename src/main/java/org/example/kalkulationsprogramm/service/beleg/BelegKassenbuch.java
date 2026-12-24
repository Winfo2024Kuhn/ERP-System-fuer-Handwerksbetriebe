package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KassenbuchMonatsabschlussRepository;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Das Kassenbuch: geprüfte Bar-Bewegungen (Kasse, Privatentnahme, Privateinlage) im Zeitraum, chronologisch, mit
 * laufendem Bestand, Summen je Art und dem letzten Monatsabschluss. Liest nur.
 */
@Service
@RequiredArgsConstructor
public class BelegKassenbuch {

    private static final List<BelegKategorie> BAR_KATEGORIEN = List.of(
            BelegKategorie.KASSE_EINNAHME,
            BelegKategorie.KASSE_AUSGABE,
            BelegKategorie.PRIVATENTNAHME,
            BelegKategorie.PRIVATEINLAGE);

    private final BelegRepository belegRepository;
    private final KassenbuchMonatsabschlussRepository monatsabschlussRepository;

    /** @param von ohne Startdatum beginnt der Bestand bei 0; {@code bis} ohne Ende bis heute und später */
    @Transactional(readOnly = true)
    public BelegDto.KassenbuchResponse kassenbuch(LocalDate von, LocalDate bis) {
        List<Beleg> belege = belegRepository.findValidierteByKategorien(BelegStatus.VALIDIERT, BAR_KATEGORIEN);

        // Anfangsbestand: alle Bar-Bewegungen vor dem Startdatum.
        BigDecimal saldoStart = BigDecimal.ZERO;
        if (von != null) {
            for (Beleg b : belege) {
                if (b.getBelegDatum() != null && b.getBelegDatum().isBefore(von)) {
                    saldoStart = saldoStart.add(mitVorzeichen(b));
                }
            }
        }

        List<Beleg> imZeitraum = new ArrayList<>();
        for (Beleg b : belege) {
            LocalDate d = b.getBelegDatum();
            if (d == null) continue;
            if (von != null && d.isBefore(von)) continue;
            if (bis != null && d.isAfter(bis)) continue;
            imZeitraum.add(b);
        }
        imZeitraum.sort(Comparator
                .comparing(Beleg::getBelegDatum, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(Beleg::getId));

        BigDecimal saldo = saldoStart;
        BigDecimal sumEin = BigDecimal.ZERO;
        BigDecimal sumAus = BigDecimal.ZERO;
        BigDecimal sumPriv = BigDecimal.ZERO;
        BigDecimal sumPrivEinlage = BigDecimal.ZERO;

        List<BelegDto.KassenBewegung> bewegungen = new ArrayList<>(imZeitraum.size());
        for (Beleg b : imZeitraum) {
            BigDecimal signed = mitVorzeichen(b);
            saldo = saldo.add(signed);
            switch (b.getBelegKategorie()) {
                case KASSE_EINNAHME -> sumEin = sumEin.add(nullSafe(b.getBetragBrutto()));
                case KASSE_AUSGABE -> sumAus = sumAus.add(nullSafe(b.getBetragBrutto()));
                case PRIVATENTNAHME -> sumPriv = sumPriv.add(nullSafe(b.getBetragBrutto()));
                case PRIVATEINLAGE -> sumPrivEinlage = sumPrivEinlage.add(nullSafe(b.getBetragBrutto()));
                default -> {
                    // andere Kategorien sind hier nicht enthalten
                }
            }
            bewegungen.add(BelegDto.KassenBewegung.builder()
                    .belegId(b.getId())
                    .datum(b.getBelegDatum())
                    .kategorie(b.getBelegKategorie().name())
                    .beschreibung(b.getBeschreibung() != null ? b.getBeschreibung() : b.getBelegNummer())
                    .lieferantName(b.getLieferant() != null ? b.getLieferant().getLieferantenname() : null)
                    .betrag(signed.setScale(2, RoundingMode.HALF_UP))
                    .saldoNachher(saldo.setScale(2, RoundingMode.HALF_UP))
                    .laufendeNummer(b.getLaufendeNummer())
                    .festgeschrieben(b.istFestgeschrieben())
                    .sachkontoNummer(b.getSachkonto() != null ? b.getSachkonto().getNummer() : null)
                    .sachkontoBezeichnung(b.getSachkonto() != null ? b.getSachkonto().getBezeichnung() : null)
                    .zahlungsart(b.getZahlungsart())
                    .mwstSatz(MwstSatz.alsProzent(b.getMwstSatz()))
                    .mwstBetrag(differenzMwst(b))
                    .stornoFuerBelegId(b.getStornoFuerBelegId())
                    .storniertDurchBelegId(b.getStorniertDurchBelegId())
                    .build());
        }

        int offene = (int) imZeitraum.stream().filter(b -> !b.istFestgeschrieben()).count();

        return BelegDto.KassenbuchResponse.builder()
                .saldoStart(saldoStart.setScale(2, RoundingMode.HALF_UP))
                .saldoEnde(saldo.setScale(2, RoundingMode.HALF_UP))
                .summeEinnahmen(sumEin.setScale(2, RoundingMode.HALF_UP))
                .summeAusgaben(sumAus.setScale(2, RoundingMode.HALF_UP))
                .summePrivatentnahmen(sumPriv.setScale(2, RoundingMode.HALF_UP))
                .summePrivateinlagen(sumPrivEinlage.setScale(2, RoundingMode.HALF_UP))
                .bewegungen(bewegungen)
                .letzterAbschluss(monatsabschlussRepository.findFirstByOrderByJahrDescMonatDesc()
                        .map(m -> m.getJahr() + "-" + String.format("%02d", m.getMonat()))
                        .orElse(null))
                .offeneBewegungen(offene)
                .build();
    }

    /** MwSt aus Brutto minus Netto, wenn beides am Beleg steht. Auch vom Steuerberater-Export genutzt. */
    static BigDecimal differenzMwst(Beleg b) {
        BigDecimal brutto = b.getBetragBrutto();
        BigDecimal netto = b.getBetragNetto();
        if (brutto == null || netto == null) return null;
        return brutto.subtract(netto);
    }

    private static BigDecimal mitVorzeichen(Beleg b) {
        BigDecimal brutto = nullSafe(b.getBetragBrutto());
        return b.getBelegKategorie().istAusgang() ? brutto.negate() : brutto;
    }

    private static BigDecimal nullSafe(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
