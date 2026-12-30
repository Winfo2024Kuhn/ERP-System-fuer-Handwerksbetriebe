package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.LongStream;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@Import(LieferungsstandKennzeichen.class)
class LieferungsstandKennzeichenTest extends WareneingangBueroTestBasis {

    @Autowired LieferungsstandKennzeichen kennzeichen;

    private static DokumentRef beleg(Long id, LieferantDokumentTyp typ) {
        DokumentRef ref = new DokumentRef();
        ref.id = id;
        ref.typ = typ;
        return ref;
    }

    @Test
    @DisplayName("Nur Lieferscheine bekommen einen Stand; ohne Kontrolle nur bei eingeschalteter Kontrolle")
    void jeBeleg() {
        Long offen = lieferschein("LS-1", ware(ROHR, "10"));
        Long passt = lieferschein("LS-2", ware(ROHR, "10"));
        Long neu = lieferschein("LS-3", ware(ROHR, "10"));
        Long ab = bestellung("AB-1", ware(ROHR, "10"));
        meldeFalscheMenge(offen, ROHR, "8");
        kontrolliere(passt);
        List<DokumentRef> belege = List.of(beleg(offen, LieferantDokumentTyp.LIEFERSCHEIN),
                beleg(passt, LieferantDokumentTyp.LIEFERSCHEIN), beleg(neu, LieferantDokumentTyp.LIEFERSCHEIN),
                beleg(ab, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG));

        kennzeichen.trageEin(belege);
        assertThat(belege).extracting(b -> b.lieferungStand).containsExactly(LieferungStand.REKLAMATION_OFFEN,
                LieferungStand.IN_ORDNUNG, LieferungStand.NICHT_KONTROLLIERT, null);

        einstellung.speichere(false);
        kennzeichen.trageEin(belege);
        assertThat(belege).extracting(b -> b.lieferungStand).containsExactly(LieferungStand.REKLAMATION_OFFEN,
                LieferungStand.IN_ORDNUNG, null, null);
    }

    @Test
    @DisplayName("Viele Belege kosten nicht mehr Abfragen als einer, ohne Lieferschein gar keine")
    void festeZahlAbfragen() {
        List<DokumentRef> einer = List.of(beleg(1L, LieferantDokumentTyp.LIEFERSCHEIN));
        List<DokumentRef> viele = LongStream.rangeClosed(1, 40)
                .mapToObj(id -> beleg(id, LieferantDokumentTyp.LIEFERSCHEIN)).toList();
        kennzeichen.trageEin(einer);

        assertThat(abfragen(() -> kennzeichen.trageEin(viele))).isEqualTo(abfragen(() -> kennzeichen.trageEin(einer)));
        assertThat(abfragen(() -> kennzeichen.trageEin(List.of(beleg(1L, LieferantDokumentTyp.RECHNUNG))))).isZero();
    }
}
