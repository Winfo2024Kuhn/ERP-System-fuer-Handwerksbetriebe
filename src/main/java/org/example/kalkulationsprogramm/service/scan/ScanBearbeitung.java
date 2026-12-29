package org.example.kalkulationsprogramm.service.scan;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.ScanAblehnung;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegBearbeitung;
import org.example.kalkulationsprogramm.util.NachCommit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Berichtigt am Handy, was die KI falsch oder gar nicht gelesen hat. Gespeichert wird über {@link BelegBearbeitung},
 * damit Protokoll und Lieferanten-Dokument wie am PC mitlaufen.
 */
@Service
@RequiredArgsConstructor
public class ScanBearbeitung {

    static final String WIRD_GELESEN = "Der Scan wird gerade gelesen. Bitte warte einen Moment.";
    static final String NICHT_MEHR_AENDERBAR = "Das Büro hat diesen Scan schon bearbeitet. Du kannst ihn nicht mehr ändern.";
    static final String INZWISCHEN_GEAENDERT =
            "Der Eintrag wurde inzwischen geändert. Bitte sieh ihn dir noch einmal an.";
    /** So verlangt es {@link BelegDto.UpdateRequest}: {@code null} hieße dort „unverändert“. */
    private static final Long OHNE_LIEFERANT = -1L;

    private final ScanZugriff zugriff;
    private final BelegRepository belege;
    private final LieferantenRepository lieferanten;
    private final BelegPositionRepository positionen;
    private final BelegBearbeitung bearbeitung;
    private final ScanPositionenNachlesen nachlesen;
    private final ScanAnsicht ansicht;
    private final TransactionTemplate transaktion;

    /**
     * Speichert Art, Lieferant und Aufteilung. Ein nicht angenommener Scan wird mit erlaubter Art wieder angenommen.
     * Der Wechsel auf „nur Teile“ liest danach im Hintergrund die Posten.
     *
     * @throws ResponseStatusException 403 Art oder Aufteilung nicht erlaubt, 404 fremd, 409 nicht mehr änderbar oder inzwischen
     *                                 von jemand anderem geändert
     */
    public ScanDto.Scan aendern(Long mitarbeiterId, Long id, ScanDto.Aendern eingabe) {
        ScanRechte rechte = zugriff.mitScanrecht(mitarbeiterId);
        // Vorab ohne Sperre: Die KI hält den Beleg beim Lesen fest, darauf soll das Handy nicht warten.
        transaktion.executeWithoutResult(s ->
                pruefe(ScanZugriff.eigener(belege.findById(id).orElse(null), mitarbeiterId), eingabe, rechte));
        return transaktion.execute(s -> {
            Beleg beleg = ScanZugriff.eigener(belege.findByIdZumAendern(id).orElse(null), mitarbeiterId);
            pruefe(beleg, eingabe, rechte);
            return speichere(beleg, eingabe, rechte);
        });
    }

    /**
     * Dieselbe Datei kommt noch einmal, obwohl der Scan nicht angenommen war. Darf der Mitarbeiter die Art inzwischen
     * scannen oder schickt er eine erlaubte mit, wird der Scan angenommen, sonst steht die Meldung wieder da. Läuft in
     * der Transaktion des Hochladens.
     *
     * @param art         schon geprüfte Art vom Handy, {@code null} = die erkannte
     * @param lieferantId unbekannte werden ignoriert, wie beim ersten Hochladen
     */
    ScanDto.Scan nimmErneutHochgeladenenAn(Long id, LieferantDokumentTyp art, Long lieferantId, ScanRechte rechte) {
        Beleg beleg = belege.findByIdZumAendern(id).orElseThrow();
        LieferantDokumentTyp gewaehlt = art != null ? art : beleg.getDokumentTyp();
        if (!rechte.darf(gewaehlt)) {
            beleg.setScanAblehnung(ScanAblehnung.OFFEN);
            belege.flush();
            return ansicht.von(beleg, rechte);
        }
        Long bekannter = lieferantId != null && lieferanten.existsById(lieferantId) ? lieferantId : null;
        return speichere(beleg, new ScanDto.Aendern(gewaehlt.name(), bekannter, beleg.getAufteilungsModus().name(),
                beleg.getVersion()), rechte);
    }

    /** Meldung „nicht angenommen“ weggetippt: Der Scan steht nicht mehr in der Liste. Mehrfach aufrufbar. */
    public void gesehen(Long mitarbeiterId, Long id) {
        zugriff.mitScanrecht(mitarbeiterId);
        transaktion.executeWithoutResult(s -> {
            Beleg beleg = ScanZugriff.eigener(belege.findByIdZumAendern(id).orElse(null), mitarbeiterId);
            if (!beleg.istNichtAngenommen()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Dieser Scan wurde angenommen.");
            }
            beleg.setScanAblehnung(ScanAblehnung.GESEHEN);
        });
    }

    private static void pruefe(Beleg beleg, ScanDto.Aendern eingabe, ScanRechte rechte) {
        LieferantDokumentTyp art = ScanEingabe.art(eingabe.art());
        BelegAufteilungsModus aufteilung = ScanEingabe.aufteilung(eingabe, beleg.getAufteilungsModus());
        ScanEingabe.pruefeLieferant(eingabe.lieferantId());
        ScanEingabe.pruefeVersion(eingabe.version());

        ScanEingabe.erlaubteArt(art.name(), rechte);
        if (aufteilung == BelegAufteilungsModus.TEILWEISE && beleg.getAufteilungsModus() != aufteilung
                && !rechte.darfAlles()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Du darfst Belege nicht aufteilen. Wende dich an deinen Administrator.");
        }

        ScanStand stand = ScanStand.von(beleg, LocalDateTime.now());
        if (!ScanAnsicht.offenZumAendern(beleg, stand)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    stand == ScanStand.WIRD_GELESEN ? WIRD_GELESEN : NICHT_MEHR_AENDERBAR);
        }
        if (!eingabe.version().equals(beleg.getVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, INZWISCHEN_GEAENDERT);
        }
        if (!ScanAnsicht.artErlaubt(beleg, rechte)) {
            ScanEingabe.erlaubteArt(beleg.getDokumentTyp().name(), rechte);
        }
    }

    private ScanDto.Scan speichere(Beleg beleg, ScanDto.Aendern eingabe, ScanRechte rechte) {
        ScanPositionenNachlesen.beendeLesen(beleg); // nur nach einem Neustart mittendrin noch offen
        BelegDto.UpdateRequest felder = new BelegDto.UpdateRequest();
        felder.setDokumentTyp(ScanEingabe.art(eingabe.art()).name());
        felder.setAufteilungsModus(ScanEingabe.aufteilung(eingabe, beleg.getAufteilungsModus()).name());
        felder.setLieferantId(lieferant(beleg, eingabe));
        if (beleg.istNichtAngenommen()) {
            felder.setStatus(BelegStatus.NEU.name());
        }
        BelegAufteilungsModus vorher = beleg.getAufteilungsModus();
        bearbeitung.aendernAmHandy(beleg.getId(), felder, beleg.getUploadedBy());
        if (vorher != beleg.getAufteilungsModus()) {
            beginneAuswahl(beleg);
        }
        belege.flush(); // die Antwort braucht schon die neue Version
        return ansicht.von(beleg, rechte);
    }

    /**
     * Ein nicht angenommener Scan zeigt seinen Lieferanten nicht. Ohne Angabe gilt deshalb der erkannte; war keiner
     * eindeutig, wird der gelesene Name noch einmal gesucht. Sonst heißt „ohne Angabe“ kein Lieferant.
     */
    private Long lieferant(Beleg beleg, ScanDto.Aendern eingabe) {
        if (eingabe.lieferantId() != null) {
            return eingabe.lieferantId();
        }
        if (!beleg.istNichtAngenommen()) {
            return OHNE_LIEFERANT;
        }
        return beleg.getLieferant() != null ? null
                : LieferantVorschlaege.eindeutig(beleg.getKiVorgeschlagenerLieferant(), lieferanten)
                        .map(Lieferanten::getId).orElse(null);
    }

    private void beginneAuswahl(Beleg beleg) {
        beleg.setPositionenGewaehlt(false);
        if (beleg.getAufteilungsModus() != BelegAufteilungsModus.TEILWEISE
                || !positionen.findByBelegIdOrderBySortierungAsc(beleg.getId()).isEmpty()) {
            return;
        }
        beleg.setKiAnalyseStatus(BelegKiAnalyseStatus.PENDING);
        beleg.setKiGestartetAm(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS));
        Long id = beleg.getId();
        NachCommit.ausfuehren(() -> nachlesen.lies(id));
    }
}
