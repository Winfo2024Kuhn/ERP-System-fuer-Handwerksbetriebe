package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Bekommt ein Beleg ein Lieferanten-Dokument, ziehen seine Kostenstellen dorthin um: Die Auswertungen zählen Kosten
 * entweder am Beleg oder am Dokument, nie an beiden. Prozent, Betrag, Streckung, Beschreibung und wer zugeordnet hat,
 * bleiben erhalten. Läuft in der Transaktion des Aufrufers.
 */
@Component
@RequiredArgsConstructor
public class BelegKostenUmzug {

    private final BelegKostenstellenAnteilRepository anteile;

    /**
     * @param zaehltenAmBeleg {@code false}, wenn die Kosten schon am Dokument zählten: Dann sind die Angaben am Beleg
     *                        wirkungslose Reste und fallen nur weg
     */
    void zieheUm(Beleg beleg, LieferantDokument dokument, boolean zaehltenAmBeleg, BelegAenderungen aenderungen) {
        List<BelegKostenstellenAnteil> amBeleg = anteile.findByBelegId(beleg.getId());
        if (amBeleg.isEmpty() && beleg.getKostenstelle() == null) {
            return;
        }
        if (zaehltenAmBeleg) {
            haengeAlleAn(beleg, amBeleg, dokument);
            aenderungen.vermerke("Kostenstellen an das Lieferanten-Dokument übergeben");
        }
        entferneAmBeleg(beleg, amBeleg);
    }

    /**
     * Der Scan wiederholt nur ein vorhandenes Dokument: Seine Kosten zählen dort. Ist dort schon etwas zugeordnet,
     * gilt das, die Angaben am Beleg fallen weg. Sonst ziehen sie um.
     *
     * @param zaehltenAmBeleg wie bei {@link #zieheUm}
     */
    void uebergibAnVorhandenes(Beleg beleg, LieferantDokument vorhandenes, boolean zaehltenAmBeleg,
                               BelegAenderungen aenderungen) {
        List<BelegKostenstellenAnteil> amBeleg = anteile.findByBelegId(beleg.getId());
        if (amBeleg.isEmpty() && beleg.getKostenstelle() == null) {
            return;
        }
        if (zaehltenAmBeleg && !DoppelSuche.istZugeordnet(vorhandenes)) {
            haengeAlleAn(beleg, amBeleg, vorhandenes);
            aenderungen.vermerke("Kostenstellen an das schon vorhandene Lieferanten-Dokument übergeben");
        } else {
            aenderungen.vermerke("Kostenstelle am Beleg entfernt, die Kosten zählen am vorhandenen "
                    + "Lieferanten-Dokument");
        }
        entferneAmBeleg(beleg, amBeleg);
    }

    /**
     * Nimmt alle Kostenstellen vom Beleg (Storno).
     *
     * @return was dort zugeordnet war, für den Verlauf
     */
    List<LieferantDokumentProjektAnteil> entferneAmBeleg(Beleg beleg) {
        List<BelegKostenstellenAnteil> amBeleg = anteile.findByBelegId(beleg.getId());
        List<LieferantDokumentProjektAnteil> entfernt = alsDokumentAnteile(beleg, amBeleg);
        entferneAmBeleg(beleg, amBeleg);
        return entfernt;
    }

    private void entferneAmBeleg(Beleg beleg, List<BelegKostenstellenAnteil> amBeleg) {
        anteile.deleteAll(amBeleg);
        beleg.setKostenstelle(null);
    }

    private static void haengeAlleAn(Beleg beleg, List<BelegKostenstellenAnteil> amBeleg,
                                     LieferantDokument dokument) {
        alsDokumentAnteile(beleg, amBeleg).forEach(anteil -> haengeAn(dokument, anteil));
    }

    private static List<LieferantDokumentProjektAnteil> alsDokumentAnteile(Beleg beleg,
                                                                          List<BelegKostenstellenAnteil> amBeleg) {
        Stream<LieferantDokumentProjektAnteil> rest = beleg.getKostenstelle() == null ? Stream.empty()
                : Stream.ofNullable(rest(beleg, amBeleg));
        return Stream.concat(amBeleg.stream().map(BelegKostenUmzug::kopie), rest).toList();
    }

    private static void haengeAn(LieferantDokument dokument, LieferantDokumentProjektAnteil anteil) {
        anteil.setDokument(dokument);
        ScanDokumentAbgleich.berechneAnteil(anteil, dokument.getGeschaeftsdaten());
        dokument.getProjektAnteile().add(anteil);
    }

    private static LieferantDokumentProjektAnteil kopie(BelegKostenstellenAnteil alt) {
        LieferantDokumentProjektAnteil neu = new LieferantDokumentProjektAnteil();
        neu.setKostenstelle(alt.getKostenstelle());
        neu.setProzent(alt.getProzent());
        neu.setAbsoluterBetrag(alt.getAbsoluterBetrag());
        neu.setBerechneterBetrag(alt.getBerechneterBetrag());
        neu.setBeschreibung(alt.getBeschreibung());
        neu.setZugeordnetAm(alt.getZugeordnetAm());
        neu.setZugeordnetVon(alt.getZugeordnetVon());
        neu.setStreckungJahre(alt.getStreckungJahre());
        neu.setStreckungStartJahr(alt.getStreckungStartJahr());
        return neu;
    }

    /**
     * Die direkte Kostenstelle des Belegs trägt alles, was nicht aufgeteilt ist, im Jahr des Belegs. Ohne Aufteilung
     * sind das 100 Prozent, sonst der Restbetrag; {@code null}, wenn nichts übrig ist.
     */
    private static LieferantDokumentProjektAnteil rest(Beleg beleg, List<BelegKostenstellenAnteil> aufgeteilt) {
        LieferantDokumentProjektAnteil neu = new LieferantDokumentProjektAnteil();
        neu.setKostenstelle(beleg.getKostenstelle());
        neu.setZugeordnetAm(beleg.getValidiertAm());
        LocalDate datum = beleg.getBelegDatum() != null ? beleg.getBelegDatum() : beleg.getUploadDatum().toLocalDate();
        neu.setStreckungStartJahr(datum.getYear());
        BigDecimal basis = beleg.getBuchungsbetragNetto();
        if (aufgeteilt.isEmpty()) {
            neu.setProzent(100);
            // Bleibt stehen, wenn das Dokument selbst keinen Betrag nennt (Lieferschein).
            neu.setBerechneterBetrag(basis);
            return neu;
        }
        BigDecimal summe = aufgeteilt.stream().map(BelegKostenstellenAnteil::getBerechneterBetrag)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal rest = basis == null ? BigDecimal.ZERO : basis.subtract(summe);
        if (rest.signum() == 0 || rest.signum() != basis.signum()) {
            return null;
        }
        neu.setAbsoluterBetrag(rest);
        return neu;
    }
}
