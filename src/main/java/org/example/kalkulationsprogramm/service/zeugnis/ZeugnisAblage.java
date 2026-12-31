package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.service.zeugnis.MerkmalsVergleich.Grad;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Hält die Teile und Zeilen eines Werkstoffzeugnisses auf dem Stand der letzten Auslesung und stößt das Aufteilen
 * an. Eine Aufteilung von Hand bleibt unberührt, eine Zeile mit Entscheidung von Hand verschwindet nie.
 */
@Component
@RequiredArgsConstructor
class ZeugnisAblage {

    /** Mehr Zeilen zeigt kein Zeugnis. */
    static final int MAX_ZEILEN = 300;

    private final ZeugnisAufteilungRepository aufteilungen;
    private final ZeugnisTeilRepository teile;
    private final ZeugnisZeileRepository zeilen;
    private final LieferantDokumentPositionRepository positionen;
    private final ApplicationEventPublisher ereignisse;

    /**
     * Übernimmt die gelesenen Zeilen. Eigene Transaktion nach der des Auslesens: Hält gerade jemand die Sperre, bleibt
     * das Ausgelesene trotzdem gespeichert, und {@link #holeNach} zieht das Zeugnis später nach.
     */
    @Transactional
    public void uebernimm(Long dokumentId) {
        sperreOderLegeAn(dokumentId).ifPresent(this::uebernimm);
    }

    /** Wie {@link #uebernimm(Long)}, aber nur, wenn das inzwischen nicht schon geschehen ist. */
    @Transactional
    public void holeNach(Long dokumentId) {
        sperreOderLegeAn(dokumentId).filter(a -> a.getVersion() == 0
                || !Objects.equals(a.getPositionenBis(), positionen.findeLetzteId(dokumentId)))
                .ifPresent(this::uebernimm);
    }

    private void uebernimm(ZeugnisAufteilung aufteilung) {
        if (aufteilung.isVonHand()) {
            return;
        }
        gleicheZeilenAb(aufteilung);
        aufteilung.erhoeheVersion();
        fordereLaufAn(aufteilung);
    }

    /**
     * Das Auslesen ist ganz gescheitert. Das Zeugnis bekommt trotzdem seinen Teil und einen Lauf, der es aufteilt oder
     * als nicht gelesen meldet. Andere Belege bleiben unberührt.
     */
    @Transactional
    public void auslesenGescheitert(Long dokumentId) {
        if (aufteilungen.sperreZeugnisDokument(dokumentId).isPresent()) {
            uebernimm(dokumentId);
        }
    }

    /** Auch ohne KI: Erst der Lauf sieht sich die Datei an und stellt fest, ob etwas von Hand zu tun ist. */
    private void fordereLaufAn(ZeugnisAufteilung aufteilung) {
        if (!aufteilung.getDokument().isZeugnisAufteilen()) {
            aufteilung.setStand(ZeugnisStand.GANZ);
            return;
        }
        aufteilung.setStand(ZeugnisStand.WIRD_GELESEN);
        aufteilung.setLaufSeit(null);
        ereignisse.publishEvent(new ZeugnisLaufAngefordert(aufteilung.getDokumentId(), aufteilung.getVersion()));
    }

    /**
     * Legt für ein Zeugnis ohne Aufteilung einen Teil über alle Seiten an, ändert sonst nichts. Ist das Dokument schon
     * ausgelesen, wurde nur seine Art umgestellt: Dann kommt kein {@link ZeugnisGelesen} mehr, und die KI teilt es
     * gleich auf. Sonst wartet sie auf das Auslesen, damit sie nicht zweimal läuft.
     */
    @Transactional
    public void sichere(Long dokumentId) {
        if (aufteilungen.existsById(dokumentId)) {
            return;
        }
        sperreOderLegeAn(dokumentId)
                .filter(a -> a.getStand() == ZeugnisStand.GANZ && a.getVersion() == 0
                        && a.getDokument().getGeschaeftsdaten() != null)
                .ifPresent(a -> {
                    a.erhoeheVersion();
                    fordereLaufAn(a);
                });
    }

    private Optional<ZeugnisAufteilung> sperreOderLegeAn(Long dokumentId) {
        Optional<ZeugnisAufteilung> vorhanden = aufteilungen.sperre(dokumentId);
        if (vorhanden.isPresent()) {
            return vorhanden;
        }
        Optional<LieferantDokument> dokument = aufteilungen.sperreZeugnisDokument(dokumentId);
        if (dokument.isEmpty()) {
            return Optional.empty();
        }
        return aufteilungen.sperre(dokumentId).or(() -> Optional.of(legeAn(dokument.get())));
    }

    private ZeugnisAufteilung legeAn(LieferantDokument dokument) {
        ZeugnisAufteilung aufteilung = aufteilungen.save(new ZeugnisAufteilung(dokument));
        ZeugnisTeil teil = new ZeugnisTeil(aufteilung);
        teil.setNr(1);
        teil.setBezeichnung(ZeugnisKiAntwort.OHNE_NAMEN);
        teile.save(teil);
        zeilen.save(ZeugnisZeile.platzhalter(teil, 1, ZeugnisKiAntwort.OHNE_NAMEN));
        aufteilungen.flush();
        gleicheZeilenAb(aufteilung);
        return aufteilung;
    }

    private void gleicheZeilenAb(ZeugnisAufteilung aufteilung) {
        Long id = aufteilung.getDokumentId();
        aufteilung.setPositionenBis(positionen.findeLetzteId(id));
        List<ZeugnisTeil> vorhandene = teile.findeZuDokument(id);
        ZeugnisTeil erster = vorhandene.getFirst();
        boolean geteilt = vorhandene.size() > 1 || erster.getSeiten() != null;
        List<ZeugnisMerkmale> gelesen = positionen.findeFuerVergleich(List.of(id)).stream()
                .filter(p -> p.positionsArt() == PositionsArt.WARE).limit(MAX_ZEILEN).map(ZeugnisMerkmale::von)
                .toList();
        if (gelesen.isEmpty()) {
            return;
        }
        List<ZeugnisZeile> alte = zeilen.findeZuDokumenten(List.of(id));
        ZeilenAbgleich abgleich = ZeilenAbgleich.von(alte, gelesen);
        abgleich.treffer().forEach(ZeugnisZeile::setMerkmale);
        List<ZeugnisZeile> bleiben = new ArrayList<>(alte);
        for (ZeugnisZeile zeile : alte) {
            if (!abgleich.treffer().containsKey(zeile) && zeile.getEntscheidung() == null) {
                bleiben.remove(zeile);
                zeilen.delete(zeile);
            }
        }
        int nr = alte.stream().mapToInt(ZeugnisZeile::getNr).max().orElse(0);
        for (ZeugnisMerkmale neu : abgleich.neu()) {
            ZeugnisTeil ziel = passenderTeil(neu, bleiben, erster);
            ziel.setUnsicher(geteilt);
            bleiben.add(zeilen.save(new ZeugnisZeile(ziel, ++nr, neu)));
        }
        if (!geteilt) {
            erster.setBezeichnung(nameFuer(bleiben));
        }
        zeilen.flush();
    }

    /** So heißt ein nicht aufgeteiltes Zeugnis: wie sein einziges Material, sonst allgemein. */
    static String nameFuer(List<ZeugnisZeile> zeilen) {
        return zeilen.size() == 1 && !zeilen.getFirst().isPlatzhalter()
                ? zeilen.getFirst().getMerkmale().getBezeichnung() : ZeugnisKiAntwort.OHNE_NAMEN;
    }

    /** Der Teil mit der ähnlichsten Zeile, ohne eine ähnliche der erste. */
    static ZeugnisTeil passenderTeil(ZeugnisMerkmale zeile, List<ZeugnisZeile> vorhandene, ZeugnisTeil erster) {
        return vorhandene.stream()
                .filter(z -> ZeilenAbgleich.grad(z.getMerkmale(), zeile).compareTo(Grad.AEHNLICH) >= 0)
                .max(Comparator.comparing(z -> ZeilenAbgleich.grad(z.getMerkmale(), zeile)))
                .map(ZeugnisZeile::getTeil).orElse(erster);
    }
}
