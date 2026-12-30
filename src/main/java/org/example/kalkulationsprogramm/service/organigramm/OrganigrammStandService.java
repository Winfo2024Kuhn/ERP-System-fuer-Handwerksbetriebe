package org.example.kalkulationsprogramm.service.organigramm;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.OrganigrammStand;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandZeile;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammWiederherstellenDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.OrganigrammStandRepository;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammAblage.Gespeichert;
import org.example.kalkulationsprogramm.service.organigramm.pdf.OrganigrammPdf;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Festgehaltene Stände des Organigramms mit den Namen von damals. Stände werden nie geändert oder gelöscht. */
@Service
@RequiredArgsConstructor
public class OrganigrammStandService {

    static final int MAX_NOTIZ = 200;

    /** @param nummer für den Dateinamen */
    public record StandPdf(int nummer, byte[] pdf) {
    }

    private final OrganigrammStandRepository repository;
    private final OrganigrammAblage ablage;
    private final OrganigrammStammdatenLader stammdaten;
    private final OrganigrammService organigramm;
    private final OrganigrammJson json;
    private final PdfFirmenDesign firmenDesign;

    @Transactional(readOnly = true)
    public Seite<OrganigrammStandZeile> liste(int seite, int groesse) {
        return Seite.aus(repository.findZeilen(SeitenAnfrage.von(seite, groesse, SeitenAnfrage.MAX_GROESSE, null)), z -> z);
    }

    /** Hält das gespeicherte Organigramm mit den heutigen Namen fest. */
    @Transactional
    public OrganigrammStandZeile festhalten(String notiz, String von) {
        if (notiz != null && notiz.strip().length() > MAX_NOTIZ) {
            throw new UngueltigeEingabeException("Die Notiz ist zu lang, höchstens " + MAX_NOTIZ + " Zeichen.");
        }
        Gespeichert g = ablage.sperre().orElseThrow(OrganigrammAblage::nochKeins);
        return lege(g, stammdaten.laden(), DruckTextBegrenzung.begrenze(notiz, MAX_NOTIZ), von);
    }

    @Transactional(readOnly = true)
    public OrganigrammStandDto lade(Long id) {
        OrganigrammStand s = finde(id);
        return new OrganigrammStandDto(s.getId(), s.getNummer(), s.getErstelltAm(), s.getErstelltVon(), s.getNotiz(),
                s.getAnzahlKarten(), s.getFormat(), s.getAusrichtung(), json.stand(s.getInhalt()));
    }

    /** Mit den Namen und dem Datum von damals, aber im heutigen Firmendesign. */
    @Transactional(readOnly = true)
    public StandPdf pdf(Long id) {
        OrganigrammStand s = finde(id);
        LocalDate datum = s.getErstelltAm().toLocalDate();
        return new StandPdf(s.getNummer(), OrganigrammPdf.erzeuge(json.stand(s.getInhalt()), firmenDesign.laden(), datum));
    }

    /**
     * Macht den Stand wieder zum aktuellen Organigramm. Weicht das jetzige vom neuesten Stand ab, wird es vorher selbst
     * festgehalten, damit nichts verloren geht.
     *
     * @throws OrganigrammVeraltetException wenn inzwischen jemand gespeichert hat
     */
    @Transactional
    public OrganigrammDto stelleWiederHer(Long id, OrganigrammWiederherstellenDto eingabe, String von) {
        OrganigrammPruefung.pruefeBekannt(eingabe.bekannt());
        OrganigrammStand stand = finde(id);
        Gespeichert jetzt = ablage.sperre(eingabe.version()).orElseThrow(OrganigrammAblage::nochKeins);
        OrganigrammStammdaten heute = stammdaten.laden();
        if (!istNeuesterStand(jetzt)) {
            lege(jetzt, heute, "Vor dem Wiederherstellen von Stand " + stand.getNummer(), von);
        }
        OrganigrammAnzeige damals = json.stand(stand.getInhalt());
        OrganigrammInhalt blatt = damals.alsInhalt();
        OrganigrammMerker merker = OrganigrammMerker.aus(blatt, heute, OrganigrammMerker.ausStand(damals), jetzt.merker(),
                eingabe.bekannt());
        return organigramm.uebernehme(Optional.of(jetzt), blatt, merker, heute, von);
    }

    private boolean istNeuesterStand(Gespeichert jetzt) {
        return repository.findFirstByOrderByNummerDesc()
                .filter(s -> json.stand(s.getInhalt()).alsInhalt().equals(jetzt.inhalt())).isPresent();
    }

    /** Die Zeile des Organigramms ist dabei gesperrt, deshalb kann keine Nummer doppelt vergeben werden. */
    private OrganigrammStandZeile lege(Gespeichert g, OrganigrammStammdaten heute, String notiz, String von) {
        OrganigrammAnzeige blatt = OrganigrammService.aufgeloest(g, heute);
        OrganigrammStand s = new OrganigrammStand();
        s.setNummer(repository.findFirstByOrderByNummerDesc().map(OrganigrammStand::getNummer).orElse(0) + 1);
        s.setErstelltAm(LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS));
        s.setErstelltVon(von);
        s.setNotiz(notiz);
        s.setAnzahlKarten(blatt.karten().size());
        s.setFormat(blatt.format());
        s.setAusrichtung(blatt.ausrichtung());
        s.setInhalt(json.schreibe(blatt));
        repository.saveAndFlush(s);
        return new OrganigrammStandZeile(s.getId(), s.getNummer(), s.getErstelltAm(), s.getErstelltVon(), s.getNotiz(),
                s.getAnzahlKarten(), s.getFormat(), s.getAusrichtung());
    }

    private OrganigrammStand finde(Long id) {
        return repository.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diesen Stand gibt es nicht."));
    }
}
