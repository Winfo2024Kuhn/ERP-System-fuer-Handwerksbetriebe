package org.example.kalkulationsprogramm.service.verrechnungslohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.repository.BwaPositionRepository;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Jahreswert der laufenden Kosten je {@link BwaKostengruppe} aus den BWAs eines Jahres
 * (Fachregel 2 in {@code docs/stundensatz-rechner-api.md}).
 *
 * <ul>
 *   <li>Zählend sind Summen- und Saldenlisten mit mindestens einer Zeile.</li>
 *   <li>Maßgeblich ist die neueste zählende BWA (höchster Monat m, Jahreswerte ohne Monat = 12,
 *       bei Gleichstand die zuletzt angelegte). Je Zeile gilt der Betrag seit Jahresbeginn; eine
 *       Zeile nur mit Monatsbetrag (z. B. von Hand) zählt als Monatsbetrag × m.</li>
 *   <li>Hat keine Zeile dieser BWA einen Betrag seit Jahresbeginn, werden die Monatsbeträge aller
 *       zählenden BWAs summiert (je Monat nur die zuletzt angelegte); m = Anzahl dieser Monate.</li>
 *   <li>Der Wert wird × 12 / m aufs Jahr gerechnet ({@code hochgerechnet}, wenn m &lt; 12).</li>
 *   <li>Eine Gruppe fällt nie unter 0: Gutschriften und der Privatanteil (Verwendung von
 *       Gegenständen, Kfz/Telefon, siehe {@code KontenrahmenZuordnung}) mindern sie höchstens bis 0.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class BwaGemeinkostenQuelle {

    private static final BigDecimal ZWOELF = BigDecimal.valueOf(12);

    private final BwaUploadRepository uploads;
    private final BwaPositionRepository positionen;

    /**
     * @param monat       Monat der maßgeblichen BWA, {@code null} bei Jahreswerten
     * @param anzahlMonate m
     * @param faktor      12 / m auf 4 Stellen
     * @param betraege    Jahreswert je Kostengruppe (nur Gruppen mit Zeilen), auf 2 Stellen
     * @param leseQuelle  überwiegende Quelle der Zeilen der maßgeblichen BWA
     */
    public record BwaJahreswert(Long bwaId, Integer monat, int anzahlMonate, boolean hochgerechnet,
                                BigDecimal faktor, Map<BwaKostengruppe, BigDecimal> betraege,
                                BwaLeseQuelle leseQuelle) {
    }

    private record Wert(BwaKostengruppe gruppe, BigDecimal monat, BigDecimal kumuliert, BwaLeseQuelle quelle) {
    }

    public Optional<BwaJahreswert> fuerJahr(int jahr) {
        List<BwaUpload> zaehlend = uploads.findZaehlendeMitZeilen(jahr);
        if (zaehlend.isEmpty()) {
            return Optional.empty();
        }
        Map<Long, List<Wert>> werte = new HashMap<>();
        for (Object[] z : positionen.werteFuerRechner(zaehlend.stream().map(BwaUpload::getId).toList())) {
            werte.computeIfAbsent((Long) z[0], id -> new ArrayList<>())
                    .add(new Wert((BwaKostengruppe) z[1], (BigDecimal) z[2], (BigDecimal) z[3], (BwaLeseQuelle) z[4]));
        }
        Comparator<BwaUpload> neueste = Comparator.comparingInt(BwaGemeinkostenQuelle::monate)
                .thenComparing(BwaUpload::getId);
        BwaUpload massgeblich = zaehlend.stream().max(neueste).orElseThrow();
        List<Wert> zeilen = werte.getOrDefault(massgeblich.getId(), List.of());

        Map<BwaKostengruppe, BigDecimal> summen = new EnumMap<>(BwaKostengruppe.class);
        int m;
        if (zeilen.stream().anyMatch(w -> w.kumuliert() != null)) {
            m = monate(massgeblich);
            for (Wert w : zeilen) {
                BigDecimal betrag = w.kumuliert() != null ? w.kumuliert()
                        : nz(w.monat()).multiply(BigDecimal.valueOf(m));
                summen.merge(w.gruppe(), betrag, BigDecimal::add);
            }
        } else if (massgeblich.getMonat() == null) {
            // Jahreswerte ohne Betrag seit Jahresbeginn: die Beträge sind schon das ganze Jahr.
            m = 12;
            for (Wert w : zeilen) {
                summen.merge(w.gruppe(), nz(w.monat()), BigDecimal::add);
            }
        } else {
            Map<Integer, BwaUpload> jeMonat = new HashMap<>();
            for (BwaUpload b : zaehlend) {
                if (b.getMonat() != null) {
                    jeMonat.merge(b.getMonat(), b, (alt, neu) -> neu.getId() > alt.getId() ? neu : alt);
                }
            }
            m = jeMonat.size();
            for (BwaUpload b : jeMonat.values()) {
                for (Wert w : werte.getOrDefault(b.getId(), List.of())) {
                    summen.merge(w.gruppe(), nz(w.monat()), BigDecimal::add);
                }
            }
        }
        int monate = Math.max(1, Math.min(12, m));
        Map<BwaKostengruppe, BigDecimal> jahreswerte = new EnumMap<>(BwaKostengruppe.class);
        summen.forEach((gruppe, summe) -> jahreswerte.put(gruppe,
                summe.max(BigDecimal.ZERO).multiply(ZWOELF).divide(BigDecimal.valueOf(monate), 2, RoundingMode.HALF_UP)));
        return Optional.of(new BwaJahreswert(massgeblich.getId(), massgeblich.getMonat(), monate, monate < 12,
                ZWOELF.divide(BigDecimal.valueOf(monate), 4, RoundingMode.HALF_UP), jahreswerte,
                ueberwiegendeQuelle(zeilen)));
    }

    /**
     * Abschreibungen des ganzen Jahres aus dessen Jahresabschluss: nur, wenn die maßgebliche BWA
     * das volle Jahr abdeckt (Stand Dezember, Jahreswerte ohne Monat oder Typ {@code JAEHRLICH} mit
     * Stand Dezember – also nicht hochgerechnet) und dort Abschreibungen über 0 € stehen.
     */
    public Optional<BigDecimal> abschreibungAusJahresabschluss(int jahr) {
        return fuerJahr(jahr)
                .filter(wert -> !wert.hochgerechnet())
                .map(wert -> wert.betraege().getOrDefault(BwaKostengruppe.ABSCHREIBUNG, BigDecimal.ZERO))
                .filter(betrag -> betrag.signum() > 0);
    }

    /** Monate bis zur BWA; Jahreswerte ohne Monat gelten als 12. */
    private static int monate(BwaUpload bwa) {
        return bwa.getMonat() == null ? 12 : bwa.getMonat();
    }

    private static BwaLeseQuelle ueberwiegendeQuelle(List<Wert> zeilen) {
        Map<BwaLeseQuelle, Integer> anzahl = new EnumMap<>(BwaLeseQuelle.class);
        for (Wert w : zeilen) {
            if (w.quelle() != null) {
                anzahl.merge(w.quelle(), 1, Integer::sum);
            }
        }
        return anzahl.entrySet().stream()
                .max(Map.Entry.<BwaLeseQuelle, Integer>comparingByValue()
                        .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
