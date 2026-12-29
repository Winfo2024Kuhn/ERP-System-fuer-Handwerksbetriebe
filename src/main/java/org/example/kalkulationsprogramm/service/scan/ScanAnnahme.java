package org.example.kalkulationsprogramm.service.scan;

import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.ZahlungsartMapper;
import org.springframework.stereotype.Component;

/**
 * Legt nach dem Auslesen die Dokumentart fest und prüft sie gegen die Rechte des Mitarbeiters, der gescannt hat. Es
 * zählen die Rechte in diesem Moment, nicht die beim Hochladen.
 */
@Component
@RequiredArgsConstructor
public class ScanAnnahme {

    public enum Entscheidung {
        /** Weiter wie gewohnt. */
        ANGENOMMEN,
        /** Art nicht erkannt: Der Beleg bleibt für das Büro liegen, ohne Lieferanten-Dokument und Kosten. */
        UNKLAR,
        /** Diese Art darf der Mitarbeiter nicht scannen. */
        NICHT_ERLAUBT
    }

    /** So zahlt man an der Kasse. Mit der Kreditkarte zahlt man auch Rechnungen, sie sagt deshalb nichts aus. */
    private static final Set<String> AN_DER_KASSE = Set.of("Bar", "EC-Karte");

    private final ScanZugriff zugriff;
    private final LieferantVorschlaege vorschlaege;

    /**
     * Setzt die Art am Beleg. Eine beim Hochladen mitgeschickte Art geht der KI vor.
     *
     * @param gelesen Art laut KI, {@code null} = die KI hat nichts geliefert
     */
    public Entscheidung entscheide(Beleg beleg, LieferantDokumentTyp gelesen) {
        if (beleg.getUploadedBy() == null) {
            if (beleg.getDokumentTyp() == null) {
                beleg.setDokumentTyp(gelesen);
            }
            return beleg.getDokumentTyp() == null ? Entscheidung.UNKLAR : Entscheidung.ANGENOMMEN;
        }
        ScanRechte rechte = zugriff.rechte(beleg.getUploadedBy().getId());
        if (beleg.getDokumentTyp() == null) {
            beleg.setDokumentTyp(gelesen == null ? rechte.einzigeArt() : artAusLesung(beleg, gelesen, rechte));
        }
        if (beleg.getDokumentTyp() == null) {
            return Entscheidung.UNKLAR;
        }
        return rechte.darf(beleg.getDokumentTyp()) ? Entscheidung.ANGENOMMEN : Entscheidung.NICHT_ERLAUBT;
    }

    private LieferantDokumentTyp artAusLesung(Beleg beleg, LieferantDokumentTyp gelesen, ScanRechte rechte) {
        // Die KI meldet auch Unlesbares als SONSTIG. Das ist kein Grund, jemanden abzuweisen.
        if (gelesen == LieferantDokumentTyp.SONSTIG && !rechte.darf(gelesen)) {
            return null;
        }
        // Die KI kennt keinen Kassenbon und meldet ihn als Rechnung. Als Rechnung bliebe er am Handy auf
        // „Lieferant offen“ stehen, obwohl kaum jemand jeden Laden als Lieferanten anlegt. Ähnelt der Name einem
        // Lieferanten, gehört das Papier wohl zu ihm: Dann bleibt es eine Rechnung, und der Mitarbeiter wählt aus.
        boolean kassenbon = gelesen == LieferantDokumentTyp.RECHNUNG && rechte.darfAlles()
                && beleg.getLieferant() == null
                && AN_DER_KASSE.contains(String.valueOf(ZahlungsartMapper.zuStammdaten(beleg.getKiZahlungsart())))
                && LieferantVorschlaege.zu(beleg.getKiVorgeschlagenerLieferant(), vorschlaege.aktive()).isEmpty();
        return kassenbon ? LieferantDokumentTyp.BELEG : gelesen;
    }
}
