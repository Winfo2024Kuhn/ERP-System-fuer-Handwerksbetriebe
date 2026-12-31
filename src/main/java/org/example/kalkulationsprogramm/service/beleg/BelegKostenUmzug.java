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
 * Bekommt ein Beleg ein Lieferanten-Dokument, ziehen seine Kosten (Projekte und Kostenstellen) dorthin um, und
 * zurück, wenn die Rechnung doch nur ein Kassenbon war: Die Auswertungen zählen Kosten entweder am Beleg oder am
 * Dokument, nie an beiden. Prozent, Betrag, Streckung, Beschreibung und wer zugeordnet hat,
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
            aenderungen.vermerke("Zuordnung der Kosten an das Lieferanten-Dokument übergeben");
        }
        entferneAmBeleg(beleg, amBeleg);
    }

    /**
     * Der Scan wiederholt nur ein vorhandenes Dokument: Seine Kosten zählen dort. Ist dort schon etwas zugeordnet,
     * gilt das, die Angaben am Beleg fallen weg. Sonst ziehen sie um. An einem Lieferschein zählt nichts, dort bleiben
     * sie am Beleg.
     *
     * @param zaehltenAmBeleg wie bei {@link #zieheUm}
     */
    void uebergibAnVorhandenes(Beleg beleg, LieferantDokument vorhandenes, boolean zaehltenAmBeleg,
                               BelegAenderungen aenderungen) {
        List<BelegKostenstellenAnteil> amBeleg = anteile.findByBelegId(beleg.getId());
        if (amBeleg.isEmpty() && beleg.getKostenstelle() == null) {
            return;
        }
        if (zaehltenAmBeleg && !BelegDokumente.traegtKosten(vorhandenes)) {
            return;
        }
        if (zaehltenAmBeleg && !DoppelSuche.istZugeordnet(vorhandenes)) {
            haengeAlleAn(beleg, amBeleg, vorhandenes);
            aenderungen.vermerke("Zuordnung der Kosten an das schon vorhandene Lieferanten-Dokument übergeben");
        } else {
            aenderungen.vermerke("Zuordnung am Beleg entfernt, die Kosten zählen am vorhandenen "
                    + "Lieferanten-Dokument");
        }
        entferneAmBeleg(beleg, amBeleg);
    }

    /**
     * Das Dokument ist weg, die Kosten zählen wieder am Beleg. Reste, die dort noch stehen, fallen weg.
     *
     * @param kosten was am Dokument zugeordnet war
     */
    void zieheZurueck(Beleg beleg, List<LieferantDokumentProjektAnteil> kosten, BelegAenderungen aenderungen) {
        if (kosten.isEmpty()) {
            return;
        }
        entferneAmBeleg(beleg, anteile.findByBelegId(beleg.getId()));
        anteile.saveAll(kosten.stream().map(anteil -> amBeleg(beleg, anteil)).toList());
        aenderungen.vermerke("Zuordnung der Kosten an den Beleg übergeben");
    }

    /**
     * Betrag oder Datum des Belegs haben sich geändert: Anteile direkt am Beleg neu ausrechnen.
     *
     * @param vorher Stand des Belegs vor der Änderung
     * @throws ResponseStatusException 409, wenn fest verteilte Eurobeträge nicht mehr in den Beleg passen
     */
    void rechneAmBelegNach(Beleg beleg, KettenStand vorher) {
        List<BelegKostenstellenAnteil> amBeleg = anteile.findByBelegId(beleg.getId());
        if (amBeleg.isEmpty()) {
            return;
        }
        KettenStand jetzt = KettenStand.von(beleg);
        ScanDokumentSperren.pruefeVerteilt(festVerteilt(amBeleg, true), vorher.netto(), jetzt.netto());
        ScanDokumentSperren.pruefeVerteilt(festVerteilt(amBeleg, false), vorher.brutto(), jetzt.brutto());
        for (BelegKostenstellenAnteil anteil : amBeleg) {
            anteil.berechneAnteil(beleg.getBuchungsbetragNetto(), beleg.getBuchungsbetragBrutto());
            if (vorher.datum() != null && jetzt.datum() != null
                    && Objects.equals(vorher.datum().getYear(), anteil.getStreckungStartJahr())) {
                anteil.setStreckungStartJahr(jetzt.datum().getYear());
            }
        }
    }

    private static BigDecimal festVerteilt(List<BelegKostenstellenAnteil> amBeleg, boolean nurKostenstellen) {
        return amBeleg.stream().filter(a -> !nurKostenstellen || a.getKostenstelle() != null)
                .map(BelegKostenstellenAnteil::getAbsoluterBetrag).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Nimmt alle Kosten vom Beleg (Storno).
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
        neu.setProjekt(alt.getProjekt());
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

    private static BelegKostenstellenAnteil amBeleg(Beleg beleg, LieferantDokumentProjektAnteil alt) {
        BelegKostenstellenAnteil neu = new BelegKostenstellenAnteil();
        neu.setBeleg(beleg);
        neu.setProjekt(alt.getProjekt());
        neu.setKostenstelle(alt.getKostenstelle());
        // Der feste Betrag geht vor; am Beleg steht er ohne das Minus einer Gutschrift.
        if (alt.getAbsoluterBetrag() != null) {
            neu.setAbsoluterBetrag(alt.getAbsoluterBetrag().abs());
        } else {
            neu.setProzent(alt.getProzent());
        }
        neu.setBeschreibung(alt.getBeschreibung());
        neu.setZugeordnetAm(alt.getZugeordnetAm());
        neu.setZugeordnetVon(alt.getZugeordnetVon());
        neu.setStreckungJahre(alt.getStreckungJahre());
        neu.setStreckungStartJahr(alt.getStreckungStartJahr());
        neu.berechneAnteil(beleg.getBuchungsbetragNetto(), beleg.getBuchungsbetragBrutto());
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
