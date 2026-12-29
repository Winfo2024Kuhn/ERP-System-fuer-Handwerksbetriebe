package org.example.kalkulationsprogramm.service.scan;

import java.time.Duration;
import java.time.LocalDateTime;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/** Wo ein Scan gerade steht, so wie die Handy-App ihn zeigt. Reihenfolge = Vorrang. */
public enum ScanStand {
    /** Die KI liest oder wartet. */
    WIRD_GELESEN,
    /** Diese Dokumentart darf der Mitarbeiter nicht scannen. */
    NICHT_ERLAUBT,
    /** Vom Büro geprüft. */
    GEPRUEFT,
    /** Nur ein Teil ist für die Firma, die Auswahl fehlt noch. */
    POSITIONEN_OFFEN,
    ART_OFFEN,
    LIEFERANT_OFFEN,
    FERTIG;

    /**
     * So lange darf die KI höchstens brauchen. Danach liest niemand mehr (das Programm wurde mittendrin neu gestartet),
     * und der Mitarbeiter kann den Scan selbst ausfüllen.
     */
    static final Duration LESEN_HOECHSTENS = Duration.ofMinutes(15);

    static ScanStand von(Beleg beleg, LocalDateTime jetzt) {
        if (wirdGelesen(beleg, jetzt)) {
            return WIRD_GELESEN;
        }
        if (beleg.istNichtAngenommen()) {
            return NICHT_ERLAUBT;
        }
        if (beleg.getStatus() == BelegStatus.VALIDIERT) {
            return GEPRUEFT;
        }
        if (beleg.getAufteilungsModus() == BelegAufteilungsModus.TEILWEISE && !beleg.isPositionenGewaehlt()) {
            return POSITIONEN_OFFEN;
        }
        if (beleg.getDokumentTyp() == null) {
            return ART_OFFEN;
        }
        return beleg.getLieferant() == null && brauchtLieferant(beleg.getDokumentTyp()) ? LIEFERANT_OFFEN : FERTIG;
    }

    /** Die KI hat den Beleg noch in Arbeit laut Datenbank, ob sie noch läuft oder nicht. */
    static boolean leseVorgangOffen(Beleg beleg) {
        return beleg.getKiAnalyseStatus() != null && beleg.getKiAnalyseStatus().istOffen();
    }

    private static boolean wirdGelesen(Beleg beleg, LocalDateTime jetzt) {
        LocalDateTime beginn = beleg.getKiGestartetAm() != null ? beleg.getKiGestartetAm() : beleg.getUploadDatum();
        return leseVorgangOffen(beleg) && beginn != null && beginn.plus(LESEN_HOECHSTENS).isAfter(jetzt);
    }

    private static boolean brauchtLieferant(LieferantDokumentTyp typ) {
        return typ != LieferantDokumentTyp.BELEG && typ != LieferantDokumentTyp.SONSTIG;
    }
}
