package org.example.kalkulationsprogramm.service.scan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.BELEG;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG;
import static org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.SONSTIG;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.scan.ScanAnnahme.Entscheidung;
import org.example.kalkulationsprogramm.repository.LieferantName;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Welche Art gilt nach dem Auslesen, und darf der Mitarbeiter sie scannen? */
class ScanAnnahmeTest {

    private final ScanZugriff zugriff = mock(ScanZugriff.class);
    private final LieferantenRepository lieferanten = mock(LieferantenRepository.class);
    private final ScanAnnahme annahme = new ScanAnnahme(zugriff, new LieferantVorschlaege(lieferanten));

    @Test
    void erlaubteArtWirdAngenommen() {
        Beleg beleg = beleg(LIEFERSCHEIN);
        assertThat(annahme.entscheide(beleg, LIEFERSCHEIN)).isEqualTo(Entscheidung.ANGENOMMEN);
        assertThat(beleg.getDokumentTyp()).isEqualTo(LIEFERSCHEIN);
    }

    @Test
    void rechnungBeiReinemLieferscheinRechtWirdNichtAngenommen() {
        Beleg beleg = beleg(LIEFERSCHEIN);
        assertThat(annahme.entscheide(beleg, RECHNUNG)).isEqualTo(Entscheidung.NICHT_ERLAUBT);
        assertThat(beleg.getDokumentTyp()).isEqualTo(RECHNUNG);
    }

    /** „Sonstiges“ heißt bei der KI auch „nicht erkannt“: ein unscharfer Lieferschein darf nicht abgelehnt werden. */
    @Test
    void nichtErkanntIstUnklarStattVerboten() {
        Beleg beleg = beleg(LIEFERSCHEIN);
        assertThat(annahme.entscheide(beleg, SONSTIG)).isEqualTo(Entscheidung.UNKLAR);
        assertThat(beleg.getDokumentTyp()).isNull();
    }

    @Test
    void mitgeschickteArtGehtDerKiVor() {
        Beleg beleg = beleg(LIEFERSCHEIN);
        beleg.setDokumentTyp(LIEFERSCHEIN);
        assertThat(annahme.entscheide(beleg, RECHNUNG)).isEqualTo(Entscheidung.ANGENOMMEN);
        assertThat(beleg.getDokumentTyp()).isEqualTo(LIEFERSCHEIN);
    }

    /** Es zählen die Rechte beim Auslesen, auch wenn sie sich seit dem Hochladen geändert haben. */
    @Test
    void mitgeschickteArtOhneRechtWirdNichtAngenommen() {
        Beleg beleg = beleg(LIEFERSCHEIN);
        beleg.setDokumentTyp(RECHNUNG);
        assertThat(annahme.entscheide(beleg, null)).isEqualTo(Entscheidung.NICHT_ERLAUBT);
    }

    @Test
    void ohneKiGiltDieEinzigeErlaubteArt() {
        Beleg beleg = beleg(LIEFERSCHEIN);
        assertThat(annahme.entscheide(beleg, null)).isEqualTo(Entscheidung.ANGENOMMEN);
        assertThat(beleg.getDokumentTyp()).isEqualTo(LIEFERSCHEIN);
    }

    @Test
    void ohneKiUndMehrereArtenBleibtDieArtOffen() {
        Beleg mehrere = beleg(LIEFERSCHEIN, RECHNUNG);
        assertThat(annahme.entscheide(mehrere, null)).isEqualTo(Entscheidung.UNKLAR);
        Beleg buchhaltung = beleg(BELEG);
        assertThat(annahme.entscheide(buchhaltung, null)).isEqualTo(Entscheidung.UNKLAR);
        assertThat(buchhaltung.getDokumentTyp()).isNull();
    }

    /** Die KI kennt keinen Kassenbon und meldet ihn als Rechnung. */
    @ParameterizedTest
    @ValueSource(strings = {"BAR", "EC", "GIROCARD"})
    void anDerKasseBezahlteRechnungOhneBekanntenLieferantenIstEinKassenbon(String zahlungsart) {
        Beleg beleg = beleg(BELEG);
        beleg.setKiZahlungsart(zahlungsart);
        assertThat(annahme.entscheide(beleg, RECHNUNG)).isEqualTo(Entscheidung.ANGENOMMEN);
        assertThat(beleg.getDokumentTyp()).isEqualTo(BELEG);
    }

    /** Mit der Kreditkarte zahlt man auch Rechnungen; ein ähnlicher Lieferant heißt, das Papier gehört wohl zu ihm. */
    @Test
    void rechnungBleibtRechnung_mitKreditkarteOderLieferantenVorschlag() {
        Beleg karte = beleg(BELEG);
        karte.setKiZahlungsart("KREDITKARTE");
        annahme.entscheide(karte, RECHNUNG);
        assertThat(karte.getDokumentTyp()).isEqualTo(RECHNUNG);

        when(lieferanten.findNamenAktiver()).thenReturn(List.of(new LieferantName(3L, "Stadtwerke Muster GmbH", null)));
        Beleg vorschlag = beleg(BELEG);
        vorschlag.setKiZahlungsart("BAR");
        vorschlag.setKiVorgeschlagenerLieferant("Stadtwerke Muster");
        annahme.entscheide(vorschlag, RECHNUNG);
        assertThat(vorschlag.getDokumentTyp()).isEqualTo(RECHNUNG);

        Beleg fremd = beleg(BELEG);
        fremd.setKiZahlungsart("BAR");
        fremd.setKiVorgeschlagenerLieferant("Baumarkt Beispiel");
        annahme.entscheide(fremd, RECHNUNG);
        assertThat(fremd.getDokumentTyp()).isEqualTo(BELEG);
    }

    @Test
    void rechnungBleibtRechnung_mitLieferantOderAufRechnung() {
        Beleg bekannt = beleg(BELEG);
        bekannt.setKiZahlungsart("BAR");
        bekannt.setLieferant(new Lieferanten());
        annahme.entscheide(bekannt, RECHNUNG);
        assertThat(bekannt.getDokumentTyp()).isEqualTo(RECHNUNG);

        Beleg offen = beleg(BELEG);
        offen.setKiZahlungsart("UEBERWEISUNG");
        annahme.entscheide(offen, RECHNUNG);
        assertThat(offen.getDokumentTyp()).isEqualTo(RECHNUNG);
    }

    /** Ohne Beleg-Recht gibt es keinen Kassenbon, er bleibt eine Rechnung und braucht das Rechnungs-Recht. */
    @Test
    void kassenbonOhneBelegRechtWirdNichtAngenommen() {
        Beleg beleg = beleg(LIEFERSCHEIN);
        beleg.setKiZahlungsart("BAR");
        assertThat(annahme.entscheide(beleg, RECHNUNG)).isEqualTo(Entscheidung.NICHT_ERLAUBT);
        assertThat(beleg.getDokumentTyp()).isEqualTo(RECHNUNG);
    }

    @Test
    void ohneHochladerGiltDieKiLesungWieBisher() {
        Beleg beleg = new Beleg();
        assertThat(annahme.entscheide(beleg, RECHNUNG)).isEqualTo(Entscheidung.ANGENOMMEN);
        assertThat(beleg.getDokumentTyp()).isEqualTo(RECHNUNG);
    }

    private Beleg beleg(LieferantDokumentTyp... scanbar) {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(7L);
        when(zugriff.rechte(7L)).thenReturn(ScanRechteTest.rechte(scanbar));
        Beleg beleg = new Beleg();
        beleg.setUploadedBy(max);
        return beleg;
    }
}
