package org.example.kalkulationsprogramm.service.bgbescheid;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Gewerk;
import org.example.kalkulationsprogramm.repository.BgBescheidWerte;

/**
 * Welcher BG-Satz für ein Jahr gilt – die eine Regel für Stundensatz-Rechner, Erfolgsanalyse und die
 * Übersicht „Unfallversicherung“. Reine Klasse; geladen über {@link BgSatzRegelLader}.
 *
 * <ol>
 *   <li>Bescheid für das Jahr vorhanden → dessen Satz.</li>
 *   <li>sonst der neueste Bescheid eines früheren Jahres,</li>
 *   <li>sonst der älteste Bescheid eines späteren Jahres,</li>
 *   <li>sonst der eigene Satz der Firma, sonst der Satz des Gewerks, sonst 0 %.</li>
 * </ol>
 * Satz eines Bescheids = Beitrag ÷ Lohnsumme × 100, vier Nachkommastellen (HALF_UP).
 */
public final class BgSatzRegel {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    /** Satz und Beitrag eines Bescheids. */
    record BescheidSatz(int jahr, BigDecimal prozent, BigDecimal beitrag) {
    }

    private final List<BescheidSatz> bescheide;
    private final BgSatzHerkunft ohneBescheid;

    private BgSatzRegel(List<BescheidSatz> bescheide, BgSatzHerkunft ohneBescheid) {
        this.bescheide = bescheide;
        this.ohneBescheid = ohneBescheid;
    }

    /**
     * @param bescheide Bescheide in beliebiger Reihenfolge; Einträge ohne Beitrag oder ohne Lohnsumme > 0 zählen nicht
     * @param firma     Firmeninformation für eigenen Satz und Gewerk ({@code null} = keine)
     */
    public static BgSatzRegel aus(List<BgBescheidWerte> bescheide, Firmeninformation firma) {
        List<BescheidSatz> saetze = bescheide.stream()
                .filter(Objects::nonNull)
                .filter(b -> b.beitrag() != null && b.lohnsumme() != null && b.lohnsumme().signum() > 0)
                .map(b -> new BescheidSatz(b.jahr(), satz(b.beitrag(), b.lohnsumme()), b.beitrag()))
                .sorted(Comparator.comparingInt(BescheidSatz::jahr))
                .toList();
        return new BgSatzRegel(saetze, ohneBescheid(firma));
    }

    /** Beitrag ÷ Lohnsumme × 100 auf vier Nachkommastellen. */
    public static BigDecimal satz(BigDecimal beitrag, BigDecimal lohnsumme) {
        return beitrag.multiply(HUNDERT).divide(lohnsumme, 4, RoundingMode.HALF_UP);
    }

    /** Satz für das Jahr nach allen vier Stufen. */
    public BgSatzHerkunft fuerJahr(int jahr) {
        return bescheide.stream().filter(b -> b.jahr() == jahr).findFirst()
                .map(BgSatzRegel::alsHerkunft)
                .orElseGet(() -> ohneEigenenBescheid(jahr));
    }

    /**
     * Beitrag laut Bescheid genau dieses Jahres (Erfolgsanalyse setzt ihn statt Satz × Brutto an), sonst
     * {@code null}. Unbrauchbare Bescheide (Lohnsumme 0) zählen nicht.
     */
    public BigDecimal beitragLautBescheid(int jahr) {
        return bescheide.stream().filter(b -> b.jahr() == jahr).findFirst().map(BescheidSatz::beitrag).orElse(null);
    }

    /** Satz für das Jahr, als gäbe es dessen eigenen Bescheid nicht (Stufen 2–4) – „was ohne Bescheid gälte“. */
    public BgSatzHerkunft ohneEigenenBescheid(int jahr) {
        return neuesterFrueherer(jahr)
                .or(() -> aeltesterSpaeterer(jahr))
                .map(BgSatzRegel::alsHerkunft)
                .orElse(ohneBescheid);
    }

    private Optional<BescheidSatz> neuesterFrueherer(int jahr) {
        return bescheide.stream().filter(b -> b.jahr() < jahr).reduce((erster, zweiter) -> zweiter);
    }

    private Optional<BescheidSatz> aeltesterSpaeterer(int jahr) {
        return bescheide.stream().filter(b -> b.jahr() > jahr).findFirst();
    }

    private static BgSatzHerkunft alsHerkunft(BescheidSatz bescheid) {
        return BgSatzHerkunft.bescheid(bescheid.prozent(), bescheid.jahr());
    }

    private static BgSatzHerkunft ohneBescheid(Firmeninformation firma) {
        if (firma == null) {
            return BgSatzHerkunft.keiner();
        }
        if (firma.getBgSatzOverride() != null) {
            return BgSatzHerkunft.eigenerSatz(firma.getBgSatzOverride());
        }
        Gewerk gewerk = firma.getGewerk();
        if (gewerk != null && gewerk.getBgSatzProzent() != null) {
            return BgSatzHerkunft.gewerk(gewerk.getBgSatzProzent(), gewerk.getName());
        }
        return BgSatzHerkunft.keiner();
    }
}
