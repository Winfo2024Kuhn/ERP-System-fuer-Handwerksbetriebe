package org.example.kalkulationsprogramm.service.bgbescheid;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.BgBeitragsbescheid;
import org.example.kalkulationsprogramm.domain.BgBeitragsbescheidFassung;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidFassungDto;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidFassungRepository;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.example.kalkulationsprogramm.service.pdf.AbgelegtePdf;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Frühere Stände von BG-Bescheiden: {@link #sichere} hält den bisherigen Stand (Jahr, Beitrag,
 * Lohnsumme, PDF-Verweis) samt Zeitpunkt und Benutzer fest, bevor {@link BgBescheidSpeichern} etwas ändert. Keine PDF wird gelöscht;
 * {@link #seite} liest die Stände seitenweise (neueste zuerst), {@link #pdf} liefert die PDF eines Stands.
 */
@Service
@RequiredArgsConstructor
public class BgBescheidFassungen {

    static final int MAX_GROESSE = 50;

    private final BgBeitragsbescheidFassungRepository fassungRepository;
    private final BgBeitragsbescheidRepository bescheidRepository;
    private final BgBescheidDateiablage dateiablage;
    private final Clock clock;

    /**
     * Speichert den jetzigen Stand als Fassung. In der Transaktion der Änderung aufrufen.
     *
     * @param ersetztVon Anzeigename des angemeldeten Benutzers; leer = unbekannt
     */
    public BgBeitragsbescheidFassung sichere(BgBeitragsbescheid bescheid, String ersetztVon) {
        BgBeitragsbescheidFassung fassung = new BgBeitragsbescheidFassung();
        fassung.setBescheid(bescheid);
        fassung.setJahr(bescheid.getJahr());
        fassung.setBeitrag(bescheid.getBeitrag());
        fassung.setLohnsumme(bescheid.getLohnsumme());
        fassung.setPdfDateiname(bescheid.getPdfDateiname());
        fassung.setPdfOriginalname(bescheid.getPdfOriginalname());
        fassung.setErsetztAm(LocalDateTime.now(clock));
        fassung.setErsetztVon(FrontendUserPrincipal.bereinigterName(ersetztVon));
        return fassungRepository.save(fassung);
    }

    /**
     * Eine Seite der Fassungen, neueste zuerst; begrenzt über {@link SeitenAnfrage} ({@code groesse} 1 …
     * {@value #MAX_GROESSE}). 404, wenn es den Bescheid nicht gibt.
     */
    @Transactional(readOnly = true)
    public Seite<BgBescheidFassungDto> seite(Long bescheidId, int seite, int groesse) {
        if (bescheidId == null || !bescheidRepository.existsById(bescheidId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bescheid nicht gefunden.");
        }
        // Sortierung steht in der Abfrage (ersetztAm desc, id desc)
        return Seite.aus(fassungRepository.seite(bescheidId,
                SeitenAnfrage.von(seite, groesse, MAX_GROESSE, Sort.unsorted())), BgBescheidFassungen::dto);
    }

    /** Die PDF einer Fassung; leer, wenn es Fassung, Datei oder einen gültigen Pfad nicht gibt. */
    @Transactional(readOnly = true)
    public Optional<AbgelegtePdf> pdf(Long fassungId) {
        if (fassungId == null) {
            return Optional.empty();
        }
        return fassungRepository.findById(fassungId).flatMap(f -> dateiablage.finde(f.getPdfDateiname())
                .map(pfad -> new AbgelegtePdf(pfad, BgBescheidAnzeige.anzeigeName(f.getPdfOriginalname()))));
    }

    private static BgBescheidFassungDto dto(BgBeitragsbescheidFassung f) {
        return new BgBescheidFassungDto(f.getId(), f.getJahr(), f.getBeitrag(), f.getLohnsumme(),
                BgSatzRegel.satz(f.getBeitrag(), f.getLohnsumme()), f.getPdfOriginalname(), f.getErsetztAm(),
                f.getErsetztVon());
    }
}
