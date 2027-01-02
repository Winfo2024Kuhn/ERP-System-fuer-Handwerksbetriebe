package org.example.kalkulationsprogramm.service.zeugnis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentKiAufruf;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisKiAntwort.Gelesen;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisUmbau.Soll;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

/**
 * Lässt die KI ein Sammel-PDF aufteilen und hält fest, wenn nichts zu lesen war. Die KI läuft zwischen zwei kurzen
 * Transaktionen, solange ist nichts gesperrt. Hat sich die Aufteilung in der Zwischenzeit geändert, wird das Ergebnis
 * verworfen. Geht etwas schief, bleiben Teile und Zeilen, wie sie waren.
 */
@Slf4j
@Component
class ZeugnisLesen {

    /** Größere Dateien nimmt die KI nicht an. */
    private static final long MAX_BYTES = 14L * 1024 * 1024;

    private final ZeugnisAufteilungRepository aufteilungen;
    private final ZeugnisTeilRepository teile;
    private final ZeugnisZeileRepository zeilen;
    private final ZeugnisDateien dateien;
    private final ZeugnisUmbau umbau;
    private final KiDienst ki;
    private final DokumentKiAufruf kiAufruf;
    private final ObjectMapper mapper;
    private final Clock uhr;
    private final TransactionTemplate transaktion;

    ZeugnisLesen(ZeugnisAufteilungRepository aufteilungen, ZeugnisTeilRepository teile, ZeugnisZeileRepository zeilen,
            ZeugnisDateien dateien, ZeugnisUmbau umbau, KiDienst ki, DokumentKiAufruf kiAufruf,
            ObjectMapper mapper, Clock uhr, PlatformTransactionManager transaktionen) {
        this.aufteilungen = aufteilungen;
        this.teile = teile;
        this.zeilen = zeilen;
        this.dateien = dateien;
        this.umbau = umbau;
        this.ki = ki;
        this.kiAufruf = kiAufruf;
        this.mapper = mapper;
        this.uhr = uhr;
        this.transaktion = new TransactionTemplate(transaktionen);
    }

    /** @param zeilen in der Reihenfolge, in der die KI sie nummeriert bekommt */
    private record Auftrag(Path pdf, List<ZeugnisMerkmale> zeilen) {
    }

    /** @param version Stand, für den der Lauf angefordert wurde */
    void lies(Long dokumentId, long version) {
        Auftrag auftrag = transaktion.execute(s -> beginne(dokumentId, version));
        if (auftrag == null) {
            return;
        }
        ZeugnisDateien.Lage lage = ZeugnisDateien.lage(auftrag.pdf());
        Optional<ZeugnisKiAntwort> antwort = Optional.empty();
        boolean lesbar = lage.grundGegenAufteilen() == null;
        if (lesbar) {
            antwort = frage(dokumentId, auftrag, lage.seiten());
        }
        ZeugnisKiAntwort ergebnis = antwort.orElse(null);
        transaktion.executeWithoutResult(s -> gueltig(dokumentId, version).ifPresent(a -> {
            a.erhoeheVersion();
            if (ergebnis == null) {
                bleibtWieBisher(a, lesbar);
            } else {
                uebernimm(a, ergebnis, lage.seiten());
            }
        }));
    }

    private Auftrag beginne(Long dokumentId, long version) {
        return gueltig(dokumentId, version).map(a -> {
            a.setLaufSeit(LocalDateTime.now(uhr));
            List<ZeugnisMerkmale> gelesen = zeilen.findeZuDokumenten(List.of(dokumentId)).stream()
                    .filter(z -> !z.isPlatzhalter()).map(ZeugnisZeile::getMerkmale).toList();
            return new Auftrag(dateien.pdf(a.getDokument()).orElse(null), gelesen);
        }).orElse(null);
    }

    /** Leer, wenn inzwischen neu ausgelesen oder von Hand gespeichert wurde. */
    private Optional<ZeugnisAufteilung> gueltig(Long dokumentId, long version) {
        return aufteilungen.sperre(dokumentId)
                .filter(a -> a.getStand() == ZeugnisStand.WIRD_GELESEN && a.getVersion() == version && !a.isVonHand());
    }

    private Optional<ZeugnisKiAntwort> frage(Long dokumentId, Auftrag auftrag, int seiten) {
        try {
            if (!ki.verfuegbar(KiFunktion.DOKUMENT_ANALYSE) || Files.size(auftrag.pdf()) > MAX_BYTES) {
                return Optional.empty();
            }
            String json = kiAufruf.rufKiMitPrompt(Files.readAllBytes(auftrag.pdf()), "application/pdf",
                    ZeugnisKiAntwort.frage(auftrag.zeilen(), seiten));
            return ZeugnisKiAntwort.lies(mapper, json, seiten, auftrag.zeilen().size());
        } catch (IOException | RuntimeException e) {
            log.warn("[Zeugnis] Dokument {} nicht aufgeteilt: {}", dokumentId, e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** @param aufteilbar {@code false}, wenn es gar nichts aufzuteilen gibt; dann genügt es, dass Material dasteht */
    private void bleibtWieBisher(ZeugnisAufteilung a, boolean aufteilbar) {
        List<ZeugnisTeil> vorhandene = teile.findeZuDokument(a.getDokumentId());
        if (vorhandene.size() > 1 || vorhandene.getFirst().getSeiten() != null) {
            a.setStand(ZeugnisStand.PRUEFEN);
        } else {
            boolean ohneMaterial = zeilen.findeZuDokumenten(List.of(a.getDokumentId())).stream()
                    .allMatch(ZeugnisZeile::isPlatzhalter);
            a.setStand(aufteilbar || ohneMaterial ? ZeugnisStand.NICHT_GELESEN : ZeugnisStand.GANZ);
        }
    }

    private void uebernimm(ZeugnisAufteilung a, ZeugnisKiAntwort antwort, int seitenGesamt) {
        List<ZeugnisZeile> vorhandene = new ArrayList<>(zeilen.findeZuDokumenten(List.of(a.getDokumentId())));
        List<ZeugnisZeile> ersetzbar = vorhandene.stream().filter(ZeugnisZeile::istErsetzbar).toList();
        vorhandene.removeAll(ersetzbar);
        zeilen.deleteAll(ersetzbar);
        // Die KI kennt nur die gelesenen Zeilen und zählt sie ab 1; ein zugeordneter Platzhalter steht deshalb dahinter.
        vorhandene.sort(Comparator.comparing(ZeugnisZeile::isPlatzhalter));
        List<List<ZeugnisZeile>> verteilt = new ArrayList<>();
        Set<Integer> unsicher = new HashSet<>();
        antwort.teile().forEach(t -> verteilt.add(new ArrayList<>()));
        for (int i = 0; i < vorhandene.size(); i++) {
            int nr = i + 1;
            List<Integer> genannt = new ArrayList<>();
            for (int t = 0; t < antwort.teile().size(); t++) {
                if (antwort.teile().get(t).zeilen().contains(nr)) {
                    genannt.add(t);
                }
            }
            int ziel = genannt.isEmpty() ? aehnlichster(vorhandene.get(i), antwort.teile()) : genannt.getFirst();
            verteilt.get(ziel).add(vorhandene.get(i));
            if (genannt.size() != 1) {
                unsicher.add(ziel);
            }
        }
        boolean ganz = antwort.teile().size() == 1 && antwort.teile().getFirst().seiten().size() == seitenGesamt;
        Set<ZeugnisTeil> frei = new HashSet<>(teile.findeZuDokument(a.getDokumentId()));
        List<Soll> soll = new ArrayList<>();
        for (int t = 0; t < antwort.teile().size(); t++) {
            Gelesen g = antwort.teile().get(t);
            soll.add(new Soll(wiederverwendbar(verteilt.get(t), frei), ganz ? List.of() : g.seiten(),
                    g.merkmale().getBezeichnung(), g.art(), g.unsicher() || unsicher.contains(t), verteilt.get(t),
                    verteilt.get(t).isEmpty() ? List.of(g.merkmale()) : List.of()));
        }
        umbau.bringeAuf(a, soll, seitenGesamt);
        List<List<Integer>> seiten = antwort.teile().stream().map(Gelesen::seiten).toList();
        boolean pruefen = soll.stream().anyMatch(Soll::unsicher) || ZeugnisSeiten.mehrfachBelegt(seiten)
                || !ZeugnisSeiten.offene(seiten, seitenGesamt).isEmpty();
        a.setStand(pruefen ? ZeugnisStand.PRUEFEN : ganz ? ZeugnisStand.GANZ : ZeugnisStand.AUFGETEILT);
    }

    /** Ein bisheriger Teil, aus dem Zeilen kommen, behält seine ID und seine Projekte. */
    private static ZeugnisTeil wiederverwendbar(List<ZeugnisZeile> zeilen, Set<ZeugnisTeil> frei) {
        return zeilen.stream().map(ZeugnisZeile::getTeil).filter(frei::remove).findFirst().orElse(null);
    }

    private static int aehnlichster(ZeugnisZeile zeile, List<Gelesen> teile) {
        int bester = 0;
        for (int t = 1; t < teile.size(); t++) {
            if (ZeilenAbgleich.grad(zeile.getMerkmale(), teile.get(t).merkmale()).compareTo(
                    ZeilenAbgleich.grad(zeile.getMerkmale(), teile.get(bester).merkmale())) > 0) {
                bester = t;
            }
        }
        return bester;
    }
}
