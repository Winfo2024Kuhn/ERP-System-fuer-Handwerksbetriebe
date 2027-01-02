package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.LieferbelegPosition;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.OffenerVorschlag;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.PositionOhneZeugnis;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnis;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnisse;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferbelegPositionRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.wareneingang.InBloecken;
import org.example.kalkulationsprogramm.service.zeugnis.ProjektZeugnisRechner.Eintrag;
import org.example.kalkulationsprogramm.service.zeugnis.ProjektZeugnisRechner.Ergebnisse;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Der Projektordner „Zertifizierungsunterlagen“: Zeugnisse, offene Vorschläge und Positionen ohne Zeugnis. */
@Service
@RequiredArgsConstructor
public class ProjektZeugnisOrdner {

    private final ProjektRepository projekte;
    private final ProjektZeugnisRechner rechner;
    private final ZeugnisKarten karten;
    private final LieferbelegPositionRepository positionen;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumente;

    void pruefeProjekt(Long projektId) {
        if (!projekte.existsById(projektId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Dieses Projekt gibt es nicht.");
        }
    }

    @Transactional(readOnly = true)
    public ProjektZeugnisse liste(Long projektId, Pageable seite, ZeugnisSicht sicht) {
        pruefeProjekt(projektId);
        Ergebnisse e = rechner.rechne(projektId);
        Seite<Eintrag> ausschnitt = ZeugnisDtos.seite(e.eintraege(), seite);
        Seite<ProjektZeugnis> zeugnisse = new Seite<>(karten.zu(ausschnitt.eintraege(), sicht), ausschnitt.gesamt(),
                ausschnitt.seite(), ausschnitt.seitenGroesse());
        return new ProjektZeugnisse(zeugnisse, e.offen().size(),
                sicht.darf(LieferantDokumentTyp.RECHNUNG) ? e.ohneZeugnis().size() : null,
                geschaeftsdokumente.zaehleNeuAufzuteilende(projektId), sicht.darfBearbeiten());
    }

    @Transactional(readOnly = true)
    public Seite<OffenerVorschlag> offen(Long projektId, Pageable seite, ZeugnisSicht sicht) {
        pruefeProjekt(projektId);
        return ZeugnisDtos.seite(rechner.rechne(projektId).offen().stream().map(o -> new OffenerVorschlag(
                o.dokument().getId(), o.dokument().getLieferant().getId(),
                o.dokument().getLieferant().getLieferantenname(),
                ZeugnisDtos.zeile(o.zeile(), o.ergebnis(), sicht))).toList(), seite);
    }

    /** Verlangt das Recht, Rechnungen zu sehen, denn die Positionen stammen von dort. */
    @Transactional(readOnly = true)
    public Seite<PositionOhneZeugnis> ohneZeugnis(Long projektId, Pageable seite, ZeugnisSicht sicht) {
        pruefeProjekt(projektId);
        if (!sicht.darf(LieferantDokumentTyp.RECHNUNG)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Du darfst keine Rechnungen sehen.");
        }
        Ergebnisse e = rechner.rechne(projektId);
        List<LieferbelegPosition> ohne = InBloecken.lade(e.rechnungen(), positionen::findeWare).stream()
                .filter(p -> e.ohneZeugnis().containsKey(p.id())).toList();
        Seite<LieferbelegPosition> ausschnitt = ZeugnisDtos.seite(ohne, seite);
        Map<Long, String> lieferanten = new HashMap<>();
        Set<Long> belege = ausschnitt.eintraege().stream().map(LieferbelegPosition::dokumentId)
                .collect(Collectors.toSet());
        if (!belege.isEmpty()) {
            positionen.findeLieferanten(belege).forEach(l -> lieferanten.put(l.getDokumentId(), l.getName()));
        }
        return new Seite<>(ausschnitt.eintraege().stream().map(p -> new PositionOhneZeugnis(
                ZeugnisDtos.position(p, e.ohneZeugnis().get(p.id())), lieferanten.get(p.dokumentId()))).toList(),
                ausschnitt.gesamt(), ausschnitt.seite(), ausschnitt.seitenGroesse());
    }

    /** Zeugnis-Dokumente, von denen mindestens ein Teil zu diesem Projekt gehört. */
    @Transactional(readOnly = true)
    public Set<Long> dokumentIds(Long projektId) {
        return rechner.rechne(projektId).eintraege().stream().map(e -> e.dokument().getId())
                .collect(Collectors.toSet());
    }
}
