package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;

/**
 * Ist nach einer Berichtigung alles Bestellte da? Vom Hinweis hängt ab, ob die Lieferung als Teillieferung gilt. Reine
 * Rechnung auf der Kopie von damals; was dort unsicher war, bleibt unsicher.
 */
final class HinweisNachBerichtigung {

    /** Nur diese sagen etwas über die Menge aus. */
    private static final Set<WareneingangHinweis> MENGE = EnumSet.of(WareneingangHinweis.NOCH_OFFEN,
            WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN, WareneingangHinweis.MEHR_ALS_BESTELLT);

    private HinweisNachBerichtigung() {
    }

    /** @param geaendert Positionen mit neuer Menge, schon übernommen */
    static void rechneNeu(WareneingangKontrolle kontrolle, List<WareneingangPosition> geaendert) {
        for (WareneingangPosition position : geaendert) {
            if (!vergleichbar(position)) {
                continue;
            }
            List<WareneingangPosition> zeilen = kontrolle.getPositionen().stream()
                    .filter(p -> p == position || vergleichbar(p) && derselbeArtikel(p, position)).toList();
            int vergleich = zeilen.stream().map(WareneingangPosition::getAngekommen)
                    .reduce(schonGeliefert(position), BigDecimal::add).compareTo(position.getBestellt());
            zeilen.forEach(p -> p.setHinweis(hinweis(p, vergleich)));
        }
    }

    private static boolean vergleichbar(WareneingangPosition p) {
        return p.getBestellt() != null && p.getAngekommen() != null
                && (p.getHinweis() == null || MENGE.contains(p.getHinweis()))
                && Mengeneinheit.gleich(p.getEinheit(), p.getBestelltEinheit());
    }

    private static boolean derselbeArtikel(WareneingangPosition a, WareneingangPosition b) {
        return a.getBestellt().compareTo(b.getBestellt()) == 0 && Bestellposition.derselbeArtikel(
                RechnungsRueckstellung.alsWare(a), RechnungsRueckstellung.alsWare(b));
    }

    private static BigDecimal schonGeliefert(WareneingangPosition p) {
        return Objects.requireNonNullElse(p.getSchonGeliefert(), BigDecimal.ZERO);
    }

    private static WareneingangHinweis hinweis(WareneingangPosition p, int vergleich) {
        if (vergleich == 0) {
            return null;
        }
        if (vergleich > 0) {
            return WareneingangHinweis.MEHR_ALS_BESTELLT;
        }
        return p.getLautLieferschein() == null && p.getAngekommen().signum() == 0
                ? WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN : WareneingangHinweis.NOCH_OFFEN;
    }
}
