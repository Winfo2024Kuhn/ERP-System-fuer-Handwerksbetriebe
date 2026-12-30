package org.example.kalkulationsprogramm.service.fassung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PositionsArt;

/** Erfundene Belege für die Fassungs-Tests. */
final class FassungsTestdaten {

    static final LocalDate TAG = LocalDate.of(2026, 10, 1);

    private FassungsTestdaten() {
    }

    static AusgelesenePosition ware(String bezeichnung, String menge) {
        return new AusgelesenePosition(PositionsArt.WARE, null, bezeichnung, new BigDecimal(menge), "Stk", null, null,
                null);
    }

    static final List<AusgelesenePosition> ARTIKEL = List.of(ware("Flachstahl 50x5 S235", "10"),
            ware("Rundrohr 42,4 verzinkt", "4"), ware("Trapezblech T35 anthrazit", "12"));

    static LieferantDokument ab(long id, String nummer, LocalDate datum, String netto) {
        return beleg(id, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, nummer, datum, netto);
    }

    static LieferantDokument beleg(long id, LieferantDokumentTyp typ, String nummer, LocalDate datum, String netto) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        lieferant.setLieferantenname("Max Mustermann GmbH");
        LieferantDokument d = new LieferantDokument();
        d.setId(id);
        d.setTyp(typ);
        d.setLieferant(lieferant);
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokument(d);
        gd.setDokumentNummer(nummer);
        gd.setDokumentDatum(datum);
        gd.setBetragNetto(netto == null ? null : new BigDecimal(netto));
        d.setGeschaeftsdaten(gd);
        return d;
    }

    static void verknuepfe(LieferantDokument nachfolger, LieferantDokument vorgaenger) {
        nachfolger.getVerknuepfteDokumente().add(vorgaenger);
        vorgaenger.getVerknuepftVon().add(nachfolger);
    }
}
