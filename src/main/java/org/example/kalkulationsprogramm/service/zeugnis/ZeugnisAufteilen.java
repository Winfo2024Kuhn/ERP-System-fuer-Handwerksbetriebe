package org.example.kalkulationsprogramm.service.zeugnis;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.AufteilungEingabe;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.TeilEingabe;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisUmbau.Soll;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Speichert eine Aufteilung von Hand. Danach ändert das Auslesen nichts mehr daran. */
@Service
@RequiredArgsConstructor
public class ZeugnisAufteilen {

    private final ZeugnisAufteilungRepository aufteilungen;
    private final ZeugnisTeilRepository teile;
    private final ZeugnisZeileRepository zeilen;
    private final ZeugnisDateien dateien;
    private final ZeugnisUmbau umbau;
    private final Clock uhr;

    @Transactional
    public void speichere(Long dokumentId, AufteilungEingabe eingabe, Mitarbeiter von) {
        ZeugnisAufteilung aufteilung = aufteilungen.sperre(dokumentId)
                .filter(a -> a.getDokument().getTyp() == LieferantDokumentTyp.WERKSTOFFZEUGNIS)
                .orElseThrow(ZeugnisAnsicht::nichtGefunden);
        LocalDateTime jetzt = LocalDateTime.now(uhr);
        ZeugnisDateien.Lage lage = dateien.lage(aufteilung.getDokument());
        String grund = ZeugnisDateien.grundGegenAufteilen(aufteilung, lage, jetzt);
        if (grund != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, grund);
        }
        if (eingabe.version() != aufteilung.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Die Aufteilung wurde inzwischen geändert. Bitte lade sie neu.");
        }
        List<Soll> soll = pruefe(eingabe.teile(), dokumentId, lage.seiten());
        List<List<Integer>> seiten = soll.stream().map(Soll::seiten).toList();
        boolean offen = !ZeugnisSeiten.offene(seiten, lage.seiten()).isEmpty();
        boolean ganz = soll.size() == 1 && !offen;
        umbau.bringeAuf(aufteilung, ganz ? List.of(ohneSeiten(soll.getFirst())) : soll, lage.seiten());
        // Eine doppelt belegte Seite ist hier Absicht, nur offene Seiten bleiben ein Hinweis.
        aufteilung.speichereVonHand(offen ? ZeugnisStand.PRUEFEN : ganz ? ZeugnisStand.GANZ : ZeugnisStand.AUFGETEILT,
                von, jetzt);
    }

    private static Soll ohneSeiten(Soll s) {
        return new Soll(s.bisher(), List.of(), s.bezeichnung(), s.art(), s.unsicher(), s.zeilen(), s.neueZeilen());
    }

    private List<Soll> pruefe(List<TeilEingabe> eingaben, Long dokumentId, int seitenGesamt) {
        if (eingaben == null || eingaben.isEmpty() || eingaben.size() > WerkstoffzeugnisDto.MAX_TEILE) {
            throw new UngueltigeEingabeException("Ein Zeugnis braucht zwischen einem und 60 Teilen.");
        }
        Map<Long, ZeugnisTeil> freieTeile = new LinkedHashMap<>();
        teile.findeZuDokument(dokumentId).forEach(t -> freieTeile.put(t.getId(), t));
        Map<Long, ZeugnisZeile> freieZeilen = new LinkedHashMap<>();
        zeilen.findeZuDokumenten(List.of(dokumentId)).forEach(z -> freieZeilen.put(z.getId(), z));
        List<Soll> soll = new ArrayList<>();
        for (TeilEingabe e : eingaben) {
            ZeugnisTeil bisher = e.id() == null ? null : freieTeile.remove(e.id());
            if (e.id() != null && bisher == null) {
                throw new UngueltigeEingabeException("Ein Teil gehört nicht zu diesem Zeugnis oder kommt doppelt vor.");
            }
            String name = e.bezeichnung() == null ? "" : e.bezeichnung().strip();
            if (name.isEmpty() || name.length() > ZeugnisTeil.MAX_BEZEICHNUNG) {
                throw new UngueltigeEingabeException("Jeder Teil braucht einen Namen mit höchstens 500 Zeichen.");
            }
            String art = e.art() == null || e.art().isBlank() ? null : e.art().strip();
            if (art != null && art.length() > ZeugnisTeil.MAX_ART) {
                throw new UngueltigeEingabeException("Die Art darf höchstens 20 Zeichen haben.");
            }
            List<Integer> seiten = PdfSeitenAuswahl.lies(e.seiten(), seitenGesamt, ZeugnisTeil.MAX_SEITENTEXT);
            if (seiten.isEmpty()) {
                throw new UngueltigeEingabeException("Bitte gib für „" + name + "“ die Seiten an.");
            }
            soll.add(new Soll(bisher, seiten, name, art, false, nimm(e.zeilenIds(), freieZeilen), List.of()));
        }
        verteilePlatzhalter(freieZeilen, soll);
        if (!freieZeilen.isEmpty()) {
            throw new UngueltigeEingabeException("Jede Zeile muss in einem Teil stehen. Es fehlt „"
                    + freieZeilen.values().iterator().next().getMerkmale().getBezeichnung() + "“.");
        }
        return soll;
    }

    /**
     * Platzhalter sind kein Material und müssen nicht genannt sein: Nicht genannte bleiben mit ihrer Entscheidung bei
     * ihrem Teil und verschwinden mit ihm. Ob sie neben Material überflüssig sind, weiß {@link ZeugnisUmbau}.
     */
    private void verteilePlatzhalter(Map<Long, ZeugnisZeile> freieZeilen, List<Soll> soll) {
        List<ZeugnisZeile> platzhalter = freieZeilen.values().stream().filter(ZeugnisZeile::isPlatzhalter).toList();
        freieZeilen.values().removeAll(platzhalter);
        for (ZeugnisZeile zeile : platzhalter) {
            soll.stream().filter(s -> s.bisher() != null && s.bisher().getId().equals(zeile.getTeil().getId()))
                    .findFirst().ifPresentOrElse(s -> s.zeilen().add(zeile), () -> zeilen.delete(zeile));
        }
    }

    private static List<ZeugnisZeile> nimm(List<Long> ids, Map<Long, ZeugnisZeile> frei) {
        List<ZeugnisZeile> genommen = new ArrayList<>();
        for (Long id : ids == null ? List.<Long>of() : ids) {
            ZeugnisZeile zeile = frei.remove(id);
            if (zeile == null) {
                throw new UngueltigeEingabeException("Eine Zeile gehört nicht zu diesem Zeugnis oder steht doppelt.");
            }
            genommen.add(zeile);
        }
        return genommen;
    }
}
