package org.example.kalkulationsprogramm.service.zeugnis;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Teil;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeugnis;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnungen.Auswertung;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Zeigt ein Zeugnis-Dokument mit seinen Teilen, Zeilen und der gerade geltenden Zuordnung. */
@Service
@RequiredArgsConstructor
public class ZeugnisAnsicht {

    private final ZeugnisAblage ablage;
    private final ZeugnisAufteilungRepository aufteilungen;
    private final ZeugnisTeilRepository teile;
    private final ZeugnisZeileRepository zeilen;
    private final ZeugnisZuordnungen zuordnungen;
    private final ZeugnisDateien dateien;
    private final Clock uhr;

    static ResponseStatusException nichtGefunden() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Dieses Zeugnis gibt es nicht.");
    }

    static ResponseStatusException zeileNichtGefunden() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Diese Zeile gibt es nicht mehr. Bitte lade das Zeugnis neu.");
    }

    @Transactional
    public Zeugnis zeugnis(Long dokumentId, ZeugnisSicht sicht) {
        ablage.sichere(dokumentId);
        ZeugnisAufteilung a = aufteilungen.findeZeugnis(dokumentId).orElseThrow(ZeugnisAnsicht::nichtGefunden);
        List<ZeugnisTeil> vorhandene = teile.findeZuDokument(dokumentId);
        Map<Long, List<ZeugnisZeile>> jeTeil = zeilen.findeZuDokumenten(List.of(dokumentId)).stream()
                .collect(Collectors.groupingBy(z -> z.getTeil().getId()));
        Auswertung auswertung = zuordnungen.zuZeugnissen(List.of(dokumentId));
        LocalDateTime jetzt = LocalDateTime.now(uhr);
        ZeugnisDateien.Lage lage = dateien.lage(a.getDokument());
        String grund = ZeugnisDateien.grundGegenAufteilen(a, lage, jetzt);
        List<Integer> offen = lage.seiten() == null ? List.of() : ZeugnisSeiten.offene(
                vorhandene.stream().map(t -> ZeugnisSeiten.von(t, lage.seiten())).toList(), lage.seiten());
        return new Zeugnis(dokumentId, a.getVersion(), lage.seiten(), stand(a, vorhandene.size() > 1, jetzt), a.isVonHand(),
                ZeugnisDtos.name(a.getBearbeitetVon()), a.getBearbeitetAm(), grund == null,
                // Bei einem Zeugnis von früher ist Ganzbleiben normal und braucht keine Erklärung.
                a.getDokument().isZeugnisAufteilen() ? grund : null, offen,
                "/api/lieferant-dokumente/" + dokumentId + "/download", sicht.darfBearbeiten(),
                vorhandene.stream().map(t -> teil(t, jeTeil.getOrDefault(t.getId(), List.of()), auswertung,
                        dokumentId, sicht)).toList());
    }

    /** Ist ein Lauf abgebrochen, ein schon aufgeteiltes Zeugnis aber aufgeteilt geblieben, soll jemand nachsehen. */
    static ZeugnisStand stand(ZeugnisAufteilung a, boolean geteilt, LocalDateTime jetzt) {
        ZeugnisStand stand = a.geltenderStand(jetzt);
        return stand == ZeugnisStand.NICHT_GELESEN && geteilt ? ZeugnisStand.PRUEFEN : stand;
    }

    private static Teil teil(ZeugnisTeil t, List<ZeugnisZeile> zeilen, Auswertung auswertung, Long dokumentId,
            ZeugnisSicht sicht) {
        return new Teil(t.getId(), t.getNr(), t.getSeiten(), t.getBezeichnung(), t.getArt(), t.isUnsicher(),
                ZeugnisDtos.teilPdf(t.getId()),
                zeilen.stream().map(z -> ZeugnisDtos.zeile(z, auswertung.zu(dokumentId, z), sicht)).toList());
    }

    @Transactional(readOnly = true)
    public Zeile zeile(Long zeileId, ZeugnisSicht sicht) {
        Long dokumentId = zeilen.findeDokumentId(zeileId).orElseThrow(ZeugnisAnsicht::zeileNichtGefunden);
        ZeugnisZeile zeile = zeilen.findById(zeileId).orElseThrow(ZeugnisAnsicht::zeileNichtGefunden);
        return ZeugnisDtos.zeile(zeile, zuordnungen.zuZeugnissen(List.of(dokumentId)).zu(dokumentId, zeile), sicht);
    }
}
