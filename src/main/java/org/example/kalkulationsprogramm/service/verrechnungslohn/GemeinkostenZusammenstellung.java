package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.service.festekosten.FesteKostenJeMonat;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.BwaStand;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.GemeinkostenQuelle;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.GemeinkostenZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.ZeilenQuelle;
import org.example.kalkulationsprogramm.service.verrechnungslohn.BwaGemeinkostenQuelle.BwaJahreswert;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Optional;

/**
 * Stellt die Zeilen der laufenden Kosten zusammen (Fachregeln 1 und 8):
 * Gibt es eine zählende BWA, kommen <b>alle</b> laufenden Kosten aus ihr – eine Zeile je
 * {@link BwaKostengruppe}; die Belege sind dann nur Vergleichszahl und werden nie addiert.
 * Sonst eine Zeile je Gemeinkosten-Kostenstelle aus den Belegen. Ein eigener Betrag des Nutzers
 * geht immer vor.
 *
 * <p><b>Abschreibungen unterm Jahr:</b> Die regelmäßige AfA bucht der Steuerberater meist erst zum
 * Jahresabschluss. Steht {@code BWA:ABSCHREIBUNG} automatisch auf 0, gilt der Jahreswert aus der
 * vollen Vorjahres-BWA ({@link BwaGemeinkostenQuelle#abschreibungAusJahresabschluss(int)}, Quelle
 * {@code BWA_VORJAHR}). Bleibt die Zeile ohne Betrag über 0 € (auch ohne eigenen), meldet
 * {@code abschreibungFehlt} das.</p>
 *
 * <p><b>Feste Kosten (Fachregel 9):</b> Hat eine Kostengruppe weder BWA-Wert noch eigenen Betrag, gilt die
 * Jahressumme der festen Kosten dieser Gruppe ({@link FesteKostenJeMonat}, Quelle {@code FESTE_KOSTEN}).
 * Reihenfolge: eigener Betrag &gt; BWA &gt; feste Kosten. Ohne BWA kommen Gruppen mit festen Kosten als
 * eigene Zeile {@code BWA:GRUPPE} zu den Belegzeilen dazu (feste Kosten haben keine Eingangsrechnung,
 * stehen also nicht schon in den Belegen).</p>
 */
@Component
@RequiredArgsConstructor
public class GemeinkostenZusammenstellung {

    private static final String SCHLUESSEL_BWA = "BWA:";

    private final BwaGemeinkostenQuelle bwaQuelle;
    private final VerrechnungslohnGemeinkostenBlock belegBlock;
    private final FesteKostenJeMonat festeKosten;

    /** Füllt Quelle, BWA-Stand, Zeilen, Vergleichssumme und {@code gemeinkostenGesamt}. */
    public void fuelle(VerrechnungslohnErgebnisDto dto, int jahr, Map<String, BigDecimal> eigeneBetraege) {
        VerrechnungslohnGemeinkostenBlock.Ergebnis belege = belegBlock.berechne(jahr);
        dto.setBelegeVergleichSumme(belege.summe().setScale(2, RoundingMode.HALF_UP));
        Optional<BwaJahreswert> bwa = bwaQuelle.fuerJahr(jahr);
        Map<BwaKostengruppe, BigDecimal> fest = festeKosten.jahressummeJeGruppe(jahr);
        if (bwa.isPresent()) {
            dto.setGemeinkostenQuelle(GemeinkostenQuelle.BWA);
            dto.setBwaStand(stand(bwa.get(), jahr));
            for (BwaKostengruppe gruppe : BwaKostengruppe.values()) {
                BigDecimal automatisch = bwa.get().betraege().getOrDefault(gruppe, BigDecimal.ZERO);
                ZeilenQuelle quelle = ZeilenQuelle.BWA;
                if (gruppe == BwaKostengruppe.ABSCHREIBUNG && automatisch.signum() == 0) {
                    Optional<BigDecimal> vorjahr = bwaQuelle.abschreibungAusJahresabschluss(jahr - 1);
                    if (vorjahr.isPresent()) {
                        automatisch = vorjahr.get();
                        quelle = ZeilenQuelle.BWA_VORJAHR;
                    }
                }
                if (automatisch.signum() == 0 && positiv(fest.get(gruppe))) {
                    automatisch = fest.get(gruppe);
                    quelle = ZeilenQuelle.FESTE_KOSTEN;
                }
                GemeinkostenZeile zeile = zeile(SCHLUESSEL_BWA + gruppe.name(), gruppe.anzeigename(), automatisch,
                        false, quelle, eigeneBetraege);
                dto.getGemeinkostenZeilen().add(zeile);
                if (gruppe == BwaKostengruppe.ABSCHREIBUNG) {
                    dto.setAbschreibungFehlt(!positiv(zeile.getBetragAutomatisch()) && !positiv(zeile.getBetragEigen()));
                }
            }
        } else {
            dto.setGemeinkostenQuelle(GemeinkostenQuelle.BELEGE);
            for (VerrechnungslohnGemeinkostenBlock.Posten p : belege.posten()) {
                dto.getGemeinkostenZeilen().add(zeile("KS:" + p.kostenstelleId(), p.bezeichnung(), p.betrag(),
                        p.gestreckt(), ZeilenQuelle.BELEGE, eigeneBetraege));
            }
            for (BwaKostengruppe gruppe : BwaKostengruppe.values()) {
                if (positiv(fest.get(gruppe))) {
                    dto.getGemeinkostenZeilen().add(zeile(SCHLUESSEL_BWA + gruppe.name(), gruppe.anzeigename(),
                            fest.get(gruppe), false, ZeilenQuelle.FESTE_KOSTEN, eigeneBetraege));
                }
            }
        }
        dto.setGemeinkostenGesamt(dto.getGemeinkostenZeilen().stream().map(GemeinkostenZeile::getBetrag)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP));
    }

    private static boolean positiv(BigDecimal betrag) {
        return betrag != null && betrag.signum() > 0;
    }

    private static BwaStand stand(BwaJahreswert wert, int jahr) {
        BwaStand stand = new BwaStand();
        stand.setBwaId(wert.bwaId());
        stand.setJahr(jahr);
        stand.setMonat(wert.monat());
        stand.setAnzahlMonate(wert.anzahlMonate());
        stand.setHochgerechnet(wert.hochgerechnet());
        stand.setFaktor(wert.faktor());
        stand.setLeseQuelle(wert.leseQuelle());
        return stand;
    }

    private static GemeinkostenZeile zeile(String schluessel, String bezeichnung, BigDecimal automatisch,
                                           boolean gestreckt, ZeilenQuelle quelle, Map<String, BigDecimal> eigene) {
        BigDecimal auto = automatisch.setScale(2, RoundingMode.HALF_UP);
        BigDecimal eigen = eigene.get(schluessel);
        GemeinkostenZeile zeile = new GemeinkostenZeile();
        zeile.setSchluessel(schluessel);
        zeile.setBezeichnung(bezeichnung);
        zeile.setBetragAutomatisch(auto);
        zeile.setBetragEigen(eigen);
        zeile.setBetrag(eigen != null ? eigen : auto);
        zeile.setQuelle(eigen != null ? ZeilenQuelle.EIGEN : quelle);
        zeile.setGestreckt(gestreckt);
        zeile.setFehltVermutlich(eigen == null && auto.signum() == 0);
        return zeile;
    }
}
