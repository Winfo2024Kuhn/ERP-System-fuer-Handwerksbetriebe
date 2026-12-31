package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisProjekt;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.repository.ZeugnisProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Bringt die Teile eines Zeugnisses auf eine neue Liste, egal ob sie von der KI oder von Hand kommt. Zeilen ziehen mit
 * ihrer Entscheidung um, und was von Hand zu einem Projekt hinzugefügt wurde, bleibt dort: Neue Teile erben es von den
 * Teilen, aus denen sie entstanden sind. Der Aufrufer hat die Aufteilung gesperrt.
 */
@Component
@RequiredArgsConstructor
class ZeugnisUmbau {

    private final ZeugnisTeilRepository teile;
    private final ZeugnisZeileRepository zeilen;
    private final ZeugnisProjektRepository projekte;

    /**
     * @param bisher     dieser Teil bleibt; {@code null} = neuer Teil
     * @param seiten     leer = alle Seiten
     * @param zeilen     Platzhalter ohne Entscheidung fallen weg, wenn der Teil andere Zeilen hat
     * @param neueZeilen zusätzliche Zeilen; hat ein Teil gar keine, bekommt er einen Platzhalter mit seinem Namen
     */
    record Soll(ZeugnisTeil bisher, List<Integer> seiten, String bezeichnung, String art, boolean unsicher,
            List<ZeugnisZeile> zeilen, List<ZeugnisMerkmale> neueZeilen) {
    }

    /** Jede vorhandene Zeile muss in genau einem Teil stehen oder vorher gelöscht sein. */
    void bringeAuf(ZeugnisAufteilung aufteilung, List<Soll> liste, Integer seitenGesamt) {
        List<ZeugnisTeil> alte = teile.findeZuDokument(aufteilung.getDokumentId());
        List<ZeugnisProjekt> hinzugefuegt = alte.isEmpty() ? List.of()
                : projekte.findeZuTeilen(alte.stream().map(ZeugnisTeil::getId).toList());
        List<Set<ZeugnisTeil>> quellen = liste.stream().map(s -> quellen(s, alte, seitenGesamt)).toList();
        List<ZeugnisTeil> neue = new ArrayList<>();
        for (Soll soll : liste) {
            neue.add(speichere(aufteilung, soll, neue.size() + 1));
        }
        vererbe(hinzugefuegt, liste, quellen, neue);
        List<ZeugnisTeil> weg = alte.stream().filter(t -> !neue.contains(t)).toList();
        projekte.deleteAll(hinzugefuegt.stream().filter(p -> weg.contains(p.getTeil())).toList());
        // Erst müssen die Zeilen umgezogen sein, sonst löscht die Datenbank sie mit dem alten Teil.
        zeilen.flush();
        teile.deleteAll(weg);
        teile.flush();
    }

    private ZeugnisTeil speichere(ZeugnisAufteilung aufteilung, Soll soll, int nr) {
        ZeugnisTeil teil = soll.bisher() == null ? new ZeugnisTeil(aufteilung) : soll.bisher();
        teil.setNr(nr);
        teil.setSeiten(soll.seiten().isEmpty() ? null : PdfSeitenAuswahl.alsText(soll.seiten()));
        teil.setBezeichnung(soll.bezeichnung());
        teil.setArt(soll.art());
        teil.setUnsicher(soll.unsicher());
        teile.save(teil);
        int zeilenNr = 1;
        boolean braucht = soll.neueZeilen().isEmpty() && soll.zeilen().stream().allMatch(ZeugnisZeile::istErsetzbar);
        for (ZeugnisZeile zeile : soll.zeilen()) {
            if (zeile.istErsetzbar() && !(braucht && zeilenNr == 1)) {
                zeilen.delete(zeile);
                continue;
            }
            zeile.setTeil(teil);
            zeile.benennePlatzhalter(soll.bezeichnung());
            zeile.setNr(zeilenNr++);
        }
        for (ZeugnisMerkmale merkmale : soll.neueZeilen()) {
            zeilen.save(new ZeugnisZeile(teil, zeilenNr++, merkmale));
        }
        if (zeilenNr == 1) {
            zeilen.save(ZeugnisZeile.platzhalter(teil, zeilenNr, soll.bezeichnung()));
        }
        return teil;
    }

    /** Die Teile, aus denen dieser entsteht: woher seine Zeilen kommen, ohne Zeilen die mit denselben Seiten. */
    private static Set<ZeugnisTeil> quellen(Soll soll, List<ZeugnisTeil> alte, Integer seitenGesamt) {
        Set<ZeugnisTeil> quellen = new LinkedHashSet<>();
        soll.zeilen().forEach(z -> quellen.add(z.getTeil()));
        if (quellen.isEmpty()) {
            for (ZeugnisTeil alt : alte) {
                if (alt.getSeiten() == null || soll.seiten().isEmpty() || seitenGesamt == null
                        || ZeugnisSeiten.von(alt, seitenGesamt).stream().anyMatch(soll.seiten()::contains)) {
                    quellen.add(alt);
                }
            }
        }
        return quellen;
    }

    private void vererbe(List<ZeugnisProjekt> hinzugefuegt, List<Soll> liste, List<Set<ZeugnisTeil>> quellen,
            List<ZeugnisTeil> neue) {
        Set<List<Long>> vorhanden = new HashSet<>();
        hinzugefuegt.forEach(p -> vorhanden.add(schluessel(p.getTeil(), p)));
        for (ZeugnisProjekt p : hinzugefuegt) {
            boolean faelltWeg = !neue.contains(p.getTeil());
            for (int i = 0; i < neue.size(); i++) {
                boolean erbt = quellen.get(i).contains(p.getTeil()) && (faelltWeg || liste.get(i).bisher() == null);
                if (erbt && vorhanden.add(schluessel(neue.get(i), p))) {
                    projekte.save(new ZeugnisProjekt(neue.get(i), p.getProjekt(), p.getHinzugefuegtVon(),
                            p.getHinzugefuegtAm()));
                }
            }
        }
    }

    private static List<Long> schluessel(ZeugnisTeil teil, ZeugnisProjekt p) {
        return List.of(teil.getId(), p.getProjekt().getId());
    }
}
