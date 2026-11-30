package org.example.kalkulationsprogramm.service.verrechnungslohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Laufende Kosten eines Jahres aus Belegen und Lieferantenrechnungen auf Gemeinkosten-
 * (Fixkosten-)Kostenstellen – die Quelle, solange es für das Jahr keine zählende BWA gibt, und
 * sonst nur die Vergleichszahl. Rechenlogik unverändert aus dem früheren VerrechnungslohnService.
 * Kostenstellen ohne Betrag erscheinen mit 0, damit der Rechner „fehlt vermutlich“ zeigen kann.
 */
@Component
@RequiredArgsConstructor
public class VerrechnungslohnGemeinkostenBlock {

    private final LieferantDokumentProjektAnteilRepository anteilRepository;
    private final BelegRepository belegRepository;
    private final BelegKostenstellenAnteilRepository belegKostenstellenAnteilRepository;
    private final KostenstelleRepository kostenstelleRepository;

    /** Jahresbetrag je Kostenstelle; {@code gestreckt} = über mehrere Jahre verteilt. */
    public record Posten(Long kostenstelleId, String bezeichnung, BigDecimal betrag, boolean gestreckt) {
    }

    /** @param summe ungerundete Summe aller Posten */
    public record Ergebnis(List<Posten> posten, BigDecimal summe) {
    }

    private static final class Topf {
        final Long id;
        final String bezeichnung;
        BigDecimal betrag = BigDecimal.ZERO;
        boolean gestreckt;

        Topf(Long id, String bezeichnung) {
            this.id = id;
            this.bezeichnung = bezeichnung;
        }
    }

    public Ergebnis berechne(int jahr) {
        Map<Long, Topf> proKs = new LinkedHashMap<>();
        BigDecimal summe = BigDecimal.ZERO;

        // 1) Lieferantenrechnungen ueber LieferantDokumentProjektAnteil; Jahr und Fixkosten filtert die Abfrage.
        for (LieferantDokumentProjektAnteil anteil : anteilRepository.findAktiveFixkostenAnteileImJahr(jahr)) {
            Kostenstelle ks = anteil.getKostenstelle();
            BigDecimal jahresAnteil = nz(anteil.getJahresanteil());
            summe = summe.add(jahresAnteil);
            Topf topf = topf(proKs, ks);
            topf.betrag = topf.betrag.add(jahresAnteil);
            topf.gestreckt |= anteil.getStreckungJahre() != null && anteil.getStreckungJahre() > 1;
        }

        // 2) Belege mit Fixkosten-Kostenstelle: NETTO-Buchungsbetrag (bei Mischbons nur der
        //    Firmenanteil). Ueber die direkte Kostenstelle zaehlt nur der Teil, der NICHT auf
        //    Kostenstellen aufgeteilt ist (voll aufgeteilt -> 0, teilweise -> Rest) -- sonst
        //    doppelt mit Punkt 3.
        LocalDate von = LocalDate.of(jahr, 1, 1);
        LocalDate bis = LocalDate.of(jahr, 12, 31);
        Map<Long, BigDecimal> bereitsAufgeteilt = new HashMap<>();
        for (Object[] zeile : belegKostenstellenAnteilRepository.summiereAufgeteilteBetraegeProBelegImZeitraum(von, bis)) {
            if (zeile == null || zeile.length < 2 || zeile[0] == null) continue;
            bereitsAufgeteilt.put((Long) zeile[0], nz((BigDecimal) zeile[1]));
        }
        for (Beleg beleg : belegRepository.findValidierteFixkostenBelegeImZeitraum(von, bis)) {
            BigDecimal gesamt = nz(beleg.getBuchungsbetragNetto());
            if (gesamt.signum() <= 0) continue;
            BigDecimal basis = gesamt.subtract(nz(bereitsAufgeteilt.get(beleg.getId())));
            if (basis.signum() <= 0) continue;
            summe = summe.add(basis);
            Topf topf = topf(proKs, beleg.getKostenstelle());
            topf.betrag = topf.betrag.add(basis);
        }

        // 3) Beleg-Kostenstellen-Splits (Issue #60), Filter in der Repository-Query.
        for (BelegKostenstellenAnteil anteil : belegKostenstellenAnteilRepository.findAktiveFixkostenAnteileImJahr(jahr)) {
            if (anteil.getKostenstelle() == null) continue;
            BigDecimal jahresAnteil = nz(anteil.getJahresanteil());
            if (jahresAnteil.signum() <= 0) continue;
            summe = summe.add(jahresAnteil);
            Topf topf = topf(proKs, anteil.getKostenstelle());
            topf.betrag = topf.betrag.add(jahresAnteil);
            topf.gestreckt |= anteil.getStreckungJahre() != null && anteil.getStreckungJahre() > 1;
        }

        // 4) Fixkosten-Kostenstellen ohne Buchung im Jahr: mit 0, damit sie im Rechner auffallen.
        for (Kostenstelle ks : kostenstelleRepository.findByIstFixkostenTrueAndAktivTrue()) {
            topf(proKs, ks);
        }

        List<Posten> posten = new ArrayList<>();
        for (Topf t : proKs.values()) {
            posten.add(new Posten(t.id, t.bezeichnung, t.betrag.setScale(2, RoundingMode.HALF_UP), t.gestreckt));
        }
        posten.sort(Comparator.comparing(Posten::bezeichnung, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return new Ergebnis(posten, summe);
    }

    private static Topf topf(Map<Long, Topf> proKs, Kostenstelle ks) {
        return proKs.computeIfAbsent(ks.getId(), id -> new Topf(id, ks.getBezeichnung()));
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
