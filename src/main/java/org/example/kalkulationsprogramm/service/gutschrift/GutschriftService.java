package org.example.kalkulationsprogramm.service.gutschrift;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.PositionsZiel;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.ZielDetail;
import org.example.kalkulationsprogramm.dto.Bestellung.GutschriftVorschlag.Art;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.DokumentBetragsvorzeichen;
import org.example.kalkulationsprogramm.service.KettenVorschlagService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService.Anteil;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Ziel;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftAufteilung.Beleg;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftAufteilung.Ergebnis;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftAufteilung.Zielbetrag;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Ein Klick auf den Vorschlag: Gutschrift an die Rechnung hängen und ihren Betrag zuordnen, oder das Paar ablehnen. */
@Slf4j
@Service
@RequiredArgsConstructor
public class GutschriftService {

    private final LieferantDokumentRepository dokumente;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final LieferantDokumentProjektAnteilRepository anteile;
    private final LieferantDokumentVerknuepfungSperreRepository sperren;
    private final GutschriftBelege belege;
    private final KettenVorschlagService verknuepfung;
    private final LieferantDokumentZuordnungService zuordnung;

    /**
     * @param stand Prüfwert der gezeigten Aufteilung
     * @return Anzahl gespeicherter Anteile
     * @throws ResponseStatusException 409, wenn die Gutschrift schon zugeordnet ist oder sich die Aufteilung seit dem
     *                                 Anzeigen geändert hat
     */
    @Transactional
    public int bestaetige(Long gutschriftId, Long rechnungId, String stand, FrontendUserProfile benutzer) {
        LieferantDokument gutschrift = gesperrtUndGeprueft(gutschriftId, rechnungId);
        LieferantDokument rechnung = lade(rechnungId);
        pruefeLieferant(gutschrift, rechnung);
        if (Boolean.TRUE.equals(gutschrift.getGeschaeftsdaten().getLagerbestellung())
                || !anteile.findByDokumentId(gutschriftId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Die Gutschrift ist schon zugeordnet.");
        }
        Map<Long, Beleg> geladen = belege.lade(List.of(gutschrift, rechnung));
        Ergebnis aufteilung = GutschriftAufteilung.von(geladen.get(gutschriftId), geladen.get(rechnungId));
        if (!aufteilung.stand().equals(stand)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Die Zuordnung der Rechnung hat sich geändert. Lade die Seite neu.");
        }
        if (aufteilung.ziele().isEmpty()) {
            throw new UngueltigeEingabeException(aufteilung.hinweis());
        }
        Long benutzerId = benutzer == null ? null : benutzer.getId();
        verknuepfung.verknuepfe(rechnungId, gutschriftId, benutzerId);
        int anzahl = speichere(gutschriftId, aufteilung, benutzer);
        uebernimmBetragUndStreckung(gutschriftId, aufteilung);
        // Nur IDs, keine Nummern oder Beträge
        log.info("[Gutschrift] Dokument {} zu Rechnung {} zugeordnet: {} Anteile (Benutzer {})", gutschriftId,
                rechnungId, anzahl, benutzerId);
        return anzahl;
    }

    /** Nur beim Bestätigen: Ein falsch verbundenes Paar muss sich mit {@link #lehneAb} noch lösen lassen. */
    private static void pruefeLieferant(LieferantDokument gutschrift, LieferantDokument rechnung) {
        if (gutschrift.getLieferant() == null || rechnung.getLieferant() == null
                || !Objects.equals(gutschrift.getLieferant().getId(), rechnung.getLieferant().getId())) {
            throw new UngueltigeEingabeException("Die Gutschrift und die Rechnung sind von verschiedenen Lieferanten.");
        }
    }

    private int speichere(Long gutschriftId, Ergebnis aufteilung, FrontendUserProfile benutzer) {
        if (aufteilung.art() == Art.POSITION) {
            List<PositionsZiel> positionen = aufteilung.positionsZiele().entrySet().stream().map(e -> new PositionsZiel(
                    e.getKey(), e.getValue().projektId(), e.getValue().kostenstelleId(), null)).toList();
            List<ZielDetail> details = aufteilung.ziele().stream().map(z -> new ZielDetail(z.ziel().projektId(),
                    z.ziel().kostenstelleId(), z.vorlage().getBeschreibung(), z.vorlage().getStreckungJahre())).toList();
            return zuordnung.speichereNachPositionen(gutschriftId,
                    new DokumentPositionenDto.AufteilungRequest(positionen, details), benutzer);
        }
        return zuordnung.speichereAnteile(gutschriftId, aufteilung.ziele().stream().map(z -> new Anteil(
                z.ziel().projektId(), z.ziel().kostenstelleId(), z.prozent() == null ? z.betrag() : null,
                z.prozent() == null ? null : BigDecimal.valueOf(z.prozent()), z.vorlage().getBeschreibung(),
                z.vorlage().getStreckungJahre())).toList(), benutzer);
    }

    /**
     * Gespeichert steht genau der gezeigte Betrag, auch wenn das Runden je Prozentanteil um einen Cent abweicht.
     * Verteilt die Rechnung ihre Kosten auf mehrere Jahre, mindert die Gutschrift dieselben Jahre.
     */
    private void uebernimmBetragUndStreckung(Long gutschriftId, Ergebnis aufteilung) {
        for (LieferantDokumentProjektAnteil anteil : anteile.findByDokumentId(gutschriftId)) {
            Zielbetrag ziel = aufteilung.ziele().stream().filter(z -> z.ziel().equals(Ziel.von(anteil))).findFirst()
                    .orElseThrow();
            anteil.setBerechneterBetrag(DokumentBetragsvorzeichen.alsMinderung(ziel.betrag()));
            Integer jahre = ziel.vorlage().getStreckungJahre();
            if (jahre != null && jahre > 1) {
                anteil.setStreckungStartJahr(ziel.vorlage().getStreckungStartJahr());
            }
            anteile.save(anteil);
        }
    }

    /** „Gehört nicht zu dieser Rechnung“: Der Abgleich verbindet das Paar nicht wieder, und niemand wird mehr gefragt. */
    @Transactional
    public void lehneAb(Long gutschriftId, Long rechnungId, Long benutzerId) {
        LieferantDokument gutschrift = gesperrtUndGeprueft(gutschriftId, rechnungId);
        LieferantDokument rechnung = lade(rechnungId);
        loese(gutschrift, rechnung);
        loese(rechnung, gutschrift);
        if (sperren.findeZwischen(List.of(gutschriftId, rechnungId)).isEmpty()) {
            sperren.save(new LieferantDokumentVerknuepfungSperre(gutschriftId, rechnungId, LocalDateTime.now()));
        }
        log.info("[Gutschrift] Dokument {} gehört nicht zu Rechnung {} (Benutzer {})", gutschriftId, rechnungId,
                benutzerId);
    }

    /** Die Verknüpfung gehört dem Nachfolger; nur dort entfernen wirkt in der Datenbank. */
    private void loese(LieferantDokument nachfolger, LieferantDokument vorgaenger) {
        if (nachfolger.getVerknuepfteDokumente().remove(vorgaenger)) {
            vorgaenger.getVerknuepftVon().remove(nachfolger);
            dokumente.save(nachfolger);
        }
    }

    /** Zwei Klicks gleichzeitig: Der zweite wartet und sieht dann, was der erste gespeichert hat. */
    private LieferantDokument gesperrtUndGeprueft(Long gutschriftId, Long rechnungId) {
        geschaeftsdaten.sperreZumBereinigen(List.of(gutschriftId, rechnungId));
        LieferantDokument gutschrift = lade(gutschriftId);
        if (gutschrift.getTyp() != LieferantDokumentTyp.GUTSCHRIFT
                || lade(rechnungId).getTyp() != LieferantDokumentTyp.RECHNUNG) {
            throw new UngueltigeEingabeException("Das geht nur mit einer Gutschrift und einer Rechnung.");
        }
        return gutschrift;
    }

    private LieferantDokument lade(Long id) {
        LieferantDokument dokument = dokumente.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Den Beleg gibt es nicht mehr."));
        if (dokument.getGeschaeftsdaten() == null) {
            throw new UngueltigeEingabeException("Zu diesem Beleg fehlen noch Nummer, Datum und Betrag.");
        }
        return dokument;
    }
}
