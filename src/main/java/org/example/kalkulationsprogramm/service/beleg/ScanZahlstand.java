package org.example.kalkulationsprogramm.service.beleg;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.service.ZahlungsartMapper;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;

/**
 * Ist eine gescannte Rechnung schon bezahlt? Solange niemand etwas gewählt hat, sagen es Kasse, Zahlungsart, die
 * KI-Auslesung vom Scannen und die Vorauskasse beim Lieferanten.
 */
@Slf4j
@Component
public class ScanZahlstand {

    private final ObjectMapper objectMapper;

    public ScanZahlstand(ObjectMapper objectMapper) {
        // Die gespeicherte KI-Antwort enthält Felder, die das DTO nicht kennt.
        this.objectMapper = objectMapper.rebuild().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
    }

    /**
     * Wohin der Beleg gehört. Gibt es die Rechnung schon, zählt ihr Zahlstand, sonst die am Beleg gespeicherte Wahl,
     * ohne Wahl der Zahlstand, mit dem die Rechnung entstünde.
     */
    public BelegPlatz platz(Beleg beleg, LieferantGeschaeftsdokument rechnung) {
        if (rechnung != null) {
            return BelegPlatz.von(beleg, Boolean.TRUE.equals(rechnung.getBezahlt()));
        }
        boolean kannOffenSein = BelegPlatz.von(beleg, false) == BelegPlatz.RECHNUNGEN_UND_OFFENE_POSTEN;
        return BelegPlatz.von(beleg, kannOffenSein
                && (beleg.getBezahlt() != null ? beleg.getBezahlt() : bezahltWeil(beleg) != null));
    }

    /**
     * Womit das Prüf-Fenster eine Rechnung vorbelegt, die noch niemand geprüft hat. Bares ist immer bezahlt und
     * braucht keinen Vorschlag, und eine gespeicherte Wahl geht vor.
     *
     * @return {@code null}, wenn sie offen entstünde oder die Frage sich nicht stellt
     */
    public BelegDto.ZahlstandVorschlag vorschlag(Beleg beleg) {
        if (!BelegPlatz.istUngepruefteRechnung(beleg) || BelegPlatz.istBar(beleg) || beleg.getBezahlt() != null) {
            return null;
        }
        Grund grund = bezahltWeil(beleg);
        return grund == null ? null : new BelegDto.ZahlstandVorschlag(true, grund.name());
    }

    private enum Grund {
        VORAUSKASSE,
        LAUT_RECHNUNG
    }

    /** Warum die Rechnung bezahlt entstünde; {@code null}, wenn sie offen entstünde. */
    private Grund bezahltWeil(Beleg beleg) {
        if (KettenStand.art(beleg.getDokumentTyp()) == LieferantDokumentTyp.RECHNUNG && beleg.getLieferant() != null
                && Boolean.TRUE.equals(beleg.getLieferant().getVorauskasse())) {
            return Grund.VORAUSKASSE;
        }
        return istSchonBezahlt(beleg, gespeicherteKiAuslesung(beleg)) ? Grund.LAUT_RECHNUNG : null;
    }

    /**
     * Aus der Kasse bezahlt, mit einer Zahlungsart, die sofort zahlt, oder von der KI erkannt. Hat jemand die
     * Zahlungsart am Beleg geändert, zählt die KI nicht mehr.
     */
    boolean istSchonBezahlt(Beleg beleg, LieferantDokumentDto.AnalyzeResponse ki) {
        String zahlungsart = beleg.getZahlungsart();
        if (beleg.getBelegKategorie() == BelegKategorie.KASSE_AUSGABE || ZahlungsartMapper.giltAlsBezahlt(zahlungsart)) {
            return true;
        }
        String lautKi = ZahlungsartMapper.zuStammdaten(beleg.getKiZahlungsart());
        boolean vonHandGeaendert = zahlungsart != null && !zahlungsart.isBlank()
                && lautKi != null && !lautKi.equals(zahlungsart.trim());
        return !vonHandGeaendert && (ZahlungsartMapper.giltAlsBezahlt(beleg.getKiZahlungsart())
                || ki != null && Boolean.TRUE.equals(ki.getBereitsGezahlt()));
    }

    /** Die beim Scannen gesicherte KI-Auslesung, falls lesbar. */
    LieferantDokumentDto.AnalyzeResponse gespeicherteKiAuslesung(Beleg beleg) {
        String json = beleg.getKiExtraktionJson();
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, LieferantDokumentDto.AnalyzeResponse.class);
        } catch (RuntimeException e) {
            log.debug("KI-Auslesung von Beleg {} nicht lesbar: {}", beleg.getId(), e.getClass().getSimpleName());
            return null;
        }
    }

    /** Die KI-Auslesung als Text, wie sie am Lieferanten-Dokument gesichert wird; {@code null}, wenn das nicht geht. */
    String alsText(LieferantDokumentDto.AnalyzeResponse ki) {
        try {
            return objectMapper.writeValueAsString(ki);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
