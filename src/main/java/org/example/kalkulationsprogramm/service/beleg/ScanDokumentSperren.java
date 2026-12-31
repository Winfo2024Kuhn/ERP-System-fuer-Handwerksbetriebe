package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Wann ein Lieferanten-Dokument aus einem Scan weder verschwinden noch Lieferant oder Art wechseln darf: genehmigt,
 * schon zugeordnet oder reklamiert; am Handy kontrolliert bleibt es ein Lieferschein. Immer 409 mit einer Meldung
 * für den Nutzer; das Speichern des Belegs wird dabei ganz zurückgenommen, damit Beleg und Dokument nicht
 * auseinanderlaufen.
 */
@Component
@RequiredArgsConstructor
public class ScanDokumentSperren {

    private final LieferantReklamationRepository reklamationen;
    private final WareneingangSchutz wareneingang;

    void pruefeEntfernen(LieferantDokument dokument) {
        pruefeNichtGenehmigt(dokument);
        if (!dokument.getProjektAnteile().isEmpty()) {
            throw konflikt("Der Beleg ist in Bestellungen schon einem Projekt oder einer Kostenstelle zugeordnet. "
                    + "Nimm dort zuerst die Zuordnung weg.");
        }
        pruefeNichtReklamiert(dokument);
    }

    /** Die Rechnung war nur ein Kassenbon. Zugeordnete Kosten blockieren nicht, sie ziehen an den Beleg um. */
    void pruefeWirdKassenbon(LieferantDokument dokument) {
        pruefeNichtGenehmigt(dokument);
        pruefeNichtReklamiert(dokument);
    }

    private static void pruefeNichtGenehmigt(LieferantDokument dokument) {
        if (istGenehmigt(dokument)) {
            throw konflikt("Die Rechnung ist schon genehmigt. Der Beleg muss deshalb bei diesem Lieferanten bleiben.");
        }
    }

    private void pruefeNichtReklamiert(LieferantDokument dokument) {
        if (reklamationen.existsByLieferscheinId(dokument.getId())) {
            throw konflikt("Zu diesem Lieferschein gibt es eine Reklamation. Der Beleg muss deshalb bei diesem "
                    + "Lieferanten bleiben.");
        }
    }

    /**
     * Lieferant oder Art wechseln. Zugeordnete Kosten blockieren, außer das Dokument wird erst durch den Wechsel zur
     * Rechnung: Dort gehören sie hin.
     *
     * @param neueArt Art nach dem Wechsel
     */
    void pruefeWechsel(LieferantDokument dokument, boolean lieferantNeu, LieferantDokumentTyp neueArt) {
        boolean artNeu = dokument.getTyp() != neueArt;
        if (!lieferantNeu && !artNeu) {
            return;
        }
        if (istGenehmigt(dokument)) {
            throw konflikt("Die Rechnung ist schon genehmigt. Lieferant und Art lassen sich nicht mehr ändern.");
        }
        boolean wirdErstZurRechnung = !KettenStand.istZahlbar(dokument.getTyp()) && KettenStand.istZahlbar(neueArt);
        if (!dokument.getProjektAnteile().isEmpty() && (lieferantNeu || !wirdErstZurRechnung)) {
            throw konflikt("Der Beleg ist in Bestellungen schon einem Projekt oder einer Kostenstelle zugeordnet. "
                    + "Nimm dort zuerst die Zuordnung weg, dann kannst du Lieferant und Art ändern.");
        }
        if (reklamationen.existsByLieferscheinId(dokument.getId())) {
            throw konflikt("Zu diesem Lieferschein gibt es eine Reklamation. Lieferant und Art lassen sich deshalb "
                    + "nicht mehr ändern.");
        }
        wareneingang.pruefeArtwechsel(dokument, neueArt);
    }

    /**
     * Storno: Zugeordnete Kosten dürfen mitgehen, sie sollen danach ja nicht mehr zählen.
     *
     * @param verschwindet {@code false}, wenn das Dokument stehen bleibt und nur die Verbindung zum Beleg verliert;
     *                     dann bleibt auch der Nachweis einer Wareneingangskontrolle vollständig
     */
    void pruefeStorno(LieferantDokument dokument, boolean verschwindet) {
        if (istGenehmigt(dokument)) {
            throw konflikt("Die Rechnung zu diesem Beleg ist schon genehmigt. Nimm zuerst unter Offene Posten die "
                    + "Genehmigung zurück, dann kannst du stornieren.");
        }
        if (verschwindet && reklamationen.existsByLieferscheinIdAndKontrolleIsNotNull(dokument.getId())) {
            throw konflikt("Diese Lieferung wurde kontrolliert und reklamiert. Der Lieferschein gehört zum Nachweis "
                    + "und lässt sich nicht stornieren.");
        }
        if (reklamationen.existsByLieferscheinIdAndKontrolleIsNull(dokument.getId())) {
            throw konflikt("Zu diesem Lieferschein gibt es eine Reklamation. Lösche sie zuerst beim Lieferanten, dann "
                    + "kannst du stornieren.");
        }
    }

    /**
     * Fest verteilte Eurobeträge müssen in den korrigierten Betrag passen. Geprüft wird nur, was vorher gepasst hat:
     * Kostenstellen gegen netto, alles zusammen gegen brutto.
     */
    void pruefeVerteilteKosten(LieferantDokument dokument, BigDecimal alterNetto, BigDecimal alterBrutto) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        if (daten == null) {
            return;
        }
        pruefeVerteilt(festVerteilt(dokument, true), alterNetto, daten.getBetragNetto());
        pruefeVerteilt(festVerteilt(dokument, false), alterBrutto, daten.getBetragBrutto());
    }

    /** @throws ResponseStatusException 409, wenn die fest verteilten Eurobeträge vorher gepasst haben und jetzt nicht mehr */
    static void pruefeVerteilt(BigDecimal verteilt, BigDecimal alterBetrag, BigDecimal neuerBetrag) {
        if (passtNichtMehr(verteilt, alterBetrag, neuerBetrag)) {
            throw konflikt("Der neue Betrag ist kleiner als die verteilten Kosten. Pass zuerst die Zuordnung unter "
                    + "Bestellungen an.");
        }
    }

    private static BigDecimal festVerteilt(LieferantDokument dokument, boolean nurKostenstellen) {
        return dokument.getProjektAnteile().stream()
                .filter(a -> !nurKostenstellen || a.isKostenstellenZuordnung())
                .map(LieferantDokumentProjektAnteil::getAbsoluterBetrag).filter(Objects::nonNull)
                .map(BigDecimal::abs).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static boolean passtNichtMehr(BigDecimal verteilt, BigDecimal alt, BigDecimal neu) {
        return neu != null && verteilt.compareTo(neu.abs()) > 0
                && (alt == null || verteilt.compareTo(alt.abs()) <= 0);
    }

    static boolean istGenehmigt(LieferantDokument dokument) {
        return dokument.getGeschaeftsdaten() != null
                && Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getGenehmigt());
    }

    private static ResponseStatusException konflikt(String meldung) {
        return new ResponseStatusException(HttpStatus.CONFLICT, meldung);
    }
}
