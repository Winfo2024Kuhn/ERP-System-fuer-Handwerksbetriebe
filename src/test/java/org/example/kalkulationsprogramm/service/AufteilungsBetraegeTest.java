package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsZielanteil;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Teil;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Ziel;
import org.junit.jupiter.api.Test;

/** Wer den Rundungscent bekam, hängt an der Reihenfolge beim Speichern; sie darf keinen Hinweis auslösen. */
class AufteilungsBetraegeTest {

    private static final Projekt A = projekt(1L);
    private static final Projekt B = projekt(2L);
    private static final Projekt C = projekt(3L);

    /** B und C sind gleich groß und größer als A: Einer von beiden trägt den Rundungscent. */
    private final List<LieferantDokumentPosition> dreiZiele = List.of(position(1, "10.00", an(A, "1")),
            position(2, "100.00", an(B, "1")), position(3, "110.00", an(A, "1"), an(C, "10")));

    @Test
    void rundungscentBeiDreiZielenInJederReihenfolge() {
        LieferantGeschaeftsdokument gd = beleg(LieferantDokumentTyp.RECHNUNG, "220.00", "261.79");
        List<LieferantDokumentProjektAnteil> gespeichert = speichere(gd, dreiZiele);
        assertThat(gespeichert).extracting(LieferantDokumentProjektAnteil::getBerechneterBetrag)
                .containsExactly(new BigDecimal("23.80"), new BigDecimal("118.99"), new BigDecimal("119.00"));

        reihenfolgen(dreiZiele).forEach(r -> assertThat(AufteilungsBetraege.passenZu(gd, r, gespeichert)).isTrue());
    }

    @Test
    void gutschriftInJederReihenfolge() {
        LieferantGeschaeftsdokument gd = beleg(LieferantDokumentTyp.GUTSCHRIFT, "-220.00", "-261.79");
        List<LieferantDokumentProjektAnteil> gespeichert = speichere(gd, dreiZiele);
        reihenfolgen(dreiZiele).forEach(r -> assertThat(AufteilungsBetraege.passenZu(gd, r, gespeichert)).isTrue());
    }

    /** Drittel lassen sich nicht genau rechnen: Je nach Reihenfolge liegt die Summe knapp über oder unter einem halben Cent. */
    @Test
    void halberCentInJederReihenfolge() {
        List<LieferantDokumentPosition> drittel = List.of(position(1, "100.00", an(A, "1"), an(B, "2")),
                position(2, "100.00", an(A, "2"), an(B, "1")), position(3, "200.00", an(C, "1")));
        LieferantGeschaeftsdokument gd = beleg(LieferantDokumentTyp.RECHNUNG, "400.00", "476.02");
        reihenfolgen(drittel).forEach(beimSpeichern -> {
            List<LieferantDokumentProjektAnteil> gespeichert = speichere(gd, beimSpeichern);
            reihenfolgen(drittel)
                    .forEach(r -> assertThat(AufteilungsBetraege.passenZu(gd, r, gespeichert)).isTrue());
        });
    }

    /** Kostenstellen stehen netto, Projekte brutto: Beide Reste liegen beim selben Ziel. */
    @Test
    void projektUndKostenstelleInJederReihenfolge() {
        Kostenstelle werkstatt = new Kostenstelle();
        werkstatt.setId(9L);
        List<LieferantDokumentPosition> gemischt = List.of(position(1, "10.00", an(A, "1")),
                position(2, "100.00", new PositionsZielanteil(null, werkstatt, BigDecimal.ONE)),
                position(3, "110.00", an(A, "1"), an(C, "10")));
        LieferantGeschaeftsdokument gd = beleg(LieferantDokumentTyp.RECHNUNG, "220.01", "261.79");
        reihenfolgen(gemischt).forEach(beimSpeichern -> {
            List<LieferantDokumentProjektAnteil> gespeichert = speichere(gd, beimSpeichern);
            reihenfolgen(gemischt)
                    .forEach(r -> assertThat(AufteilungsBetraege.passenZu(gd, r, gespeichert)).isTrue());
        });
    }

    @Test
    void echteAbweichungVonEinemCentFaelltAuf() {
        LieferantGeschaeftsdokument gd = beleg(LieferantDokumentTyp.RECHNUNG, "220.00", "261.79");

        // Der Cent darf nur bei einem der größten Ziele liegen, nicht bei A.
        assertThat(passt(gd, "23.79", "119.00", "119.00")).isFalse();
        // Zwei Cent verschoben, die Summe stimmt.
        assertThat(passt(gd, "23.80", "118.98", "119.01")).isFalse();
        // Keiner trägt den Rest: Die Summe stimmt nicht.
        assertThat(passt(gd, "23.80", "119.00", "119.00")).isFalse();
        assertThat(passt(gd, "23.80", "119.00", "118.99")).isTrue();

        gd.setBetragBrutto(new BigDecimal("261.80"));
        assertThat(passt(gd, "23.80", "119.00", "118.99")).isFalse();
    }

    @Test
    void anderesOderFehlendesZielFaelltAuf() {
        LieferantGeschaeftsdokument gd = beleg(LieferantDokumentTyp.RECHNUNG, "220.00", "261.79");
        List<LieferantDokumentProjektAnteil> gespeichert = speichere(gd, dreiZiele);
        assertThat(AufteilungsBetraege.passenZu(gd, dreiZiele, gespeichert.subList(0, 2))).isFalse();
        assertThat(AufteilungsBetraege.passenZu(gd, dreiZiele.subList(0, 2), gespeichert)).isFalse();
    }

    // ------------------------------------------------------------ Hilfen

    private boolean passt(LieferantGeschaeftsdokument gd, String fuerA, String fuerB, String fuerC) {
        return AufteilungsBetraege.passenZu(gd, dreiZiele,
                List.of(anteil(gd, 1, A, null, fuerA), anteil(gd, 2, B, null, fuerB), anteil(gd, 3, C, null, fuerC)));
    }

    /** Wie {@code speichereNachPositionen}: rechnet in dieser Reihenfolge und legt die Anteile so an. */
    private static List<LieferantDokumentProjektAnteil> speichere(LieferantGeschaeftsdokument gd,
            List<LieferantDokumentPosition> positionen) {
        var teile = positionen.stream().collect(Collectors.toMap(LieferantDokumentPosition::getId,
                p -> p.zielanteile().stream()
                        .map(z -> new Teil(new Ziel(z.projektId(), z.kostenstelleId()), z.menge())).toList()));
        List<LieferantDokumentProjektAnteil> anteile = new ArrayList<>();
        Betragsansicht.teileAuf(gd, positionen, teile, java.util.Map.of()).ziele().forEach(z -> {
            Kostenstelle kostenstelle = null;
            if (z.ziel().istKostenstelle()) {
                kostenstelle = new Kostenstelle();
                kostenstelle.setId(z.ziel().kostenstelleId());
            }
            anteile.add(anteil(gd, anteile.size() + 1,
                    kostenstelle == null ? projekt(z.ziel().projektId()) : null, kostenstelle,
                    Betragsansicht.von(gd, positionen).gespeichert(z.betrag()).toPlainString()));
        });
        return anteile;
    }

    private static List<List<LieferantDokumentPosition>> reihenfolgen(List<LieferantDokumentPosition> p) {
        return List.of(p, List.of(p.get(0), p.get(2), p.get(1)), List.of(p.get(1), p.get(0), p.get(2)),
                List.of(p.get(1), p.get(2), p.get(0)), List.of(p.get(2), p.get(0), p.get(1)),
                List.of(p.get(2), p.get(1), p.get(0)));
    }

    private static LieferantDokumentProjektAnteil anteil(LieferantGeschaeftsdokument gd, long id, Projekt projekt,
            Kostenstelle kostenstelle, String betrag) {
        LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
        a.setId(id);
        a.setDokument(gd.getDokument());
        a.setProjekt(projekt);
        a.setKostenstelle(kostenstelle);
        a.setBerechneterBetrag(new BigDecimal(betrag));
        return a;
    }

    private static LieferantGeschaeftsdokument beleg(LieferantDokumentTyp typ, String netto, String brutto) {
        LieferantDokument d = new LieferantDokument();
        d.setTyp(typ);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setDokument(d);
        gd.setBetragNetto(new BigDecimal(netto));
        gd.setBetragBrutto(new BigDecimal(brutto));
        return gd;
    }

    private static LieferantDokumentPosition position(long id, String preis, PositionsZielanteil... ziele) {
        LieferantDokumentPosition p = new LieferantDokumentPosition();
        p.setId(id);
        p.setGesamtpreisNetto(new BigDecimal(preis));
        p.setzeZiele(List.of(ziele));
        return p;
    }

    private static PositionsZielanteil an(Projekt projekt, String menge) {
        return new PositionsZielanteil(projekt, null, new BigDecimal(menge));
    }

    private static Projekt projekt(Long id) {
        Projekt p = new Projekt();
        p.setId(id);
        return p;
    }
}
