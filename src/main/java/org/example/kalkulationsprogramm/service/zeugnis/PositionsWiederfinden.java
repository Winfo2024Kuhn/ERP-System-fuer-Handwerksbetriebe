package org.example.kalkulationsprogramm.service.zeugnis;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.zeugnis.MerkmalsVergleich.Grad;
import org.example.kalkulationsprogramm.service.zeugnis.MerkmalsVergleich.Vergleichbar;

/**
 * Welche Zeile eines Belegs ist nach dem erneuten Auslesen welche? Geraten wird nie: Was nicht eindeutig ist, fehlt im
 * Ergebnis. Rein. Der Aufrufer gibt immer alle Zeilen des Belegs hinein, auch die ohne Ziel, sonst fielen
 * Verwechslungen nicht auf (docs/WERKSTOFFZEUGNISSE.md, „Erneutes Auslesen“).
 *
 * <ol>
 * <li><b>Gleiche Zeile:</b> alle Merkmale samt Preisen gleich. Gibt es davon vorher und nachher gleich viele, zählt der
 * Rang in Belegreihenfolge, sonst wird keine davon wiedererkannt.</li>
 * <li><b>Nur der Text anders gelesen</b> (nur Ware): laut {@link MerkmalsVergleich} sicher dasselbe Erzeugnis, auf
 * beiden Seiten der einzige Kandidat, und Menge, Einheit und Gesamtpreis gleich. Kandidaten werden ohne Blick auf Menge
 * und Preis gesucht, sonst machte ein Preis Uneindeutiges scheinbar eindeutig.</li>
 * </ol>
 */
public final class PositionsWiederfinden {

    private static final Pattern LEERRAUM = Pattern.compile("[\\s\\u00A0]++");

    private PositionsWiederfinden() {
    }

    /** Eine Zeile mit Preisen, unabhängig von der Entity: Die alten sind beim Vergleich schon gelöscht. */
    public record Zeile(GespeichertePosition merkmale, BigDecimal einzelpreis, String preiseinheit,
            BigDecimal gesamtpreis) {

        public static Zeile von(LieferantDokumentPosition p) {
            return new Zeile(new GespeichertePosition(p.getId(), p.getGeschaeftsdokument().getId(),
                    p.getPositionsArt(), p.getExterneArtikelnummer(), p.getBezeichnung(), p.getMenge(),
                    p.getMengeneinheit(), p.getWerkstoff(), p.getCharge(), p.getAbmessung()), p.getEinzelpreis(),
                    p.getPreiseinheit(), p.getGesamtpreisNetto());
        }

        private boolean istWare() {
            return merkmale.positionsArt() == null || merkmale.positionsArt() == PositionsArt.WARE;
        }

        /** Alles, was auf dem Beleg steht, in einheitlicher Schreibweise. */
        private List<Object> schluessel() {
            GespeichertePosition m = merkmale;
            return Arrays.asList(istWare() ? PositionsArt.WARE : m.positionsArt(), text(m.bezeichnung()),
                    text(m.externeArtikelnummer()), text(m.werkstoff()), text(m.charge()), text(m.abmessung()),
                    zahl(m.menge()), text(m.mengeneinheit()), zahl(einzelpreis), text(preiseinheit), zahl(gesamtpreis));
        }

        /** Fehlt ein Wert nur auf einer Seite, ist das anders. */
        private boolean gleicheMengeUndGleicherPreis(Zeile andere) {
            return Objects.equals(zahl(merkmale.menge()), zahl(andere.merkmale.menge()))
                    && Objects.equals(text(merkmale.mengeneinheit()), text(andere.merkmale.mengeneinheit()))
                    && Objects.equals(zahl(gesamtpreis), zahl(andere.gesamtpreis));
        }

        /** Zu kurze Chargen wertet {@link MerkmalsVergleich} nicht; stehen zwei verschiedene da, ist es andere Ware. */
        private boolean chargeWiderspricht(Zeile andere) {
            String a = text(merkmale.charge());
            String b = text(andere.merkmale.charge());
            return a != null && b != null && !a.equals(b);
        }

        private static BigDecimal zahl(BigDecimal wert) {
            return wert == null ? null : wert.stripTrailingZeros();
        }

        private static String text(String wert) {
            String einheitlich = wert == null ? ""
                    : LEERRAUM.matcher(wert).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
            return einheitlich.isEmpty() ? null : einheitlich;
        }
    }

    /**
     * @param alt alle bisherigen Zeilen in Belegreihenfolge
     * @param neu alle neu ausgelesenen Zeilen in Belegreihenfolge
     * @return ID der alten Zeile → ID der neuen; nicht sicher Wiedererkanntes fehlt
     */
    public static Map<Long, Long> finde(List<Zeile> alt, List<Zeile> neu) {
        Map<List<Object>, List<Zeile>> alteGruppen = gruppen(alt);
        Map<List<Object>, List<Zeile>> neueGruppen = gruppen(neu);
        Map<Long, Long> gefunden = new HashMap<>();
        Set<Long> erledigt = new HashSet<>();
        alteGruppen.forEach((schluessel, gleiche) -> {
            List<Zeile> jetzt = neueGruppen.getOrDefault(schluessel, List.of());
            if (jetzt.isEmpty()) {
                return;
            }
            // Auch bei anderer Anzahl entschieden: Die zweite Stufe darf daraus keinen Treffer mehr machen.
            gleiche.forEach(z -> erledigt.add(z.merkmale().id()));
            for (int i = 0; gleiche.size() == jetzt.size() && i < gleiche.size(); i++) {
                gefunden.put(gleiche.get(i).merkmale().id(), jetzt.get(i).merkmale().id());
            }
        });
        findeAndersGelesene(alt, neu, erledigt, gefunden);
        return gefunden;
    }

    private static Map<List<Object>, List<Zeile>> gruppen(List<Zeile> zeilen) {
        Map<List<Object>, List<Zeile>> gruppen = new LinkedHashMap<>();
        zeilen.forEach(z -> gruppen.computeIfAbsent(z.schluessel(), k -> new ArrayList<>()).add(z));
        return gruppen;
    }

    private record Kandidat(Zeile zeile, Vergleichbar vergleichbar) {
    }

    private static void findeAndersGelesene(List<Zeile> alt, List<Zeile> neu, Set<Long> erledigt,
            Map<Long, Long> gefunden) {
        if (alt.stream().noneMatch(z -> z.istWare() && !erledigt.contains(z.merkmale().id()))) {
            return;
        }
        List<Kandidat> alte = kandidaten(alt);
        List<Kandidat> neue = kandidaten(neu);
        for (Kandidat a : alte) {
            if (erledigt.contains(a.zeile().merkmale().id())) {
                continue;
            }
            Kandidat n = einziger(a, neue);
            if (n != null && einziger(n, alte) == a && istSicherDasselbe(a, n)
                    && a.zeile().gleicheMengeUndGleicherPreis(n.zeile())) {
                gefunden.put(a.zeile().merkmale().id(), n.zeile().merkmale().id());
            }
        }
    }

    private static List<Kandidat> kandidaten(List<Zeile> zeilen) {
        return zeilen.stream().filter(Zeile::istWare).map(z -> new Kandidat(z, Vergleichbar.von(z.merkmale())))
                .toList();
    }

    /** Der einzige, der auch nur ähnlich ist; {@code null} bei keinem oder mehreren. */
    private static Kandidat einziger(Kandidat gesucht, List<Kandidat> auswahl) {
        Kandidat einziger = null;
        for (Kandidat k : auswahl) {
            if (grad(gesucht, k).reichtFuerVorschlag()) {
                if (einziger != null) {
                    return null;
                }
                einziger = k;
            }
        }
        return einziger;
    }

    private static boolean istSicherDasselbe(Kandidat a, Kandidat b) {
        Grad grad = grad(a, b);
        return grad == Grad.CHARGE || grad.reichtFuerAutomatik() && !a.zeile().chargeWiderspricht(b.zeile());
    }

    private static Grad grad(Kandidat a, Kandidat b) {
        return MerkmalsVergleich.vergleiche(a.vergleichbar(), b.vergleichbar()).grad();
    }
}
