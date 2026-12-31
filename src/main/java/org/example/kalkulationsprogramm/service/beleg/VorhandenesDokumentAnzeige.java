package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;

/** Was das Prüf-Fenster über das Dokument sagt, das der Beleg nur wiederholt. */
final class VorhandenesDokumentAnzeige {

    static final String BETRAG_WEICHT_AB = "BETRAG_WEICHT_AB";
    static final String TEILS_PRIVAT = "TEILS_PRIVAT";
    static final String WIEDER_GEOEFFNET = "WIEDER_GEOEFFNET";

    private VorhandenesDokumentAnzeige() {
    }

    static BelegDto.VorhandenesDokument von(Beleg beleg, LieferantDokument dokument) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        LieferantDokumentTyp typ = dokument.getTyp() == null ? LieferantDokumentTyp.SONSTIG : dokument.getTyp();
        String nummer = daten == null ? null : daten.getDokumentNummer();
        if (!DoppelZahlung.istZahlbar(dokument)) {
            return new BelegDto.VorhandenesDokument(typ.name(), nummer, null, null, null);
        }
        boolean bezahlt = DoppelZahlung.istBezahlt(dokument);
        return new BelegDto.VorhandenesDokument(typ.name(), nummer, bezahlt, bezahlt ? daten.getBezahltAm() : null,
                bezahlt ? null : offenWeil(beleg, dokument));
    }

    /** Nur sichere Gründe; {@code null} auch, wenn der Beleg gar nicht zeigt, dass bezahlt ist. */
    private static String offenWeil(Beleg beleg, LieferantDokument dokument) {
        KettenStand stand = KettenStand.von(beleg);
        if (!stand.geprueft() || !stand.zahlstand().istBezahlt() || stand.bruttoVoll() == null
                || dokument.getGeschaeftsdaten().getBetragBrutto() == null) {
            return null;
        }
        if (!DokumentMerkmale.gleicherBetrag(stand.bruttoVoll(), dokument.getGeschaeftsdaten().getBetragBrutto())) {
            return BETRAG_WEICHT_AB;
        }
        if (stand.zahlstand().teilsPrivat()) {
            return TEILS_PRIVAT;
        }
        return dokument.getId().equals(beleg.getBezahltDokumentId()) ? WIEDER_GEOEFFNET : null;
    }
}
