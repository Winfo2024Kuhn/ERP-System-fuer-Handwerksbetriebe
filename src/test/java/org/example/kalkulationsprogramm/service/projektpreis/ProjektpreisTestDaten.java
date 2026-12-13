package org.example.kalkulationsprogramm.service.projektpreis;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;

/** Gemeinsame Dummy-Dokumente für die Tests von {@link ProjektpreisService}. */
final class ProjektpreisTestDaten {

    private ProjektpreisTestDaten() {
    }

    static AusgangsGeschaeftsDokument storniert(AusgangsGeschaeftsDokumentTyp typ, String nummer,
            String betrag, AusgangsGeschaeftsDokument vorgaenger) {
        AusgangsGeschaeftsDokument d = gebuchteRechnung(typ, betrag);
        d.setDokumentNummer(nummer);
        d.setVorgaenger(vorgaenger);
        d.setStorniert(true);
        return d;
    }

    static AusgangsGeschaeftsDokument stornoZu(AusgangsGeschaeftsDokument original, String nummer) {
        AusgangsGeschaeftsDokument storno = gebuchteRechnung(AusgangsGeschaeftsDokumentTyp.STORNO,
                original.getBetragBrutto().negate().toPlainString());
        storno.setDokumentNummer(nummer);
        storno.setVorgaenger(original);
        return storno;
    }

    static AusgangsGeschaeftsDokument gebuchteRechnung(AusgangsGeschaeftsDokumentTyp typ, String betrag) {
        AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
        rechnung.setTyp(typ);
        rechnung.setBetragBrutto(new BigDecimal(betrag));
        rechnung.setStorniert(false);
        rechnung.setGebucht(true);
        return rechnung;
    }

    static ProjektGeschaeftsdokument nacherfassteRechnung(String nummer, String betrag) {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        rechnung.setDokumentid(nummer);
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setBruttoBetrag(new BigDecimal(betrag));
        return rechnung;
    }
}
