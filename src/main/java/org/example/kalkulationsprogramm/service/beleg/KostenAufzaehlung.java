package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Wohin die Kosten verteilt waren, als Text für den Verlauf („Fuhrpark 60,00 €, Werkstatt 40,00 €“). Mit dem Storno
 * verschwindet die Zuordnung; ohne diesen Text wäre nicht mehr nachzulesen, was sie war.
 */
final class KostenAufzaehlung {

    private KostenAufzaehlung() {
    }

    /** @return nach Namen sortiert; leer, wenn nichts zugeordnet ist */
    static Optional<String> von(Collection<LieferantDokumentProjektAnteil> anteile) {
        return anteile.isEmpty() ? Optional.empty()
                : Optional.of(anteile.stream().map(KostenAufzaehlung::zeile).sorted()
                        .collect(Collectors.joining(", ")));
    }

    private static String zeile(LieferantDokumentProjektAnteil anteil) {
        BigDecimal betrag = anteil.getBerechneterBetrag() != null ? anteil.getBerechneterBetrag()
                : anteil.getAbsoluterBetrag();
        return betrag == null ? ziel(anteil) : ziel(anteil) + String.format(Locale.GERMAN, " %,.2f €", betrag);
    }

    private static String ziel(LieferantDokumentProjektAnteil anteil) {
        if (anteil.getProjekt() != null) {
            return anteil.getProjekt().getBauvorhaben();
        }
        Kostenstelle kostenstelle = anteil.getKostenstelle();
        return kostenstelle == null ? "Ohne Kostenstelle" : kostenstelle.getBezeichnung();
    }
}
