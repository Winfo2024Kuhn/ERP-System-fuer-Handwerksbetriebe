package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.wareneingang.ArtikelZuordnung.Treffer;

/** Wie viel ein Beleg von jedem Artikel nennt, soweit das Programm es sicher weiß. Reine Rechnung ohne Datenbank. */
final class Artikelmengen {

    private final Map<Bestellposition, BigDecimal> mengen = new HashMap<>();
    /** Unsicher zugeordnet, andere Einheit oder nicht lesbar. */
    private final Set<Bestellposition> unklar = new HashSet<>();

    Artikelmengen(ArtikelZuordnung zuordnung, List<GespeichertePosition> zeilen) {
        List<Treffer> treffer = zuordnung.ordneZu(zeilen);
        for (int i = 0; i < zeilen.size(); i++) {
            Bestellposition artikel = treffer.get(i).artikel();
            if (artikel == null) {
                continue;
            }
            Optional<BigDecimal> menge = verrechenbar(zeilen.get(i), artikel);
            if (treffer.get(i).sicher() && menge.isPresent()) {
                mengen.merge(artikel, menge.get(), BigDecimal::add);
            } else {
                unklar.add(artikel);
            }
        }
    }

    /** Leer, wenn der Beleg den Artikel nicht nennt oder eine Zeile davon unklar ist. */
    Optional<BigDecimal> sicher(Bestellposition artikel) {
        return unklar.contains(artikel) ? Optional.empty() : Optional.ofNullable(mengen.get(artikel));
    }

    static Optional<BigDecimal> verrechenbar(GespeichertePosition zeile, Bestellposition artikel) {
        return Mengeneinheit.gleich(zeile.mengeneinheit(), artikel.zeile().mengeneinheit())
                ? Bestellposition.lesbar(zeile.menge()) : Optional.empty();
    }
}
