package org.example.kalkulationsprogramm.service.zeugnis;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.PositionsSuchtext;
import org.example.kalkulationsprogramm.domain.ZeugnisProjekt;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnis;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Suchtreffer;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Lagerware und Reststücke: Zeugnis suchen und von Hand zum Projekt hinzufügen oder wieder entfernen. */
@Service
@RequiredArgsConstructor
public class LagerZeugnisse {

    private final ZeugnisTeilRepository teile;
    private final ZeugnisAufteilungRepository aufteilungen;
    private final ZeugnisProjektRepository verknuepfungen;
    private final ProjektRepository projekte;
    private final ProjektZeugnisOrdner ordner;
    private final ProjektZeugnisRechner rechner;
    private final ZeugnisKarten karten;
    private final Clock uhr;

    /** @param projektId {@code null} = ohne Projekt, dann ist kein Treffer „schon im Projekt“ */
    @Transactional(readOnly = true)
    public Seite<Suchtreffer> suche(String q, Long projektId, Pageable seite, ZeugnisSicht sicht) {
        String eingabe = q == null ? "" : q.strip();
        List<String> woerter = PositionsSuchtext.suchwoerter(eingabe);
        if (woerter.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte gib mindestens 2 Zeichen ein.");
        }
        if (eingabe.length() > PositionsSuchtext.MAX_EINGABE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte gib höchstens 200 Zeichen ein.");
        }
        List<String> muster = new ArrayList<>(woerter.stream().map(PositionsSuchtext::enthaeltMuster).toList());
        while (muster.size() < PositionsSuchtext.MAX_WOERTER) {
            muster.add(null);
        }
        Page<Long> treffer = teile.suche(muster.get(0), muster.get(1), muster.get(2), muster.get(3), muster.get(4),
                seite);
        Set<Long> imProjekt = projektId == null || treffer.isEmpty() ? Set.of() : teilIds(projektId);
        List<ProjektZeugnis> gefunden = karten.zu(rechner.eintraege(treffer.getContent()), sicht);
        return new Seite<>(gefunden.stream().map(z -> new Suchtreffer(z, imProjekt.contains(z.teilId()))).toList(),
                treffer.getTotalElements(), seite.getPageNumber(), seite.getPageSize());
    }

    private Set<Long> teilIds(Long projektId) {
        return rechner.rechne(projektId).eintraege().stream().map(e -> e.teil().getId()).collect(Collectors.toSet());
    }

    /** Doppelt hinzufügen ändert nichts. */
    @Transactional
    public void fuegeHinzu(Long projektId, Long teilId, Mitarbeiter von) {
        ordner.pruefeProjekt(projektId);
        Long dokumentId = teile.findeTeil(teilId).map(t -> t.getAufteilung().getDokumentId())
                .orElseThrow(ZeugnisAnsicht::nichtGefunden);
        // Gesperrt, damit der Teil nicht zugleich beim Aufteilen verschwindet und nichts doppelt entsteht.
        aufteilungen.sperre(dokumentId);
        if (verknuepfungen.findByTeilIdAndProjektId(teilId, projektId).isEmpty()) {
            ZeugnisTeil teil = teile.findById(teilId).orElseThrow(ZeugnisAnsicht::nichtGefunden);
            verknuepfungen.save(new ZeugnisProjekt(teil, projekte.getReferenceById(projektId), von,
                    LocalDateTime.now(uhr)));
        }
    }

    @Transactional
    public void entferne(Long projektId, Long teilId) {
        ordner.pruefeProjekt(projektId);
        Optional<ZeugnisProjekt> vonHand = verknuepfungen.findByTeilIdAndProjektId(teilId, projektId);
        if (vonHand.isPresent()) {
            verknuepfungen.delete(vonHand.get());
        } else if (teilIds(projektId).contains(teilId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Dieses Zeugnis gehört über die Rechnung zum Projekt. Ändere dort die Zuordnung.");
        } else {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Dieses Zeugnis gehört nicht zum Projekt.");
        }
    }
}
