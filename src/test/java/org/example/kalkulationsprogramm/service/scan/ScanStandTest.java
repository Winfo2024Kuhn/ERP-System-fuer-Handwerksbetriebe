package org.example.kalkulationsprogramm.service.scan;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.function.Consumer;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.ScanAblehnung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Reihenfolge der Stände aus dem API-Vertrag (Issue #627). */
class ScanStandTest {

    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Test
    void allesErkanntIstFertig() {
        assertThat(stand(b -> { })).isEqualTo(ScanStand.FERTIG);
    }

    @ParameterizedTest
    @EnumSource(value = BelegKiAnalyseStatus.class, names = {"PENDING", "LAEUFT"})
    void solangeDieKiLiest(BelegKiAnalyseStatus ki) {
        assertThat(stand(b -> {
            b.setKiAnalyseStatus(ki);
            b.setDokumentTyp(null);
        })).isEqualTo(ScanStand.WIRD_GELESEN);
    }

    /** Neustart mitten im Lesen: Niemand liest mehr weiter, der Eintrag darf nicht ewig hängen. */
    @Test
    void haengengebliebenesLesenGibtDenScanFrei() {
        assertThat(stand(b -> {
            b.setKiAnalyseStatus(BelegKiAnalyseStatus.PENDING);
            b.setUploadDatum(JETZT.minusMinutes(16));
            b.setDokumentTyp(null);
        })).isEqualTo(ScanStand.ART_OFFEN);
    }

    @Test
    void positionenNachlesenZaehltAbSeinemBeginn() {
        assertThat(stand(b -> {
            b.setKiAnalyseStatus(BelegKiAnalyseStatus.PENDING);
            b.setUploadDatum(JETZT.minusDays(3));
            b.setKiGestartetAm(JETZT.minusMinutes(1));
        })).isEqualTo(ScanStand.WIRD_GELESEN);
    }

    @Test
    void nichtErlaubtGehtAllemAnderenVor() {
        assertThat(stand(b -> {
            b.setStatus(BelegStatus.VERWORFEN);
            b.setScanAblehnung(ScanAblehnung.OFFEN);
            b.setLieferant(null);
        })).isEqualTo(ScanStand.NICHT_ERLAUBT);
    }

    @Test
    void geprueftGehtOffenemVor() {
        assertThat(stand(b -> {
            b.setStatus(BelegStatus.VALIDIERT);
            b.setLieferant(null);
        })).isEqualTo(ScanStand.GEPRUEFT);
    }

    @Test
    void positionenOffenBisDieAuswahlGespeichertIst() {
        assertThat(stand(b -> b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE)))
                .isEqualTo(ScanStand.POSITIONEN_OFFEN);
        assertThat(stand(b -> {
            b.setAufteilungsModus(BelegAufteilungsModus.TEILWEISE);
            b.setPositionenGewaehlt(true);
        })).isEqualTo(ScanStand.FERTIG);
    }

    @Test
    void ohneArt() {
        assertThat(stand(b -> b.setDokumentTyp(null))).isEqualTo(ScanStand.ART_OFFEN);
    }

    @ParameterizedTest
    @EnumSource(LieferantDokumentTyp.class)
    void ohneLieferantIstNurKassenbonUndSonstigesFertig(LieferantDokumentTyp typ) {
        boolean brauchtKeinen = typ == LieferantDokumentTyp.BELEG || typ == LieferantDokumentTyp.SONSTIG;
        assertThat(stand(b -> {
            b.setDokumentTyp(typ);
            b.setLieferant(null);
        })).isEqualTo(brauchtKeinen ? ScanStand.FERTIG : ScanStand.LIEFERANT_OFFEN);
    }

    private static ScanStand stand(Consumer<Beleg> anpassen) {
        Beleg beleg = new Beleg();
        beleg.setStatus(BelegStatus.NEU);
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
        beleg.setUploadDatum(JETZT.minusMinutes(2));
        beleg.setDokumentTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        beleg.setLieferant(new Lieferanten());
        anpassen.accept(beleg);
        return ScanStand.von(beleg, JETZT);
    }
}
