package org.example.kalkulationsprogramm.service.festekosten;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Year;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.BwaPosition;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenVorschlaegeDto;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenVorschlaegeDto.Quelle;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenVorschlaegeDto.Vorschlag;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.example.kalkulationsprogramm.repository.FesteKostenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vorschläge für feste Kosten aus der neuesten Summen- und Saldenliste mit Zeilen (aktuelles Jahr,
 * sonst Vorjahr; höchster Monat, Jahreswerte ohne Monat = 12, bei Gleichstand die zuletzt angelegte –
 * wie {@code BwaGemeinkostenQuelle}).
 *
 * <p>Vorgeschlagen werden nur Konten mit Betrag seit Jahresbeginn &gt; 0, ohne Gutschrift- und
 * Privatanteil-Konten (89xx) und ohne Konten, die schon als feste Kosten übernommen sind. Fachlich
 * begrenzt (die Kostenkonten einer BWA, unter 60), deshalb ohne Seiten. Nichts wird gespeichert –
 * der Nutzer übernimmt einen Vorschlag selbst.</p>
 */
@Service
public class FesteKostenVorschlaege {

    private final BwaUploadRepository uploads;
    private final FesteKostenRepository festeKosten;
    private final Clock uhr;

    public FesteKostenVorschlaege(BwaUploadRepository uploads, FesteKostenRepository festeKosten, Clock uhr) {
        this.uploads = uploads;
        this.festeKosten = festeKosten;
        this.uhr = uhr;
    }

    @Transactional(readOnly = true)
    public FesteKostenVorschlaegeDto vorschlaege() {
        int jahr = Year.now(uhr).getValue();
        Optional<BwaUpload> quelle = neuesteSusa(jahr).or(() -> neuesteSusa(jahr - 1))
                .flatMap(b -> uploads.findMitPositionen(b.getId()));
        if (quelle.isEmpty()) {
            return new FesteKostenVorschlaegeDto(null, List.of());
        }
        BwaUpload bwa = quelle.get();
        int monate = monate(bwa);
        Set<String> uebernommen = new HashSet<>(festeKosten.uebernommeneKonten());
        Set<String> gesehen = new HashSet<>();
        List<Vorschlag> liste = bwa.getPositionen().stream()
                .filter(p -> p.getKontonummer() != null && !p.getKontonummer().isBlank())
                .filter(p -> p.getBetragKumuliert() != null && p.getBetragKumuliert().signum() > 0)
                .filter(p -> !BwaKontoNamen.istGutschriftOderPrivatanteil(p.getKontonummer().strip()))
                .filter(p -> !uebernommen.contains(p.getKontonummer().strip()))
                .sorted(Comparator.comparing((BwaPosition p) -> p.getKontonummer().strip()))
                .filter(p -> gesehen.add(p.getKontonummer().strip()))
                .map(p -> vorschlag(bwa, p, monate))
                .toList();
        return new FesteKostenVorschlaegeDto(new Quelle(bwa.getJahr(), monate), liste);
    }

    private Optional<BwaUpload> neuesteSusa(int jahr) {
        return uploads.findZaehlendeMitZeilen(jahr).stream()
                .max(Comparator.comparingInt(FesteKostenVorschlaege::monate).thenComparing(BwaUpload::getId));
    }

    private static Vorschlag vorschlag(BwaUpload bwa, BwaPosition p, int monate) {
        String konto = p.getKontonummer().strip();
        BigDecimal bisher = p.getBetragKumuliert().setScale(2, RoundingMode.HALF_UP);
        return new Vorschlag(konto, BwaKontoNamen.name(konto, p.getBezeichnung(), bwa.getKontenrahmen()),
                p.getKostengruppe() == null ? null : p.getKostengruppe().name(), bisher, monate,
                bisher.divide(BigDecimal.valueOf(monate), 2, RoundingMode.HALF_UP),
                BwaKontoNamen.meistMitRechnung(konto, bwa.getKontenrahmen()));
    }

    /** Monate seit Jahresbeginn; Jahreswerte ohne Monat zählen als 12. */
    private static int monate(BwaUpload bwa) {
        Integer monat = bwa.getMonat();
        return monat == null ? 12 : Math.clamp(monat, 1, 12);
    }
}
