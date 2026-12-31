package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Prüft, wie jemand die Kosten eines Belegs aufteilen will: je Anteil genau ein Projekt oder eine Kostenstelle, dazu
 * Prozent oder Betrag. Gleiche Grenzen wie beim Lieferanten-Dokument ({@link LieferantDokumentZuordnungService}).
 */
@Component
@RequiredArgsConstructor
public class BelegAnteilWunsch {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    private final ProjektRepository projekte;
    private final KostenstelleRepository kostenstellen;

    /** Geprüfter Anteil: entweder Projekt oder Kostenstelle, entweder Prozent oder Betrag. */
    record Anteil(Projekt projekt, Kostenstelle kostenstelle, BigDecimal prozent, BigDecimal betrag,
                  String beschreibung, int streckungJahre) {

        /**
         * Trägt eine Kostenstelle den ganzen Beleg, steht sie direkt am Beleg. Eine Streckung über Jahre braucht
         * einen eigenen Anteil, ein Projekt immer.
         */
        boolean istAllesAufEinerKostenstelle(BigDecimal netto) {
            return kostenstelle != null && streckungJahre <= 1 && (prozent != null ? prozent.compareTo(HUNDERT) == 0
                    : netto != null && betrag.compareTo(netto) == 0);
        }

        BelegKostenstellenAnteil amBeleg(Beleg beleg, FrontendUserProfile zugeordnetVon) {
            BelegKostenstellenAnteil anteil = new BelegKostenstellenAnteil();
            anteil.setBeleg(beleg);
            anteil.setProjekt(projekt);
            anteil.setKostenstelle(kostenstelle);
            anteil.setBeschreibung(beschreibung);
            anteil.setZugeordnetVon(zugeordnetVon);
            anteil.setStreckungStartJahr(
                    (beleg.getBelegDatum() != null ? beleg.getBelegDatum() : LocalDate.now()).getYear());
            anteil.setStreckungJahre(streckungJahre);
            if (prozent != null) {
                anteil.setProzent(prozent.intValue());
            } else {
                anteil.setAbsoluterBetrag(betrag);
            }
            anteil.berechneAnteil(beleg.getBuchungsbetragNetto(), beleg.getBuchungsbetragBrutto());
            return anteil;
        }
    }

    /**
     * @throws IllegalArgumentException mit einer Meldung für den Nutzer
     */
    List<Anteil> geprueft(List<ProjektAnteil> gewuenscht, Beleg beleg) {
        if (gewuenscht == null || gewuenscht.isEmpty()) {
            throw new IllegalArgumentException("Wähl ein Projekt oder eine Kostenstelle aus.");
        }
        List<Anteil> anteile = gewuenscht.stream().map(this::geprueft).toList();
        pruefeJedesZielEinmal(gewuenscht, anteile);
        if (anteile.stream().map(Anteil::prozent).filter(p -> p != null).reduce(BigDecimal.ZERO, BigDecimal::add)
                .compareTo(HUNDERT) > 0) {
            throw new IllegalArgumentException("Zusammen dürfen es höchstens 100 % sein.");
        }
        // Kostenstellen rechnen netto, Projekte brutto: Beides zusammen passt nie über den Bruttobetrag hinaus.
        BigDecimal netto = beleg.getBuchungsbetragNetto();
        BigDecimal brutto = beleg.getBuchungsbetragBrutto() != null ? beleg.getBuchungsbetragBrutto() : netto;
        if (zuViel(anteile.stream().filter(a -> a.kostenstelle() != null).toList(), netto) || zuViel(anteile, brutto)) {
            throw new IllegalArgumentException("Zusammen darf es nicht mehr sein als der Belegbetrag.");
        }
        return anteile;
    }

    private static void pruefeJedesZielEinmal(List<ProjektAnteil> gewuenscht, List<Anteil> anteile) {
        Set<Long> projektIds = new HashSet<>();
        Set<Long> kostenstelleIds = new HashSet<>();
        for (int i = 0; i < anteile.size(); i++) {
            ProjektAnteil wunsch = gewuenscht.get(i);
            Anteil anteil = anteile.get(i);
            boolean neu = wunsch.projektId != null ? projektIds.add(wunsch.projektId)
                    : kostenstelleIds.add(wunsch.kostenstelleId);
            if (!neu) {
                throw new IllegalArgumentException("„" + (anteil.projekt() != null ? anteil.projekt().getBauvorhaben()
                        : anteil.kostenstelle().getBezeichnung())
                        + "“ steht zweimal in der Liste. Fass die Anteile zusammen.");
            }
        }
    }

    private static boolean zuViel(List<Anteil> anteile, BigDecimal grenze) {
        return grenze != null && anteile.stream().map(Anteil::betrag).filter(b -> b != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(grenze) > 0;
    }

    private Anteil geprueft(ProjektAnteil wunsch) {
        if (wunsch == null || (wunsch.projektId == null) == (wunsch.kostenstelleId == null)) {
            throw new IllegalArgumentException("Wähl je Anteil entweder ein Projekt oder eine Kostenstelle.");
        }
        Projekt projekt = wunsch.projektId == null ? null : projekte.findById(wunsch.projektId).orElseThrow(
                () -> new IllegalArgumentException("Dieses Projekt gibt es nicht mehr. Wähl es neu aus."));
        Kostenstelle kostenstelle = wunsch.kostenstelleId == null ? null
                : kostenstellen.findById(wunsch.kostenstelleId).orElseThrow(() -> new IllegalArgumentException(
                        "Diese Kostenstelle gibt es nicht mehr. Wähl sie neu aus."));
        if (wunsch.prozentanteil != null && wunsch.betrag != null) {
            throw new IllegalArgumentException("Nur Prozent oder Betrag angeben");
        }
        if (wunsch.prozentanteil == null && wunsch.betrag == null) {
            throw new IllegalArgumentException("Prozent oder Betrag fehlt");
        }
        if (wunsch.prozentanteil != null
                && (wunsch.prozentanteil.signum() < 0 || wunsch.prozentanteil.compareTo(HUNDERT) > 0)) {
            throw new IllegalArgumentException("Prozent muss zwischen 0 und 100 liegen");
        }
        if (wunsch.betrag != null && wunsch.betrag.signum() <= 0) {
            throw new IllegalArgumentException("Betrag muss größer als 0 sein");
        }
        // Nur Kostenstellen lassen sich über Jahre strecken, wie am Lieferanten-Dokument.
        Integer jahre = projekt != null ? Integer.valueOf(1)
                : LieferantDokumentZuordnungService.normalisiereStreckungJahre(wunsch.streckungJahre);
        if (jahre == null) {
            throw new IllegalArgumentException("Streckung darf höchstens 20 Jahre betragen");
        }
        return new Anteil(projekt, kostenstelle, wunsch.prozentanteil, wunsch.betrag, wunsch.beschreibung, jahre);
    }
}
